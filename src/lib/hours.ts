import type { Item, SpotInfo } from './types'
import { WEEKDAYS_LONG } from './types'

const DAY_WORDS: [RegExp, number][] = [
  [/\bsun(day)?s?\b/i, 0],
  [/\bmon(day)?s?\b/i, 1],
  [/\btue(s|sday)?s?\b/i, 2],
  [/\bwed(nesday)?s?\b/i, 3],
  [/\bthu(r|rs|rsday)?s?\b/i, 4],
  [/\bfri(day)?s?\b/i, 5],
  [/\bsat(urday)?s?\b/i, 6],
]

/**
 * Days the spot is closed. Uses the guide's `openDays` when it has them, else reads
 * phrases like "Closed on Mondays" / "Mon closed" from the hours and tips.
 */
export function closedDays(info?: SpotInfo): number[] {
  if (!info) return []
  if (Array.isArray(info.openDays) && info.openDays.length) {
    return [0, 1, 2, 3, 4, 5, 6].filter((d) => !info.openDays!.includes(d))
  }
  const text = [info.hours, ...(info.tips ?? [])].filter(Boolean).join(' . ')
  const out = new Set<number>()
  // "closed on Mondays", "closed Mon & Tue", "Mon: closed", "Monday closed"
  const phrases = [
    ...text.matchAll(/closed\s+(?:on\s+)?((?:\w+[\s,&/and]*){1,4})/gi),
    ...text.matchAll(/((?:\w+[\s,&/]*){1,3})[:\s-]+closed/gi),
  ]
  for (const m of phrases) {
    for (const [re, d] of DAY_WORDS) if (re.test(m[1])) out.add(d)
  }
  if (out.size) return [...out].sort()
  return closedFromListedDays(info.hours ?? '')
}

const dayOf = (w: string) => DAY_WORDS.find(([re]) => re.test(w))?.[1]

/**
 * "Wed 2:30–4:30 PM, Sat 10:30 AM–12:30 PM" or "Mon–Sat 9 AM–6 PM": when the hours name
 * days, the days not named are closed. Unknown when it says daily / every day.
 */
function closedFromListedDays(hours: string): number[] {
  if (!hours || /daily|every ?day|all days|7 days|24\s*\/\s*7|weekends?|weekdays?/i.test(hours)) return []
  const open = new Set<number>()
  const dayRe = /\b(sun|mon|tue|wed|thu|fri|sat)[a-z]*\b/gi
  const ranges = [...hours.matchAll(/\b(sun|mon|tue|wed|thu|fri|sat)[a-z]*\s*(?:-|–|—|to)\s*(sun|mon|tue|wed|thu|fri|sat)[a-z]*\b/gi)]
  for (const r of ranges) {
    const a = dayOf(r[1])
    const b = dayOf(r[2])
    if (a == null || b == null) continue
    for (let d = a; ; d = (d + 1) % 7) {
      open.add(d)
      if (d === b) break
    }
  }
  for (const m of hours.matchAll(dayRe)) {
    const d = dayOf(m[1])
    if (d != null) open.add(d)
  }
  if (!open.size || open.size === 7) return []
  return [0, 1, 2, 3, 4, 5, 6].filter((d) => !open.has(d))
}

export const isClosedOn = (item: Item, day: number) => closedDays(item.info).includes(day)

/** "Closed on Sundays" / "Closed on weekends" when the spot shuts on Sat or Sun. */
export function weekendWarning(item: Item): string | null {
  const c = closedDays(item.info)
  const sat = c.includes(6)
  const sun = c.includes(0)
  if (sat && sun) return 'Closed on weekends'
  if (sat) return 'Closed on Saturdays'
  if (sun) return 'Closed on Sundays'
  return null
}

export function closedLabel(item: Item): string | null {
  const c = closedDays(item.info)
  if (!c.length || c.length === 7) return null
  return `Closed ${c.map((d) => WEEKDAYS_LONG[d].slice(0, 3)).join(', ')}`
}

export const priceTag = (info?: SpotInfo) =>
  info?.free ? 'Free' : info?.priceLevel ? '₹'.repeat(info.priceLevel) : null
