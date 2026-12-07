import { motion } from 'framer-motion'
import { CatArt } from './CatArt'
import { MapPin } from 'lucide-react'
import { tap } from '../lib/haptics'
import { activeCount, DEFAULT_FILTERS, SORTS, type Filters } from '../lib/filters'
import { CATEGORIES, type Profile } from '../lib/types'
import { Avatar } from './Avatar'
import { Sheet } from './Sheet'

interface Props {
  open: boolean
  onClose: () => void
  filters: Filters
  onChange: (f: Filters) => void
  resultCount: number
  /** me first, then buddies */
  people: Profile[]
  me: string
}

export function FilterSheet({ open, onClose, filters, onChange, resultCount, people, me }: Props) {
  const set = (patch: Partial<Filters>) => {
    tap()
    onChange({ ...filters, ...patch })
  }
  const active = activeCount(filters)

  return (
    <Sheet
      open={open}
      onClose={onClose}
      title={
        <div className="flex items-baseline justify-between">
          <h2 className="text-[26px] font-bold tracking-tight">
            Filter <span className="font-serif text-[30px] font-normal text-accent italic">&amp; sort</span>
          </h2>
          {active > 0 && (
            <button
              onClick={() => set({ ...DEFAULT_FILTERS, query: filters.query })}
              className="text-[13px] font-bold text-accent-ink"
            >
              Reset
            </button>
          )}
        </div>
      }
    >
      <div className="flex flex-col gap-5 pt-2 pb-2">
        <div>
          <Label>Sort by</Label>
          <div className="overflow-hidden rounded-[22px] bg-surface card-shadow">
            {SORTS.map((s, i) => {
              const on = filters.sort === s.id
              return (
                <button
                  key={s.id}
                  onClick={() => set({ sort: s.id })}
                  className={`flex w-full items-center gap-3 px-4 py-3.5 text-left ${i ? 'border-t border-line/70' : ''}`}
                >
                  <div className="flex-1">
                    <div className={`text-[15px] font-bold ${on ? 'text-ink' : 'text-ink-2'}`}>{s.label}</div>
                    <div className="text-[12.5px] text-ink-3">{s.hint}</div>
                  </div>
                  <div
                    className={`grid size-6 place-items-center rounded-full border-2 transition-colors ${on ? 'border-accent' : 'border-line'}`}
                  >
                    {on && (
                      <motion.span
                        layoutId="sort-dot"
                        className="size-3 rounded-full bg-accent"
                        transition={{ type: 'spring', stiffness: 500, damping: 34 }}
                      />
                    )}
                  </div>
                </button>
              )
            })}
          </div>
        </div>

        <div>
          <Label>Categories {filters.categories.length > 0 && `· ${filters.categories.length}`}</Label>
          <div className="grid grid-cols-3 gap-2">
            {CATEGORIES.map((c) => {
              const on = filters.categories.includes(c.id)
              return (
                <motion.button
                  key={c.id}
                  whileTap={{ scale: 0.94 }}
                  onClick={() =>
                    set({
                      categories: on ? filters.categories.filter((x) => x !== c.id) : [...filters.categories, c.id],
                    })
                  }
                  className="flex flex-col items-center gap-1 rounded-2xl border-[1.5px] px-2 py-3 text-[13px] font-semibold transition-colors"
                  style={{
                    background: on ? c.tint : 'var(--color-surface)',
                    borderColor: on ? c.ink : 'var(--color-line)',
                    color: on ? c.ink : 'var(--color-ink-2)',
                  }}
                >
                  <motion.span className="text-2xl leading-none" animate={{ scale: on ? 1.15 : 1 }}>
                    <CatArt name={c.id} size={22} />
                  </motion.span>
                  {c.label}
                </motion.button>
              )
            })}
          </div>
        </div>

        {people.length > 1 && (
          <div>
            <Label>Added by {filters.owners.length > 0 && `· ${filters.owners.length}`}</Label>
            <div className="no-scrollbar -mx-6 flex gap-2 overflow-x-auto px-6 pb-1">
              {people.map((p) => {
                const on = filters.owners.includes(p.id)
                return (
                  <motion.button
                    key={p.id}
                    whileTap={{ scale: 0.92 }}
                    onClick={() =>
                      set({ owners: on ? filters.owners.filter((x) => x !== p.id) : [...filters.owners, p.id] })
                    }
                    className={`flex shrink-0 items-center gap-2 rounded-full border-[1.5px] py-1.5 pr-4 pl-1.5 text-[13.5px] font-bold transition-colors ${on ? 'border-ink bg-ink text-paper' : 'border-line bg-surface text-ink-2'}`}
                  >
                    <Avatar profile={p} size={28} />
                    {p.id === me ? 'Me' : `@${p.username}`}
                  </motion.button>
                )
              })}
            </div>
          </div>
        )}

        <button
          onClick={() => set({ withLocation: !filters.withLocation })}
          className="flex items-center gap-3.5 rounded-[22px] bg-surface p-4 text-left card-shadow"
        >
          <div className="grid size-10 place-items-center rounded-2xl bg-paper-2 text-ink-2">
            <MapPin className="size-[18px]" />
          </div>
          <div className="flex-1">
            <div className="text-[15px] font-bold">Has a location</div>
            <div className="text-[12.5px] text-ink-3">Only spots you've added an address for</div>
          </div>
          <div
            className={`flex h-8 w-[52px] items-center rounded-full p-1 transition-colors duration-300 ${filters.withLocation ? 'justify-end bg-accent' : 'justify-start bg-ink/15'}`}
          >
            <motion.span layout transition={{ type: 'spring', stiffness: 600, damping: 32 }} className="size-6 rounded-full bg-white shadow" />
          </div>
        </button>

        <motion.button
          whileTap={{ scale: 0.97 }}
          onClick={onClose}
          className="flex h-14 items-center justify-center rounded-2xl bg-ink text-[16px] font-bold text-paper shadow-lg shadow-ink/20"
        >
          Show {resultCount} {resultCount === 1 ? 'spot' : 'spots'}
        </motion.button>
      </div>
    </Sheet>
  )
}

function Label({ children }: { children: React.ReactNode }) {
  return <div className="mb-2 px-1 text-[12px] font-bold tracking-[0.08em] text-ink-3 uppercase">{children}</div>
}
