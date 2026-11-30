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
  emoji: string
  tint: string // soft background
  ink: string // strong foreground
}

export const CATEGORIES: Category[] = [
  { id: 'place', label: 'Place', emoji: '📍', tint: '#FFE3D6', ink: '#C2410C' },
  { id: 'cafe', label: 'Café', emoji: '☕', tint: '#F1E4D3', ink: '#8A5A2B' },
  { id: 'food', label: 'Food', emoji: '🍜', tint: '#FFE9B8', ink: '#A16207' },
  { id: 'activity', label: 'Activity', emoji: '🎨', tint: '#E6DEFF', ink: '#6D28D9' },
  { id: 'nature', label: 'Outdoors', emoji: '🌿', tint: '#DDF3E4', ink: '#15803D' },
  { id: 'other', label: 'Other', emoji: '✨', tint: '#E3ECF7', ink: '#1D4ED8' },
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
