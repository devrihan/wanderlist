import { AnimatePresence, LayoutGroup, motion } from 'framer-motion'
import { LITE } from '../lib/perf'
import { CatArt, type ArtName } from './CatArt'
import { Folder, Loader2, LocateFixed, MoreHorizontal, Search, Settings2, SlidersHorizontal, Sparkles, Sun, UserPlus, X } from 'lucide-react'
import { memo, useMemo, useRef } from 'react'
import { tap } from '../lib/haptics'
import { activeCount, applyFilters, DEFAULT_FILTERS, listsOf, type Filters, type ListTab } from '../lib/filters'
import { distanceTo, type LocStatus } from '../lib/geo'
import type { Invite } from '../lib/store'
import { CATEGORIES, type Item, type LatLng, type Profile } from '../lib/types'
import { Avatar, AvatarStack } from './Avatar'
import { InviteRow } from './BuddiesSheet'
import { ItemCard } from './ItemCard'

interface Props {
  items: Item[]
  now: Date
  onOpen: (item: Item) => void
  onToggle: (id: string) => void
  onDelete: (id: string) => void
  onAdd: () => void
  onSettings: () => void
  tab: ListTab
  onTab: (t: ListTab) => void
  filters: Filters
  onFilters: (f: Filters) => void
  onOpenFilters: () => void
  me: Profile
  profiles: Record<string, Profile>
  buddies: Profile[]
  incoming: Invite[]
  onBuddies: () => void
  onRespond: (rowId: string, accept: boolean) => void
  /** Private mode: hide buddies, profile and greeting. */
  guest?: boolean
  /** Fired after holding the heading for `holdMs`. */
  onHold?: () => void
  holdMs?: number
  here: LatLng | null
  locStatus: LocStatus
  /** Ask for the phone's location; resolves null if refused. */
  onLocate: () => Promise<LatLng | null>
  onEditList: (name: string) => void
  onPlan: (ids: string[]) => void
}

/** Long-press without movement; no visual hint. */
function useHold(onHold: (() => void) | undefined, ms: number) {
  const t = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)
  const start = useRef<{ x: number; y: number } | null>(null)
  const cancel = () => {
    clearTimeout(t.current)
    start.current = null
  }
  return {
    onPointerDown: (e: React.PointerEvent) => {
      if (!onHold) return
      start.current = { x: e.clientX, y: e.clientY }
      clearTimeout(t.current)
      t.current = setTimeout(() => {
        start.current = null
        onHold()
      }, ms)
    },
    onPointerMove: (e: React.PointerEvent) => {
      const s = start.current
      if (s && Math.hypot(e.clientX - s.x, e.clientY - s.y) > 12) cancel()
    },
    onPointerUp: cancel,
    onPointerLeave: cancel,
    onPointerCancel: cancel,
    onContextMenu: (e: React.MouseEvent) => e.preventDefault(),
  }
}

export function weekendLabel(now: Date) {
  const d = now.getDay()
  if (d === 6 || d === 0) return "It's the weekend 🎉"
  if (d === 5) return 'Weekend starts tonight'
  const n = 6 - d
  return `Weekend in ${n} day${n === 1 ? '' : 's'}`
}

