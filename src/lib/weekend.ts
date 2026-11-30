import type { Item, Settings } from './types'

const DAY = 86_400_000

/** Local YYYY-MM-DD for a date. */
export const dateKey = (d: Date) =>
  `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`

/**
 * The reminder day that belongs to the current "weekend cycle".
 * A cycle ends on Sunday night, so on Sat/Sun you still see the picks
 * that were sent on Friday.
 */
export function cycleAnchor(weekday: number, now = new Date()): Date {
  const sunday = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  sunday.setDate(sunday.getDate() + ((7 - sunday.getDay()) % 7))
  const back = (7 - weekday) % 7
  const anchor = new Date(sunday)
  anchor.setDate(sunday.getDate() - back)
  return anchor
}

/** Upcoming reminder moments (strictly in the future). */
export function reminderDates(s: Settings, count: number, now = new Date()): Date[] {
  const first = cycleAnchor(s.weekday, now)
  const out: Date[] = []
  for (let k = 0; out.length < count && k < count + 2; k++) {
    const d = new Date(first)
    d.setDate(first.getDate() + 7 * k)
    d.setHours(s.hour, s.minute, 0, 0)
    if (d.getTime() > now.getTime() + 5_000) out.push(d)
  }
  return out
}

function hash(str: string) {
  let h = 1779033703 ^ str.length
  for (let i = 0; i < str.length; i++) {
    h = Math.imul(h ^ str.charCodeAt(i), 3432918353)
    h = (h << 13) | (h >>> 19)
  }
  return h >>> 0
}

function rng(seed: number) {
  return () => {
    seed |= 0
    seed = (seed + 0x6d2b79f5) | 0
    let t = Math.imul(seed ^ (seed >>> 15), 1 | seed)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

/** Pick n items, preferring a mix of categories. Deterministic per seed. */
export function pickItems(pool: Item[], n: number, seed: string): Item[] {
  const rand = rng(hash(seed))
  const shuffled = [...pool].sort((a, b) => a.id.localeCompare(b.id))
  for (let i = shuffled.length - 1; i > 0; i--) {
    const j = Math.floor(rand() * (i + 1))
    const t = shuffled[i]
    shuffled[i] = shuffled[j]
    shuffled[j] = t
  }
  const picked: Item[] = []
  const seen = new Set<string>()
  for (const it of shuffled) {
    if (picked.length >= n) break
    if (!seen.has(it.category)) {
      picked.push(it)
      seen.add(it.category)
    }
  }
  for (const it of shuffled) {
    if (picked.length >= n) break
    if (!picked.includes(it)) picked.push(it)
  }
  return picked
}

/** Manual shuffles, keyed by cycle anchor date. Values are item ids. */
export type Overrides = Record<string, string[]>

export function picksFor(items: Item[], s: Settings, anchorKey: string, overrides: Overrides): Item[] {
  const pending = items.filter((i) => !i.done)
  const ov = overrides[anchorKey]
  if (ov) {
    const chosen = ov
      .map((id) => pending.find((p) => p.id === id))
      .filter((x): x is Item => Boolean(x))
      .slice(0, s.picks)
    if (chosen.length) return chosen
  }
  return pickItems(pending, s.picks, anchorKey)
}

export function daysUntil(d: Date, now = new Date()) {
  const a = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
  const b = new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime()
  return Math.round((b - a) / DAY)
}

export function joinNames(names: string[]) {
  if (names.length <= 1) return names.join('')
  return `${names.slice(0, -1).join(', ')} & ${names[names.length - 1]}`
}

export function formatTime(h: number, m: number) {
  const ampm = h >= 12 ? 'PM' : 'AM'
  const hh = h % 12 === 0 ? 12 : h % 12
  return `${hh}:${String(m).padStart(2, '0')} ${ampm}`
}
