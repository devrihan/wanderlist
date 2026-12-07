import { distanceTo } from './geo'
import { catOf, type CategoryId, type Item, type LatLng } from './types'

export type Sort = 'newest' | 'oldest' | 'az' | 'category' | 'nearest'
export type ListTab = 'todo' | 'done'

export interface Filters {
  query: string
  categories: CategoryId[]
  sort: Sort
  withLocation: boolean
  /** profile ids of who added the spot; empty = everyone */
  owners: string[]
  /** Collection name; null = all spots. */
  list: string | null
}

export const DEFAULT_FILTERS: Filters = { query: '', categories: [], sort: 'newest', withLocation: false, owners: [], list: null }

export const SORTS: { id: Sort; label: string; hint: string }[] = [
  { id: 'newest', label: 'Newest first', hint: 'Recently added on top' },
  { id: 'oldest', label: 'Oldest first', hint: 'Been on your list the longest' },
  { id: 'az', label: 'A → Z', hint: 'Alphabetical by name' },
  { id: 'category', label: 'By category', hint: 'Grouped by type' },
  { id: 'nearest', label: 'Nearest first', hint: 'Closest to where you are now' },
]

/** Number of filters in effect beyond the defaults (search not counted). */
export const activeCount = (f: Filters) =>
  (f.categories.length ? 1 : 0) + (f.owners.length ? 1 : 0) + (f.withLocation ? 1 : 0) + (f.sort !== 'newest' ? 1 : 0) + (f.list ? 1 : 0)

export function applyFilters(items: Item[], f: Filters, tab: ListTab, me = '', here: LatLng | null = null): Item[] {
  const q = f.query.trim().toLowerCase()
  const stamp = (i: Item) => (tab === 'done' ? (i.doneAt ?? i.createdAt) : i.createdAt)
  const order = (id: CategoryId) => ['place', 'cafe', 'food', 'activity', 'nature', 'other'].indexOf(id)

  const out = items.filter((i) => {
    if (i.done !== (tab === 'done')) return false
    if (f.categories.length && !f.categories.includes(i.category)) return false
    if (f.withLocation && !i.location) return false
    if (f.list && !i.lists?.includes(f.list)) return false
    if (f.owners.length && !f.owners.includes(i.owner ?? me)) return false
    if (q) {
      const hay = `${i.title} ${i.note ?? ''} ${i.location ?? ''} ${catOf(i.category).label}`.toLowerCase()
      if (!hay.includes(q)) return false
    }
    return true
  })

  switch (f.sort) {
    case 'oldest':
      return out.sort((a, b) => stamp(a) - stamp(b))
    case 'az':
      return out.sort((a, b) => a.title.localeCompare(b.title, undefined, { sensitivity: 'base' }))
    case 'nearest': {
      // Spots without a map position go last, newest first.
      const d = new Map(out.map((i) => [i.id, distanceTo(i, here) ?? Infinity]))
      return out.sort((a, b) => d.get(a.id)! - d.get(b.id)! || stamp(b) - stamp(a))
    }
    case 'category':
      return out.sort((a, b) => order(a.category) - order(b.category) || stamp(b) - stamp(a))
    default:
      return out.sort((a, b) => stamp(b) - stamp(a))
  }
}

/** All collection names in use, most used first. */
export function listsOf(items: Item[]) {
  const n = new Map<string, number>()
  for (const i of items) for (const l of i.lists ?? []) n.set(l, (n.get(l) ?? 0) + 1)
  return [...n.entries()].sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0])).map(([name, count]) => ({ name, count }))
}