export const ListView = memo(function ListView(props: Props) {
  const { items, now, onOpen, onToggle, onDelete, onAdd, onSettings, tab, onTab, filters, onFilters, onOpenFilters } = props
  const { me, profiles, buddies, incoming, onBuddies, onRespond, guest, onHold, holdMs = 1000 } = props
  const { here, locStatus, onLocate, onEditList, onPlan } = props
  const hold = useHold(onHold, holdMs)

  const todo = items.filter((i) => !i.done)
  const done = items.filter((i) => i.done)
  const base = tab === 'todo' ? todo : done
  const visible = useMemo(() => applyFilters(items, filters, tab, me.id, here), [items, filters, tab, me.id, here])
  const lists = useMemo(() => listsOf(items), [items])
  const nearby = here ? todo.filter((i) => (distanceTo(i, here) ?? Infinity) <= 3).length : 0
  const listTodo = filters.list ? todo.filter((i) => i.lists?.includes(filters.list!)) : []
  const nearest = filters.sort === 'nearest'
  const toggleNear = async () => {
    if (nearest) return onFilters({ ...filters, sort: 'newest' })
    if (!here && !(await onLocate())) return
    onFilters({ ...filters, sort: 'nearest' })
  }
  const active = activeCount(filters)
  const isFiltered = active > 0 || filters.query.trim() !== ''
  const toggleCat = (id: Item['category']) =>
    onFilters({
      ...filters,
      categories: filters.categories.includes(id) ? filters.categories.filter((c) => c !== id) : [...filters.categories, id],
    })

  const counts = useMemo(() => {
    const m: Record<string, number> = {}
    for (const i of base) m[i.category] = (m[i.category] ?? 0) + 1
    return m
  }, [base])

  const chips = CATEGORIES.filter((c) => counts[c.id] || filters.categories.includes(c.id))

  return (
    <div className="pt-safe pb-36">
      <header className="px-5">
        <div className="flex items-center justify-between">
          <motion.div
            initial={{ opacity: 0, y: -6 }}
            animate={{ opacity: 1, y: 0 }}
            className="flex items-center gap-1.5 rounded-full glass py-1.5 pr-3 pl-2 text-[12.5px] font-semibold text-ink-2 "
          >
            <span className="spin-slow grid place-items-center">
              <Sun className="size-4 text-accent" strokeWidth={2.5} />
            </span>
            {weekendLabel(now)}
          </motion.div>
          <div className="flex items-center gap-2">
            {!guest && (
            <motion.button
              initial={{ opacity: 0, scale: 0.8 }}
              animate={{ opacity: 1, scale: 1 }}
              whileTap={{ scale: 0.92 }}
              onClick={() => {
                tap()
                onBuddies()
              }}
              aria-label="Buddies and profile"
              className="relative flex h-10 items-center gap-1.5 rounded-full glass py-1 pr-1 pl-1 "
            >
              {buddies.length > 0 ? (
                <AvatarStack profiles={buddies} size={30} />
              ) : (
                <span className="grid size-[30px] place-items-center rounded-full bg-paper-2 text-ink-2">
                  <UserPlus className="size-4" />
                </span>
              )}
              <Avatar profile={me} size={32} ring />
              {incoming.length > 0 && (
                <motion.span
                  initial={{ scale: 0 }}
                  animate={{ scale: [0, 1.3, 1] }}
                  className="absolute -top-1 -right-1 grid size-5 place-items-center rounded-full bg-accent text-[11px] font-bold text-white ring-2 ring-paper"
                >
                  {incoming.length}
                </motion.span>
              )}
            </motion.button>
            )}
            <motion.button
              whileTap={{ scale: 0.9, rotate: -30 }}
              onClick={() => {
                tap()
                onSettings()
              }}
              aria-label="Settings"
              className="grid size-10 place-items-center rounded-full glass text-ink-2 "
            >
              <Settings2 className="size-[19px]" />
            </motion.button>
          </div>
        </div>

        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          transition={{ delay: 0.1 }}
          className="mt-6 text-[14px] font-semibold text-ink-2"
        >
          {guest ? 'Hey there 👋' : <>Hey <span className="text-ink">@{me.username}</span> 👋</>}
        </motion.div>

        <motion.h1
          initial={{ opacity: 0, y: 12 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.05, type: 'spring', stiffness: 300, damping: 30 }}
          className="mt-1 text-[40px] leading-[1.02] font-extrabold tracking-[-0.035em] select-none [-webkit-touch-callout:none]"
          {...hold}
        >
          Where to
          <br />
          <span className="font-serif text-[50px] font-normal tracking-[-0.01em] text-accent italic">next?</span>
        </motion.h1>
        <p className="mt-2 text-[14px] text-ink-2">
          {todo.length === 0
            ? 'Save places, cafés and things to do.'
            : `${todo.length} idea${todo.length === 1 ? '' : 's'} saved${done.length ? ` · ${done.length} explored` : ''}`}
        </p>
        {nearby > 0 && tab === 'todo' && !nearest && (
          <motion.button
            initial={{ opacity: 0, y: 6 }}
            animate={{ opacity: 1, y: 0 }}
            whileTap={{ scale: 0.96 }}
            onClick={toggleNear}
            className="mt-2 flex items-center gap-1.5 text-[13px] font-bold text-accent-ink"
          >
            <LocateFixed className="size-3.5" strokeWidth={2.6} />
            {nearby === 1 ? '1 spot' : `${nearby} spots`} within 3 km of you →
          </motion.button>
        )}

        {/* invites */}
        <AnimatePresence initial={false}>
          {incoming.length > 0 && (
            <motion.div
              initial={{ opacity: 0, height: 0 }}
              animate={{ opacity: 1, height: 'auto' }}
              exit={{ opacity: 0, height: 0 }}
              className="overflow-hidden"
            >
              <div className="flex flex-col gap-2 pt-4">
                <AnimatePresence initial={false}>
                  {incoming.map((inv) => (
                    <InviteRow key={inv.rowId} invite={inv} onRespond={onRespond} />
                  ))}
                </AnimatePresence>
              </div>
            </motion.div>
          )}
        </AnimatePresence>

        {/* to go / been there */}
        <LayoutGroup id="seg">
          <div className="mt-5 flex rounded-2xl bg-paper-2 p-1">
            {(
              [
                ['todo', 'To go', todo.length],
                ['done', 'Been there', done.length],
              ] as const
            ).map(([id, label, n]) => (
              <button
                key={id}
                onClick={() => {
                  tap()
                  onTab(id)
                }}
                className={`relative flex-1 rounded-xl py-2.5 text-[14px] font-bold transition-colors ${tab === id ? 'text-ink' : 'text-ink-3'}`}
              >
                {tab === id && (
                  <motion.span
                    layoutId="seg-pill"
                    className="absolute inset-0 rounded-xl bg-surface card-shadow"
                    transition={{ type: 'spring', stiffness: 500, damping: 38 }}
                  />
                )}
                <span className="relative">
                  {label}
                  <span className="ml-1.5 text-[12px] font-semibold text-ink-3">{n}</span>
                </span>
              </button>
            ))}
          </div>
        </LayoutGroup>

        {/* search + filter */}
        {base.length > 0 && (
          <motion.div initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }} className="mt-3 flex gap-2">
            <div className="relative flex-1">
              <Search className="pointer-events-none absolute top-1/2 left-4 size-[18px] -translate-y-1/2 text-ink-3" />
              <input
                value={filters.query}
                onChange={(e) => onFilters({ ...filters, query: e.target.value })}
                placeholder={tab === 'todo' ? 'Search your list' : 'Search places you\u2019ve been'}
                enterKeyHint="search"
                onKeyDown={(e) => e.key === 'Enter' && (e.target as HTMLInputElement).blur()}
                className="field h-12 py-0 pr-10 pl-11"
              />
              <AnimatePresence>
                {filters.query && (
                  <motion.button
                    initial={{ opacity: 0, scale: 0.6 }}
                    animate={{ opacity: 1, scale: 1 }}
                    exit={{ opacity: 0, scale: 0.6 }}
                    onClick={() => onFilters({ ...filters, query: '' })}
                    aria-label="Clear search"
                    className="absolute top-1/2 right-2.5 grid size-7 -translate-y-1/2 place-items-center rounded-full bg-paper-2 text-ink-2"
                  >
                    <X className="size-3.5" strokeWidth={2.8} />
                  </motion.button>
                )}
              </AnimatePresence>
            </div>
            <motion.button
              whileTap={{ scale: 0.9 }}
              onClick={() => {
                tap()
                onOpenFilters()
              }}
              aria-label="Filter and sort"
              className={`relative grid size-12 shrink-0 place-items-center rounded-2xl transition-colors ${active ? 'bg-ink text-paper' : 'border-[1.5px] border-line bg-surface text-ink-2'}`}
            >
              <SlidersHorizontal className="size-[19px]" />
              <AnimatePresence>
                {active > 0 && (
                  <motion.span
                    initial={{ scale: 0 }}
                    animate={{ scale: 1 }}
                    exit={{ scale: 0 }}
                    className="absolute -top-1.5 -right-1.5 grid size-5 place-items-center rounded-full bg-accent text-[11px] font-bold text-white ring-2 ring-paper"
                  >
                    {active}
                  </motion.span>
                )}
              </AnimatePresence>
            </motion.button>
          </motion.div>
        )}
      </header>

      {/* collections */}
      {lists.length > 0 && (
        <div className="no-scrollbar mt-3 flex gap-2 overflow-x-auto px-5 pb-1">
          {lists.map((l) => {
            const on = filters.list === l.name
            return (
              <motion.button
                key={l.name}
                whileTap={{ scale: 0.94 }}
                onClick={() => {
                  tap()
                  onFilters({ ...filters, list: on ? null : l.name })
                }}
                className={`flex shrink-0 items-center gap-1.5 rounded-2xl border-[1.5px] px-3.5 py-2 text-[13.5px] font-bold whitespace-nowrap transition-colors ${on ? 'border-accent bg-accent text-white' : 'border-line bg-surface text-ink-2'}`}
              >
                <Folder className="size-4" strokeWidth={2.4} />
                {l.name}
                <span className="opacity-60">{l.count}</span>
              </motion.button>
            )
          })}
        </div>
      )}
      <AnimatePresence initial={false}>
        {filters.list && (
          <motion.div
            initial={{ opacity: 0, height: 0 }}
            animate={{ opacity: 1, height: 'auto' }}
            exit={{ opacity: 0, height: 0 }}
            className="overflow-hidden px-5"
          >
            <div className="mt-2 flex items-center gap-2">
              <motion.button
                whileTap={{ scale: 0.96 }}
                disabled={listTodo.length === 0}
                onClick={() => {
                  tap()
                  onPlan(listTodo.slice(0, 8).map((i) => i.id))
                }}
                className="gel flex h-10 flex-1 items-center justify-center gap-1.5 rounded-xl text-[13.5px] font-bold text-white disabled:opacity-50"
              >
                <Sparkles className="size-4" strokeWidth={2.4} />
                Plan a day from “{filters.list}”
              </motion.button>
              <motion.button
                whileTap={{ scale: 0.92 }}
                onClick={() => {
                  tap()
                  onEditList(filters.list!)
                }}
                aria-label="Rename or delete list"
                className="grid size-10 place-items-center rounded-xl glass text-ink-2"
              >
                <MoreHorizontal className="size-5" />
              </motion.button>
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      {/* category chips */}
      {(chips.length > 1 || (tab === 'todo' && base.length > 1)) && (
        <LayoutGroup id="chips">
          <div className="no-scrollbar mt-3 flex gap-2 overflow-x-auto px-5 pb-1">
            {tab === 'todo' && base.length > 1 && (
              <motion.button
                whileTap={{ scale: 0.94 }}
                onClick={() => {
                  tap()
                  toggleNear()
                }}
                className={`flex shrink-0 items-center gap-1.5 rounded-full px-4 py-2 text-[13.5px] font-semibold whitespace-nowrap transition-colors ${nearest ? 'bg-accent text-white' : 'glass text-ink-2'}`}
              >
                {locStatus === 'asking' ? (
                  <Loader2 className="size-4 animate-spin" />
                ) : (
                  <LocateFixed className="size-4" strokeWidth={2.4} />
                )}
                Near me
              </motion.button>
            )}
            <Chip active={filters.categories.length === 0} onClick={() => onFilters({ ...filters, categories: [] })}>
              All
            </Chip>
            {chips.map((c) => (
              <Chip key={c.id} active={filters.categories.includes(c.id)} onClick={() => toggleCat(c.id)}>
                <CatArt name={c.id} size={17} className="mr-1 -mt-0.5 inline-block align-middle" />
                {c.label}
                <span className="ml-1.5 opacity-50">{counts[c.id]}</span>
              </Chip>
            ))}
          </div>
        </LayoutGroup>
      )}

      <div className="mt-4 px-4">
        <AnimatePresence>
          {isFiltered && visible.length > 0 && (
            <motion.div
              initial={{ opacity: 0, height: 0 }}
              animate={{ opacity: 1, height: 'auto' }}
              exit={{ opacity: 0, height: 0 }}
              className="overflow-hidden"
            >
              <div className="flex items-center justify-between px-2 pb-2.5 text-[12.5px] text-ink-3">
                <span>
                  Showing {visible.length} of {base.length}
                </span>
                <button onClick={() => onFilters(DEFAULT_FILTERS)} className="font-bold text-accent-ink">
                  Clear all
                </button>
              </div>
            </motion.div>
          )}
        </AnimatePresence>
        {visible.length === 0 && isFiltered && base.length > 0 ? (
          <motion.div
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            className="mt-4 flex flex-col items-center rounded-[28px] border-2 border-dashed border-line px-6 py-10 text-center"
          >
            <CatArt name="search" size={52} />
            <h3 className="mt-3 text-[18px] font-bold tracking-tight">No matches</h3>
            <p className="mt-1 max-w-[240px] text-[14px] text-ink-2">Try another search or loosen your filters.</p>
            <motion.button
              whileTap={{ scale: 0.95 }}
              onClick={() => onFilters(DEFAULT_FILTERS)}
              className="mt-4 rounded-full bg-ink px-5 py-2.5 text-[14px] font-bold text-paper"
            >
              Clear filters
            </motion.button>
          </motion.div>
        ) : visible.length === 0 ? (
          <EmptyState tab={tab} hasAny={items.length > 0} onAdd={onAdd} />
        ) : (
          <ul className="flex flex-col gap-2.5">
            <AnimatePresence mode="popLayout" initial={false}>
              {visible.map((item, i) => (
                <ItemCard
                  key={item.id}
                  item={item}
                  index={i}
                  owner={item.owner && item.owner !== me.id ? profiles[item.owner] : undefined}
                  distance={here ? distanceTo(item, here) : null}
                  onOpen={onOpen}
                  onToggle={onToggle}
                  onDelete={onDelete}
                />
              ))}
            </AnimatePresence>
          </ul>
        )}
        {visible.length > 0 && tab === 'todo' && (
          <p className="mt-5 text-center text-[12px] text-ink-3">Swipe right when you've been · left to delete</p>
        )}
      </div>
    </div>
  )
})

