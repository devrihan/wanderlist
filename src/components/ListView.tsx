import { AnimatePresence, LayoutGroup, motion } from 'framer-motion'
import { Settings2, Sun } from 'lucide-react'
import { useMemo, useState } from 'react'
import { tap } from '../lib/haptics'
import { CATEGORIES, type CategoryId, type Item } from '../lib/types'
import { ItemCard } from './ItemCard'

interface Props {
  items: Item[]
  now: Date
  onOpen: (item: Item) => void
  onToggle: (id: string) => void
  onDelete: (id: string) => void
  onAdd: () => void
  onSettings: () => void
}

type Filter = 'all' | CategoryId

export function weekendLabel(now: Date) {
  const d = now.getDay()
  if (d === 6 || d === 0) return "It's the weekend 🎉"
  if (d === 5) return 'Weekend starts tonight'
  const n = 6 - d
  return `Weekend in ${n} day${n === 1 ? '' : 's'}`
}

export function ListView({ items, now, onOpen, onToggle, onDelete, onAdd, onSettings }: Props) {
  const [tab, setTab] = useState<'todo' | 'done'>('todo')
  const [filter, setFilter] = useState<Filter>('all')

  const todo = items.filter((i) => !i.done)
  const done = items.filter((i) => i.done)
  const base = tab === 'todo' ? todo : [...done].sort((a, b) => (b.doneAt ?? 0) - (a.doneAt ?? 0))
  const visible = filter === 'all' ? base : base.filter((i) => i.category === filter)

  const counts = useMemo(() => {
    const m: Record<string, number> = {}
    for (const i of base) m[i.category] = (m[i.category] ?? 0) + 1
    return m
  }, [base])

  const chips = CATEGORIES.filter((c) => counts[c.id])

  return (
    <div className="pt-safe pb-36">
      <header className="px-5">
        <div className="flex items-center justify-between">
          <motion.div
            initial={{ opacity: 0, y: -6 }}
            animate={{ opacity: 1, y: 0 }}
            className="flex items-center gap-1.5 rounded-full bg-white/70 py-1.5 pr-3 pl-2 text-[12.5px] font-semibold text-ink-2 card-shadow"
          >
            <motion.span
              animate={{ rotate: 360 }}
              transition={{ duration: 18, repeat: Infinity, ease: 'linear' }}
              className="grid place-items-center"
            >
              <Sun className="size-4 text-accent" strokeWidth={2.5} />
            </motion.span>
            {weekendLabel(now)}
          </motion.div>
          <motion.button
            whileTap={{ scale: 0.9, rotate: -30 }}
            onClick={() => {
              tap()
              onSettings()
            }}
            aria-label="Settings"
            className="grid size-10 place-items-center rounded-full bg-white/70 text-ink-2 card-shadow"
          >
            <Settings2 className="size-[19px]" />
          </motion.button>
        </div>

        <motion.h1
          initial={{ opacity: 0, y: 12 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.05, type: 'spring', stiffness: 300, damping: 30 }}
          className="mt-6 text-[40px] leading-[1.02] font-extrabold tracking-[-0.035em]"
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
                  setTab(id)
                  setFilter('all')
                }}
                className={`relative flex-1 rounded-xl py-2.5 text-[14px] font-bold transition-colors ${tab === id ? 'text-ink' : 'text-ink-3'}`}
              >
                {tab === id && (
                  <motion.span
                    layoutId="seg-pill"
                    className="absolute inset-0 rounded-xl bg-white card-shadow"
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
      </header>

      {/* category chips */}
      {chips.length > 1 && (
        <LayoutGroup id="chips">
          <div className="no-scrollbar mt-4 flex gap-2 overflow-x-auto px-5 pb-1">
            <Chip active={filter === 'all'} onClick={() => setFilter('all')}>
              All
            </Chip>
            {chips.map((c) => (
              <Chip key={c.id} active={filter === c.id} onClick={() => setFilter(c.id)}>
                <span className="mr-1">{c.emoji}</span>
                {c.label}
                <span className="ml-1.5 opacity-50">{counts[c.id]}</span>
              </Chip>
            ))}
          </div>
        </LayoutGroup>
      )}

      <div className="mt-4 px-4">
        {visible.length === 0 ? (
          <EmptyState tab={tab} hasAny={items.length > 0} onAdd={onAdd} />
        ) : (
          <ul className="flex flex-col gap-2.5">
            <AnimatePresence mode="popLayout" initial={true}>
              {visible.map((item, i) => (
                <ItemCard
                  key={item.id}
                  item={item}
                  index={i}
                  onOpen={() => onOpen(item)}
                  onToggle={() => onToggle(item.id)}
                  onDelete={() => onDelete(item.id)}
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
}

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
        <span className="absolute inset-0 rounded-full border-[1.5px] border-line bg-white/60" />
      )}
      <span className="relative">{children}</span>
    </motion.button>
  )
}

function EmptyState({ tab, hasAny, onAdd }: { tab: 'todo' | 'done'; hasAny: boolean; onAdd: () => void }) {
  const emojis = tab === 'todo' ? ['☕', '🗺️', '🎨', '🌿', '🍜'] : ['🏁', '📸', '✨']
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
            className="absolute top-3 text-3xl"
            style={{ left: `${(i / Math.max(emojis.length - 1, 1)) * 80 + 4}%`, translateX: '-50%' }}
            animate={{ y: [0, -10, 0] }}
            transition={{ duration: 2.4, repeat: Infinity, delay: i * 0.25, ease: 'easeInOut' }}
          >
            {e}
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
          className="mt-5 rounded-full bg-accent px-6 py-3 text-[14px] font-bold text-white shadow-lg shadow-accent/30"
        >
          Add your first spot
        </motion.button>
      )}
    </motion.div>
  )
}
