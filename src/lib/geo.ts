import { Capacitor } from '@capacitor/core'
import { Geolocation } from '@capacitor/geolocation'
import { useCallback, useEffect, useRef, useState } from 'react'
import { GeoUnavailable, locate } from './geocode'
import type { Geo, Item, LatLng } from './types'

// ── distances ───────────────────────────────────────────────────────────────

export function km(a: LatLng, b: LatLng) {
  const R = 6371
  const rad = (d: number) => (d * Math.PI) / 180
  const dLat = rad(b.lat - a.lat)
  const dLng = rad(b.lng - a.lng)
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(rad(a.lat)) * Math.cos(rad(b.lat)) * Math.sin(dLng / 2) ** 2
  return 2 * R * Math.asin(Math.sqrt(h))
}

export function formatKm(d: number) {
  if (d < 1) return `${Math.max(50, Math.round((d * 1000) / 50) * 50)} m`
  if (d < 10) return `${d.toFixed(1)} km`
  return `${Math.round(d)} km`
}

/** The spot's position, if it has been found. */
export function posOf(item: Item): LatLng | null {
  const g = item.geo
  return g && !g.failed && typeof g.lat === 'number' && typeof g.lng === 'number' && g.q === geoQuery(item)
    ? { lat: g.lat, lng: g.lng }
    : null
}

export function distanceTo(item: Item, here: LatLng | null) {
  const p = posOf(item)
  return p && here ? km(here, p) : null
}

// ── geocoding ───────────────────────────────────────────────────────────────

/** What we look up for a spot; '' when there's nothing to go on but the name. */
export function geoQuery(item: Item) {
  const where = item.location?.trim() || item.info?.address?.trim()
  return where ? `${item.title.trim()}, ${where}` : ''
}

const RETRY_FAILED = 7 * 86_400_000

export const needsGeo = (item: Item) => {
  const q = geoQuery(item)
  if (!q) return false
  const g = item.geo
  if (!g || g.q !== q) return true
  // "Not found" is retried after a week (and older ones, saved before misses were dated).
  return !!g.failed && (!g.at || Date.now() - g.at > RETRY_FAILED)
}

/**
 * Looks up map positions for spots that don't have one yet (or whose name/location
 * changed), a few at a time, and saves them on the spot so buddies don't redo it.
 */
export function useGeocoder(items: Item[], onGeo: (id: string, geo: Geo) => void, enabled = true) {
  const [pending, setPending] = useState(0)
  const onGeoRef = useRef(onGeo)
  onGeoRef.current = onGeo
  const itemsRef = useRef(items)
  itemsRef.current = items
  const busy = useRef(false)
  // Failed requests (offline, assistant busy) are retried next session, not in a loop.
  const tried = useRef(new Set<string>())

  const todo = items.filter((i) => needsGeo(i) && !tried.current.has(`${i.id}|${geoQuery(i)}`))
  const key = todo.map((i) => i.id).join(',')

  useEffect(() => {
    setPending(todo.length)
    if (!enabled || busy.current || !todo.length) return
    busy.current = true
    ;(async () => {
      try {
        // One at a time: the lookup service allows about one request a second.
        while (true) {
          const it = itemsRef.current.find((i) => needsGeo(i) && !tried.current.has(`${i.id}|${geoQuery(i)}`))
          if (!it) break
          const q = geoQuery(it)
          tried.current.add(`${it.id}|${q}`)
          let r: Awaited<ReturnType<typeof locate>>
          try {
            r = await locate(it.title.trim(), it.location?.trim() || it.info?.address?.trim() || '')
          } catch (e) {
            // Offline or the service is down: leave it unmarked and try again next session.
            if (e instanceof GeoUnavailable) break
            continue
          }
          const cur = itemsRef.current.find((i) => i.id === it.id)
          if (cur && geoQuery(cur) === q) {
            onGeoRef.current(it.id, r ? { q, lat: r.lat, lng: r.lng, approx: r.approx || undefined } : { q, failed: true, at: Date.now() })
          }
          setPending((n) => Math.max(0, n - 1))
        }
      } finally {
        busy.current = false
        setPending(itemsRef.current.filter((i) => needsGeo(i) && !tried.current.has(`${i.id}|${geoQuery(i)}`)).length)
      }
    })()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key, enabled])

  return pending
}

// ── my location ─────────────────────────────────────────────────────────────

export type LocStatus = 'idle' | 'asking' | 'ok' | 'denied' | 'error'

/**
 * The phone's position, only while the app is open and never stored. It's read quietly on
 * start if permission was already given; otherwise only after the user asks (Near me, map).
 */
export function useMyLocation() {
  const [here, setHere] = useState<LatLng | null>(null)
  const [status, setStatus] = useState<LocStatus>('idle')

  const read = useCallback(async (ask: boolean) => {
    try {
      if (Capacitor.isNativePlatform()) {
        let perm = await Geolocation.checkPermissions()
        if (perm.location !== 'granted' && perm.coarseLocation !== 'granted') {
          if (!ask) return null
          setStatus('asking')
          perm = await Geolocation.requestPermissions({ permissions: ['location', 'coarseLocation'] })
          if (perm.location !== 'granted' && perm.coarseLocation !== 'granted') {
            setStatus('denied')
            return null
          }
        }
      } else if (!ask) {
        const p = await navigator.permissions?.query({ name: 'geolocation' }).catch(() => null)
        if (p?.state !== 'granted') return null
      }
      if (ask) setStatus('asking')
      const pos = await Geolocation.getCurrentPosition({ enableHighAccuracy: false, timeout: 12_000, maximumAge: 120_000 })
      const next = { lat: pos.coords.latitude, lng: pos.coords.longitude }
      setHere(next)
      setStatus('ok')
      return next
    } catch (e) {
      const msg = String((e as Error)?.message ?? e)
      setStatus(/denied|permission/i.test(msg) ? 'denied' : 'error')
      return null
    }
  }, [])

  useEffect(() => {
    read(false)
  }, [read])

  const request = useCallback(() => read(true), [read])
  return { here, status, request }
}