function Chip({ active, onClick, children }: { active: boolean; onClick: () => void; children: React.ReactNode }) {
  return (
    <motion.button
      whileTap={{ scale: 0.94 }}
      onClick={() => {
        tap()
        onClick()
      }}
      className={`relative shrink-0 rounded-full px-4 py-2 text-[13.5px] font-semibold whitespace-nowrap transition-colors ${active ? 'text-paper' : 'text-ink-2'}`}
    >
      {active ? (
        <motion.span
          layoutId="chip-pill"
          className="absolute inset-0 rounded-full bg-ink"
          transition={{ type: 'spring', stiffness: 500, damping: 38 }}
        />
      ) : (
        <span className="absolute inset-0 rounded-full glass" />
      )}
      <span className="relative">{children}</span>
    </motion.button>
  )
}

function EmptyState({ tab, hasAny, onAdd }: { tab: 'todo' | 'done'; hasAny: boolean; onAdd: () => void }) {
  const emojis: ArtName[] = tab === 'todo' ? ['cafe', 'map', 'activity', 'nature', 'food'] : ['flag', 'camera', 'other']
  return (
    <motion.div
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      className="mt-6 flex flex-col items-center rounded-[28px] border-2 border-dashed border-line px-6 py-10 text-center"
    >
      <div className="relative mb-4 h-16 w-40">
        {emojis.map((e, i) => (
          <motion.span
            key={e}
            className="absolute top-2"
            style={{ left: `${(i / Math.max(emojis.length - 1, 1)) * 80 + 4}%`, translateX: '-50%' }}
            animate={LITE ? undefined : { y: [0, -10, 0] }}
            transition={{ duration: 2.4, repeat: LITE ? 0 : Infinity, delay: i * 0.25, ease: 'easeInOut' }}
          >
            <CatArt name={e} size={38} />
          </motion.span>
        ))}
      </div>
      <h3 className="text-[19px] font-bold tracking-tight">
        {tab === 'todo' ? (hasAny ? 'All explored!' : 'Your list is empty') : 'Nothing explored yet'}
      </h3>
      <p className="mt-1.5 max-w-[260px] text-[14px] text-ink-2">
        {tab === 'todo'
          ? "Add cafés, places and plans — you'll get a few picks every weekend."
          : 'Tick off spots as you visit them and they’ll show up here.'}
      </p>
      {tab === 'todo' && (
        <motion.button
          whileTap={{ scale: 0.95 }}
          onClick={onAdd}
          className="mt-5 rounded-full gel px-6 py-3 text-[14px] font-bold text-white"
        >
          Add your first spot
        </motion.button>
      )}
    </motion.div>
  )
}
