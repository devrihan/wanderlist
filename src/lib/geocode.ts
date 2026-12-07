import type { LatLng } from './types'

/**
 * Finds spots on the map with OpenStreetMap's free lookup services, straight from the
 * phone. (From Supabase's servers they're refused: those services block cloud IPs.)
 * Nominatim asks for at most one request a second, so requests are spaced out.
 */

const NOMINATIM = 'https://nominatim.openstreetmap.org/search'
const PHOTON = 'https://photon.komoot.io/api/'

type Hit = LatLng & { name: string }

export class GeoUnavailable extends Error {}

const cache = new Map<string, Hit | null>()
let queue: Promise<unknown> = Promise.resolve()
let last = 0

/** Runs Nominatim requests one at a time, ≥1.1 s apart. */
function spaced<T>(fn: () => Promise<T>): Promise<T> {
  const run = queue.then(async () => {
    const wait = last + 1100 - Date.now()
    if (wait > 0) await new Promise((r) => setTimeout(r, wait))
    last = Date.now()
    return fn()
  })
  queue = run.catch(() => {})
  return run
}

async function nominatim(q: string): Promise<Hit | null> {
  const k = `n|${q.toLowerCase()}`
  if (cache.has(k)) return cache.get(k)!
  const hit = await spaced(async () => {
    let res: Response
    try {
      res = await fetch(`${NOMINATIM}?format=jsonv2&limit=1&q=${encodeURIComponent(q)}`, {
        headers: { 'Accept-Language': 'en' },
        signal: AbortSignal.timeout(9000),
      })
    } catch {
      throw new GeoUnavailable('offline')
    }
    if (!res.ok) throw new GeoUnavailable(`nominatim ${res.status}`)
    const [h] = (await res.json()) as { lat: string; lon: string; name?: string; display_name?: string }[]
    return h ? { lat: Number(h.lat), lng: Number(h.lon), name: h.name || h.display_name || '' } : null
  })
  cache.set(k, hit)
  return hit
}

async function photon(q: string, near?: LatLng | null): Promise<Hit | null> {
  const bias = near ? `&lat=${near.lat}&lon=${near.lng}` : ''
  let res: Response
  try {
    res = await fetch(`${PHOTON}?limit=3&lang=en&q=${encodeURIComponent(q)}${bias}`, { signal: AbortSignal.timeout(9000) })
  } catch {
    throw new GeoUnavailable('offline')
  }
  if (!res.ok) throw new GeoUnavailable(`photon ${res.status}`)
  const body = (await res.json().catch(() => null)) as {
    features?: { geometry?: { coordinates?: number[] }; properties?: { name?: string } }[]
  } | null
  return (
    (body?.features ?? [])
      .map((f) => {
        const c = f.geometry?.coordinates
        return c && c.length === 2 ? { lat: c[1], lng: c[0], name: f.properties?.name ?? '' } : null
      })
      .find(Boolean) ?? null
  )
}

// ── matching ────────────────────────────────────────────────────────────────

const GENERIC = new Set([
  'the', 'cafe', 'café', 'coffee', 'restaurant', 'bar', 'kitchen', 'house', 'and', 'museum', 'park', 'lake',
  'hotel', 'bistro', 'eatery', 'center', 'centre', 'gallery', 'of', 'art', 'temple', 'garden', 'gardens', 'club',
])
const words = (s: string) =>
  s
    .toLowerCase()
    .normalize('NFKD')
    .replace(/[^\p{L}\p{N} ]+/gu, ' ')
    .split(/\s+/)
    .filter((w) => w.length >= 3)

/** The found place's name shares a distinctive word with the spot's name. */
function sameName(title: string, found: string) {
  const want = words(title).filter((w) => !GENERIC.has(w))
  const got = new Set(words(found))
  if (!want.length) return words(title).every((w) => got.has(w))
  return want.some((w) => got.has(w))
}

/** "98/a, 30th Cross Rd, 7th Block, Jayanagar, Bengaluru, Karnataka 560070" → ["Jayanagar, Bengaluru, Karnataka", "Bengaluru, Karnataka"] */
function areas(where: string) {
  const parts = where
    .split(',')
    .map((p) => p.replace(/\b\d{6}\b/g, '').replace(/\bindia\b/i, '').trim())
    .filter((p) => p && !/^[\d/ -]+[a-z]?$/i.test(p))
  const out = [parts.slice(-3).join(', '), parts.slice(-2).join(', ')]
  if (parts.length <= 2) out.unshift(parts.join(', '))
  return [...new Set(out.filter(Boolean))]
}

const within = (a: LatLng, b: LatLng, km: number) =>
  Math.abs(a.lat - b.lat) < km / 111 && Math.abs(a.lng - b.lng) < km / (111 * Math.cos((a.lat * Math.PI) / 180))

/**
 * The spot itself when we can find it (with a matching name, near its area), else just
 * its area (approx), else null. Throws GeoUnavailable when the services can't be reached.
 */
export async function locate(title: string, where: string): Promise<(LatLng & { approx: boolean }) | null> {
  const cands = areas(where)
  let area: Hit | null = null
  for (const a of cands) if ((area = await nominatim(a))) break
  const short = cands[cands.length - 1] ?? where
  const ok = (h: Hit | null): h is Hit => !!h && sameName(title, h.name) && (!area || within(h, area, 40))

  let exact = await nominatim(`${title}, ${short}`)
  if (!ok(exact)) exact = await photon(`${title} ${short}`, area)
  if (ok(exact)) return { lat: exact.lat, lng: exact.lng, approx: false }
  return area ? { lat: area.lat, lng: area.lng, approx: true } : null
}
