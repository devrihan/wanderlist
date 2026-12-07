import { AnimatePresence, motion } from 'framer-motion'
import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { Loader2, LocateFixed, MapPinOff, Navigation, Sparkles, X } from 'lucide-react'
import { useEffect, useMemo, useRef, useState } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { mapsUrl } from '../lib/ai'
import { distanceTo, formatKm, geoQuery, needsGeo, posOf, type LocStatus } from '../lib/geo'
import { tap } from '../lib/haptics'
import { priceTag, weekendWarning } from '../lib/hours'
import { catOf, CATEGORIES, type CategoryId, type Item, type LatLng } from '../lib/types'
import { CatArt } from './CatArt'

interface Props {
  items: Item[]
  here: LatLng | null
  locStatus: LocStatus
  onLocate: () => Promise<LatLng | null>
  onOpen: (item: Item) => void
  /** Spots still being looked up. */
  pending: number
  onPlan: (ids: string[]) => void
}

type Show = 'todo' | 'done'

// OpenStreetMap's own tiles: free, no key. Dark mode darkens them with a CSS filter.
const TILES = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png'
const ATTRIBUTION = '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>'

// Category art as static SVG for Leaflet's HTML markers, made once per category.
const art = Object.fromEntries(
  CATEGORIES.map((c) => [c.id, renderToStaticMarkup(<CatArt name={c.id} size={26} />)]),
) as Record<CategoryId, string>

function pinIcon(item: Item, selected: boolean, approx: boolean) {
  const c = catOf(item.category)
  const cls = ['wl-pin', selected && 'wl-pin-on', item.done && 'wl-pin-done', approx && 'wl-pin-approx'].filter(Boolean).join(' ')
  return L.divIcon({
    className: '',
    html: `<div class="${cls}" style="--pin-tint:${c.tint};--pin-ink:${c.ink}"><div class="wl-pin-head">${art[item.category]}</div></div>`,
    iconSize: [40, 48],
    iconAnchor: [20, 46],
  })
}

/** Spots at the same spot (often "area only" matches) fan out a little so each can be tapped. */
function spread(points: { item: Item; pos: LatLng }[]) {
  const groups = new Map<string, number>()
  return points.map((p) => {
    const k = `${p.pos.lat.toFixed(4)},${p.pos.lng.toFixed(4)}`
    const n = groups.get(k) ?? 0
    groups.set(k, n + 1)
    if (!n) return p
    const angle = n * 2.4
    const r = 0.0004 * Math.sqrt(n)
    return { ...p, pos: { lat: p.pos.lat + r * Math.cos(angle), lng: p.pos.lng + r * Math.sin(angle) } }
  })
}

