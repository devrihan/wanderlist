export type CategoryId = 'place' | 'cafe' | 'food' | 'activity' | 'nature' | 'other'

export interface Item {
  id: string
  title: string
  category: CategoryId
  note?: string
  location?: string
  done: boolean
  createdAt: number
  doneAt?: number
  owner?: string
  doneBy?: string
  /** AI-generated details (dishes, tickets, tips…), cached on the spot. */
  info?: SpotInfo
  /** Where it is on the map, looked up from the name + location. */
  geo?: Geo
  /** Collections it belongs to ("Goa trip", "Date ideas"…). */
  lists?: string[]
}

export interface Geo {
  /** The text that was looked up; when the spot's name/location changes it's looked up again. */
  q: string
  lat?: number
  lng?: number
  /** Only the area was found, not the exact place. */
  approx?: boolean
  /** Nothing found for `q`. */
  failed?: boolean
  /** When it was looked up (ms), for retrying misses. */
  at?: number
}

export interface LatLng {
  lat: number
  lng: number
}

export type BookingPlatform = 'district' | 'swiggy' | 'eazydiner' | 'bookmyshow' | 'official'

export interface SpotInfo {
  summary: string
  /** Best-known full address, used for navigation. */
  address?: string
  /** "₹1,200 for two", "Free entry", "₹50 per person"… */
  price?: string
  free?: boolean
  hours?: string
  /** Days it's open, 0 = Sunday … 6 = Saturday. Missing = unknown. */
  openDays?: number[]
  /** 1 = cheap … 4 = splurge. */
  priceLevel?: 1 | 2 | 3 | 4
  rating?: string
  bestTime?: string
  /** Best dishes for food spots, must-sees / things to do elsewhere. */
  highlights: { name: string; note?: string; price?: string }[]
  tips: string[]
  /** Direct pages found on booking platforms. */
  links: Partial<Record<BookingPlatform, string>>
  updatedAt: number
}

export interface Profile {
  id: string
  email: string
  username: string | null
  display_name: string | null
  avatar_style: string
  avatar_seed: string
}

export interface BuddyRow {
  id: string
  inviter: string
  invitee_email: string
  invitee: string | null
  status: 'pending' | 'accepted' | 'declined'
  created_at: string
}

export interface Settings {
  enabled: boolean
  weekday: number // 0 = Sunday … 6 = Saturday
  hour: number
  minute: number
  picks: 1 | 2 | 3
  includeBuddies: boolean
}

export interface Category {
  id: CategoryId
  label: string
  /** notification text only; the UI draws <CatArt> */
  emoji: string
  tint: string // soft background
  ink: string // strong foreground
}

// Colours resolve per theme (see --cat-* in index.css).
export const CATEGORIES: Category[] = [
  { id: 'place', label: 'Place', emoji: '📍', tint: 'var(--cat-place-tint)', ink: 'var(--cat-place-ink)' },
  { id: 'cafe', label: 'Café', emoji: '☕', tint: 'var(--cat-cafe-tint)', ink: 'var(--cat-cafe-ink)' },
  { id: 'food', label: 'Food', emoji: '🍜', tint: 'var(--cat-food-tint)', ink: 'var(--cat-food-ink)' },
  { id: 'activity', label: 'Activity', emoji: '🎨', tint: 'var(--cat-activity-tint)', ink: 'var(--cat-activity-ink)' },
  { id: 'nature', label: 'Outdoors', emoji: '🌿', tint: 'var(--cat-nature-tint)', ink: 'var(--cat-nature-ink)' },
  { id: 'other', label: 'Other', emoji: '✨', tint: 'var(--cat-other-tint)', ink: 'var(--cat-other-ink)' },
]

export const catOf = (id: CategoryId) => CATEGORIES.find((c) => c.id === id) ?? CATEGORIES[5]

export const DEFAULT_SETTINGS: Settings = {
  enabled: true,
  weekday: 5,
  hour: 18,
  minute: 0,
  picks: 3,
  includeBuddies: true,
}

export const WEEKDAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat']
export const WEEKDAYS_LONG = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday']
