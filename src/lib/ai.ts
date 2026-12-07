import { FunctionsHttpError } from '@supabase/supabase-js'
import { supabase } from './supabase'
import { catOf, type BookingPlatform, type CategoryId, type Item, type SpotInfo } from './types'

export interface ChatMsg {
  role: 'user' | 'assistant'
  content: string
}

const spotOf = (item: Item) => ({
  title: item.title,
  category: catOf(item.category).label,
  location: item.location ?? '',
  note: item.note ?? '',
})

async function call<T>(body: Record<string, unknown>): Promise<T> {
  const { data, error } = await supabase.functions.invoke('spot-ai', { body })
  if (error) {
    let msg = 'Couldn’t reach the assistant'
    if (error instanceof FunctionsHttpError) {
      const j = await error.context.json().catch(() => null)
      if (j?.error) msg = j.error
    } else if (String(error.message).includes('fetch')) msg = 'You’re offline'
    throw new Error(msg)
  }
  return data as T
}

/** Guide lookups in progress, by spot id, shared by the spot sheet and weekend prefetch. */
export const infoInflight = new Map<string, Promise<SpotInfo>>()

export const fetchInfo = (item: Item) =>
  call<{ info: Omit<SpotInfo, 'updatedAt'> }>({ action: 'info', spot: spotOf(item), kind: item.category }).then(
    (r): SpotInfo => ({ ...r.info, updatedAt: Date.now() }),
  )

export const askSpot = (item: Item, messages: ChatMsg[]) =>
  call<{ reply: string }>({
    action: 'chat',
    spot: spotOf(item),
    kind: item.category,
    info: item.info ? { ...item.info, links: undefined } : undefined,
    messages: messages.slice(-10),
  }).then((r) => r.reply)

// ── links ──────────────────────────────────────────────────────────────────

const q = (item: Item) => (item.location ? `${item.title} ${item.location}` : item.title)

export function mapsUrl(item: Item) {
  const target = item.info?.address && !item.location ? `${item.title}, ${item.info.address}` : q(item)
  return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(target)}`
}

export const PLATFORMS: Record<BookingPlatform, { label: string; host: string; color: string; hint: string }> = {
  district: { label: 'District', host: 'district.in', color: '#6C2BD9', hint: 'by Zomato' },
  swiggy: { label: 'Swiggy Dineout', host: 'swiggy.com', color: '#FC8019', hint: 'Dineout' },
  eazydiner: { label: 'EazyDiner', host: 'eazydiner.com', color: '#E23744', hint: 'Deals & tables' },
  bookmyshow: { label: 'BookMyShow', host: 'bookmyshow.com', color: '#F84464', hint: 'Tickets' },
  official: { label: 'Official site', host: '', color: '#1c1917', hint: 'Tickets & info' },
}

/** Which booking options a category gets. */
export function bookingFor(kind: CategoryId): { label: string; platforms: BookingPlatform[] } | null {
  switch (kind) {
    case 'cafe':
    case 'food':
      return { label: 'Book a table', platforms: ['district', 'swiggy', 'eazydiner'] }
    case 'activity':
      return { label: 'Book', platforms: ['district', 'bookmyshow', 'official'] }
    case 'place':
    case 'nature':
      return { label: 'Tickets', platforms: ['official', 'district', 'bookmyshow'] }
    default:
      return null
  }
}

/** The spot's page on a platform if the assistant found one, else a search scoped to that site. */
export function bookingUrl(item: Item, p: BookingPlatform) {
  const found = item.info?.links?.[p]
  const meta = PLATFORMS[p]
  if (found) {
    try {
      const u = new URL(found)
      if (u.protocol === 'https:' && (!meta.host || u.hostname.endsWith(meta.host))) return found
    } catch {
      /* fall through */
    }
  }
  const query = meta.host ? `${q(item)} site:${meta.host}` : `${q(item)} tickets official`
  return `https://www.google.com/search?q=${encodeURIComponent(query)}`
}

// ── per-category copy ──────────────────────────────────────────────────────

export function copyFor(kind: CategoryId) {
  switch (kind) {
    case 'cafe':
      return {
        highlights: 'Must-try',
        suggestions: ['Best picks under ₹1000 for 2', 'Good for working?', 'Veg options?', 'When is it less crowded?'],
      }
    case 'food':
      return {
        highlights: 'Best dishes',
        suggestions: ['Food under ₹1000 for 2', 'What should a first-timer order?', 'Veg options?', 'Do I need a reservation?'],
      }
    case 'place':
      return {
        highlights: 'Don’t miss',
        suggestions: ['Is there an entry fee?', 'How much time do I need?', 'Best time to visit?', 'Good food nearby?'],
      }
    case 'nature':
      return {
        highlights: 'Highlights',
        suggestions: ['How difficult is it?', 'What should I carry?', 'Best season to go?', 'Any entry fee or permit?'],
      }
    case 'activity':
      return {
        highlights: 'What to expect',
        suggestions: ['How much does it cost?', 'Do I need to book ahead?', 'Good for beginners?', 'Plan a day around it'],
      }
    default:
      return {
        highlights: 'Highlights',
        suggestions: ['Tell me more about it', 'How much will it cost?', 'Best time to go?', 'What’s nearby?'],
      }
  }
}

// ── shared links ───────────────────────────────────────────────────────────

export interface LinkSpot {
  title: string
  category: CategoryId
  location: string
  note: string
}

/** Reads a shared link (reel, Maps place, Zomato page…) into a spot draft. */
export const spotFromLink = (text: string) =>
  call<{ spot: LinkSpot }>({ action: 'link', text: text.slice(0, 2000) }).then((r) => r.spot)

export const hasLink = (text: string) => /https?:\/\/\S+/i.test(text)

// ── day planner ────────────────────────────────────────────────────────────

export type Transport = 'cab' | 'transit' | 'own'

export interface PlanRequest {
  day: string
  start: string
  transport: Transport
  from?: { label: string; lat: number; lng: number }
  spots: {
    id: string
    title: string
    category: string
    where: string
    hours?: string
    closedToday?: boolean
    bestTime?: string
    price?: string
    lat?: number
    lng?: number
  }[]
  /** Straight-line km between spots (and from the start), when positions are known. */
  distances?: Record<string, number>
}

export interface DayPlan {
  title: string
  summary: string
  stops: { id: string; time: string; stay: string; travel?: string; note: string }[]
  skipped: { id: string; reason: string }[]
  tips: string[]
}

export const planDay = (req: PlanRequest) => call<{ plan: DayPlan }>({ action: 'plan', ...req }).then((r) => r.plan)
