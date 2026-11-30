import { motion } from 'framer-motion'
import { ListTodo, Plus, Sparkles } from 'lucide-react'
import { tap } from '../lib/haptics'

export type Tab = 'list' | 'weekend'

export function TabBar({ tab, onTab, onAdd, badge }: { tab: Tab; onTab: (t: Tab) => void; onAdd: () => void; badge: number }) {
  const tabs = [
    { id: 'list' as const, label: 'My list', Icon: ListTodo },
    { id: 'weekend' as const, label: 'Weekend', Icon: Sparkles },
  ]
  return (
    <div className="pointer-events-none fixed inset-x-0 bottom-safe z-40 flex justify-center px-5">
      <motion.div
        initial={{ y: 80, opacity: 0 }}
        animate={{ y: 0, opacity: 1 }}
        transition={{ type: 'spring', stiffness: 300, damping: 28, delay: 0.15 }}
        className="pointer-events-auto flex items-center gap-2"
      >
        <nav className="flex items-center gap-1 rounded-full bg-ink/92 p-1.5 shadow-2xl shadow-ink/30 backdrop-blur-xl">
          {tabs.map(({ id, label, Icon }) => {
            const active = tab === id
            return (
              <button
                key={id}
                onClick={() => {
                  if (!active) tap()
                  onTab(id)
                }}
                className={`relative flex h-12 items-center gap-2 rounded-full px-4 text-[14px] font-bold transition-colors ${active ? 'text-ink' : 'text-paper/60'}`}
              >
                {active && (
                  <motion.span
                    layoutId="tab-pill"
                    className="absolute inset-0 rounded-full bg-paper"
                    transition={{ type: 'spring', stiffness: 480, damping: 36 }}
                  />
                )}
                <Icon className="relative size-[18px]" strokeWidth={2.4} />
                <span className="relative">{label}</span>
                {id === 'weekend' && badge > 0 && !active && (
                  <span className="relative grid size-5 place-items-center rounded-full bg-accent text-[11px] text-white">{badge}</span>
                )}
              </button>
            )
          })}
        </nav>
        <motion.button
          aria-label="Add a spot"
          whileTap={{ scale: 0.88, rotate: 90 }}
          whileHover={{ scale: 1.05 }}
          onClick={() => {
            tap()
            onAdd()
          }}
          className="grid size-[60px] place-items-center rounded-full bg-accent text-white shadow-2xl shadow-accent/40"
        >
          <Plus className="size-7" strokeWidth={2.6} />
        </motion.button>
      </motion.div>
    </div>
  )
}