export default function MapView({ items, here, locStatus, onLocate, onOpen, pending, onPlan }: Props) {
  const el = useRef<HTMLDivElement>(null)
  const map = useRef<L.Map | null>(null)
  const layer = useRef<L.LayerGroup | null>(null)
  const meDot = useRef<L.CircleMarker | null>(null)
  const fitted = useRef<string>('')
  const [show, setShow] = useState<Show>('todo')
  const [selected, setSelected] = useState<string | null>(null)

  const shown = useMemo(() => items.filter((i) => i.done === (show === 'done')), [items, show])
  const points = useMemo(
    () => spread(shown.flatMap((item) => ((p) => (p ? [{ item, pos: p }] : []))(posOf(item)))),
    [shown],
  )
  const noLocation = shown.filter((i) => !geoQuery(i)).length
  const notFound = shown.filter((i) => geoQuery(i) && i.geo?.q === geoQuery(i) && i.geo.failed && !needsGeo(i)).length
  const sel = points.find((p) => p.item.id === selected)?.item

  // Create the map once.
  useEffect(() => {
    if (!el.current) return
    const m = L.map(el.current, { zoomControl: false, attributionControl: true, center: [20.6, 78.9], zoom: 4 })
    m.attributionControl.setPrefix(false)
    layer.current = L.layerGroup().addTo(m)
    m.on('click', () => setSelected(null))
    map.current = m
    fitted.current = ''
    // The tab slides in; measure again once it has settled.
    const t = setTimeout(() => m.invalidateSize(), 250)
    return () => {
      clearTimeout(t)
      m.remove()
      map.current = null
    }
  }, [])

  // Map tiles (the dark look is a CSS filter on the tile layer).
  useEffect(() => {
    const m = map.current
    if (!m) return
    const t = L.tileLayer(TILES, { attribution: ATTRIBUTION, maxZoom: 19 }).addTo(m)
    return () => {
      t.remove()
    }
  }, [])

  // Pins.
  useEffect(() => {
    const g = layer.current
    if (!g) return
    g.clearLayers()
    for (const { item, pos } of points) {
      const approx = !!item.geo?.approx
      L.marker([pos.lat, pos.lng], {
        icon: pinIcon(item, item.id === selected, approx),
        zIndexOffset: item.id === selected ? 1000 : 0,
        title: item.title,
      })
        .on('click', () => {
          tap()
          setSelected(item.id)
        })
        .addTo(g)
    }
  }, [points, selected])

  // Frame all pins when the set of spots changes (not on every selection).
  useEffect(() => {
    const m = map.current
    if (!m) return
    const key = `${show}|${points.map((p) => p.item.id).join(',')}`
    if (key === fitted.current) return
    fitted.current = key
    if (points.length === 1) m.setView([points[0].pos.lat, points[0].pos.lng], 14)
    else if (points.length) m.fitBounds(L.latLngBounds(points.map((p) => [p.pos.lat, p.pos.lng])), { padding: [60, 60], maxZoom: 15 })
    else if (here) m.setView([here.lat, here.lng], 12)
  }, [points, show, here])

  // You-are-here dot.
  useEffect(() => {
    const m = map.current
    if (!m) return
    meDot.current?.remove()
    meDot.current = here
      ? L.circleMarker([here.lat, here.lng], { radius: 8, color: '#fff', weight: 3, fillColor: '#3b82f6', fillOpacity: 1 }).addTo(m)
      : null
  }, [here])

  const locate = async () => {
    tap()
    const p = here ?? (await onLocate())
    if (p) map.current?.flyTo([p.lat, p.lng], Math.max(map.current.getZoom(), 13), { duration: 0.8 })
  }

  const nearbyIds = () => {
    const pool = items.filter((i) => !i.done && posOf(i))
    const center = sel ? posOf(sel) : here
    if (!center) return pool.slice(0, 5).map((i) => i.id)
    return pool
      .sort((a, b) => (distanceTo(a, center) ?? 0) - (distanceTo(b, center) ?? 0))
      .slice(0, 4)
      .map((i) => i.id)
  }

  return (
    <div className="relative h-[100dvh] overflow-hidden">
      <div ref={el} className="wl-map absolute inset-0 z-0" />

      {/* top bar */}
      <div className="pointer-events-none absolute inset-x-0 top-0 z-[500] pt-safe">
        <div className="flex items-center gap-2 px-4 pt-3">
          <div className="glass-strong pointer-events-auto flex rounded-full p-1">
            {(
              [
                ['todo', 'To go'],
                ['done', 'Been there'],
              ] as const
            ).map(([id, label]) => (
              <button
                key={id}
                onClick={() => {
                  tap()
                  setShow(id)
                  setSelected(null)
                }}
                className={`relative rounded-full px-4 py-2 text-[13.5px] font-bold transition-colors ${show === id ? 'text-paper' : 'text-ink-2'}`}
              >
                {show === id && (
                  <motion.span layoutId="map-seg" className="absolute inset-0 rounded-full bg-ink" transition={{ type: 'spring', stiffness: 500, damping: 38 }} />
                )}
                <span className="relative">{label}</span>
              </button>
            ))}
          </div>
          <div className="flex-1" />
          <motion.button
            whileTap={{ scale: 0.9 }}
            onClick={locate}
            aria-label="Show where I am"
            className={`glass-strong pointer-events-auto grid size-11 place-items-center rounded-full ${here ? 'text-blue-500' : 'text-ink-2'}`}
          >
            {locStatus === 'asking' ? <Loader2 className="size-5 animate-spin" /> : <LocateFixed className="size-5" />}
          </motion.button>
        </div>

        {(pending > 0 || noLocation + notFound > 0 || locStatus === 'denied') && (
          <div className="mt-2 flex flex-wrap gap-1.5 px-4">
            {pending > 0 && (
              <span className="glass-strong flex items-center gap-1.5 rounded-full px-3 py-1.5 text-[12px] font-semibold text-ink-2">
                <Loader2 className="size-3.5 animate-spin" /> Finding {pending} spot{pending === 1 ? '' : 's'} on the map…
              </span>
            )}
            {noLocation + notFound > 0 && (
              <span className="glass-strong flex items-center gap-1.5 rounded-full px-3 py-1.5 text-[12px] font-semibold text-ink-2">
                <MapPinOff className="size-3.5" />
                {noLocation + notFound} not on the map{noLocation ? ' · add a location to show them' : ''}
              </span>
            )}
            {locStatus === 'denied' && (
              <span className="glass-strong rounded-full px-3 py-1.5 text-[12px] font-semibold text-ink-2">
                Location is off — allow it in your phone settings
              </span>
            )}
          </div>
        )}
      </div>

      {/* empty */}
      {points.length === 0 && pending === 0 && (
        <div className="pointer-events-none absolute inset-x-0 top-1/3 z-[500] flex justify-center px-8">
          <div className="glass-strong rounded-[24px] px-6 py-5 text-center">
            <CatArt name="map" size={44} className="mx-auto" />
            <div className="mt-2 text-[15px] font-bold">{shown.length ? 'No spots on the map yet' : show === 'todo' ? 'Your list is empty' : 'Nothing explored yet'}</div>
            <div className="mt-0.5 max-w-[240px] text-[13px] text-ink-2">
              {shown.length ? 'Add an area or address to your spots and they’ll show up here.' : 'Add spots with a location to see them here.'}
            </div>
          </div>
        </div>
      )}

      {/* selected spot */}
      <AnimatePresence>
        {sel && (
          <motion.div
            key={sel.id}
            initial={{ opacity: 0, y: 30 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 30, transition: { duration: 0.15 } }}
            transition={{ type: 'spring', stiffness: 420, damping: 34 }}
            className="glass-strong absolute inset-x-4 z-[600] rounded-[24px] p-4"
            style={{ bottom: 'calc(var(--sab) + 96px)' }}
          >
            <SelectedCard
              item={sel}
              distance={distanceTo(sel, here)}
              onClose={() => setSelected(null)}
              onOpen={() => onOpen(sel)}
              onPlan={() => onPlan([sel.id, ...nearbyIds().filter((id) => id !== sel.id)].slice(0, 4))}
            />
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}

function SelectedCard({
  item,
  distance,
  onClose,
  onOpen,
  onPlan,
}: {
  item: Item
  distance: number | null
  onClose: () => void
  onOpen: () => void
  onPlan: () => void
}) {
  const c = catOf(item.category)
  const price = priceTag(item.info)
  const warn = weekendWarning(item)
  const meta = [distance != null && `${formatKm(distance)} away`, price, item.geo?.approx && 'area only'].filter(Boolean).join(' · ')
  return (
    <>
      <div className="flex items-start gap-3">
        <div className="grid size-12 shrink-0 place-items-center rounded-2xl" style={{ background: c.tint }}>
          <CatArt name={item.category} size={30} />
        </div>
        <button onClick={onOpen} className="min-w-0 flex-1 text-left">
          <div className="text-[11px] font-bold tracking-[0.08em] uppercase" style={{ color: c.ink }}>
            {c.label}
          </div>
          <div className="truncate text-[17px] font-bold tracking-tight">{item.title}</div>
          <div className="truncate text-[12.5px] text-ink-2">{meta || item.location}</div>
          {warn && !item.done && <div className="mt-0.5 text-[12px] font-semibold text-amber-700 dark:text-amber-300">{warn}</div>}
        </button>
        <button onClick={onClose} aria-label="Close" className="grid size-8 place-items-center rounded-full bg-paper-2 text-ink-3">
          <X className="size-4" />
        </button>
      </div>
      <div className="mt-3 flex gap-2">
        <a
          href={mapsUrl(item)}
          target="_blank"
          rel="noreferrer"
          onClick={() => tap()}
          className="flex h-10 flex-1 items-center justify-center gap-1.5 rounded-xl bg-ink text-[13px] font-bold text-paper"
        >
          <Navigation className="size-3.5" strokeWidth={2.6} /> Go
        </a>
        <button
          onClick={() => {
            tap()
            onOpen()
          }}
          className="flex h-10 flex-1 items-center justify-center rounded-xl bg-accent/10 text-[13px] font-bold text-accent-ink"
        >
          Details
        </button>
        {!item.done && (
          <button
            onClick={() => {
              tap()
              onPlan()
            }}
            className="flex h-10 flex-1 items-center justify-center gap-1.5 rounded-xl bg-paper-2 text-[13px] font-bold text-ink-2"
          >
            <Sparkles className="size-3.5" /> Plan around
          </button>
        )}
      </div>
    </>
  )
}
