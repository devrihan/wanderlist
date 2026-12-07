import { animate, motion, useMotionValue, useTransform, type PanInfo } from 'framer-motion'
import { LITE } from '../lib/perf'
import { CatArt } from './CatArt'
import { Check, MapPin, Navigation2, Trash2 } from 'lucide-react'
import { forwardRef, memo, useEffect, useRef } from 'react'
import { formatKm } from '../lib/geo'
import { success, thud } from '../lib/haptics'
import { isClosedOn, priceTag } from '../lib/hours'
import { catOf, type Item, type Profile } from '../lib/types'
import { Avatar } from './Avatar'

interface Props {
  item: Item
  index: number
  onOpen: (item: Item) => void
  onToggle: (id: string) => void
  onDelete: (id: string) => void
  /** set when the spot was added by a buddy */
  owner?: Profile
  /** km from the user, when both positions are known */
  distance?: number | null
}

const THRESHOLD = 96

export const ItemCard = memo(forwardRef<HTMLLIElement, Props>(function ItemCard(
  { item, index, onOpen, onToggle, onDelete, owner, distance },
  ref,
) {
  const c = catOf(item.category)
  const price = priceTag(item.info)
  const closed = !item.done && isClosedOn(item, new Date().getDay())
  const hasMeta = !item.done && (distance != null || price || closed)
  const x = useMotionValue(0)
  const delOpacity = useTransform(x, [-THRESHOLD, -24], [1, 0])
  const delScale = useTransform(x, [-THRESHOLD * 1.4, -THRESHOLD, -24], [1.15, 1, 0.6])
  const doneOpacity = useTransform(x, [24, THRESHOLD], [0, 1])
  const doneScale = useTransform(x, [24, THRESHOLD, THRESHOLD * 1.4], [0.6, 1, 1.15])

  // framer-motion still fires onTap at the end of a swipe (the pointer lifts inside the
  // card), which opened the plan. Remember the drag and swallow that one tap.
  const dragged = useRef(false)
  const onDragEnd = (_: unknown, info: PanInfo) => {
    // cleared after the tap handler for this same pointerup has run
    setTimeout(() => (dragged.current = false), 0)
    if (info.offset.x < -THRESHOLD) {
      thud()
      animate(x, -500, { duration: 0.2 }).then(() => onDelete(item.id))
    } else if (info.offset.x > THRESHOLD) {
      success()
      animate(x, 0, { type: 'spring', stiffness: 500, damping: 35 })
      onToggle(item.id)
    }
  }

  return (
    <motion.li
      ref={ref}
      layout={LITE ? false : 'position'}
      initial={LITE ? false : { opacity: 0, y: 16, scale: 0.98 }}
      animate={{ opacity: 1, y: 0, scale: 1 }}
      exit={{ opacity: 0, transition: { duration: LITE ? 0.12 : 0.2 } }}
      transition={{ type: 'spring', stiffness: 380, damping: 32, delay: Math.min(index * 0.035, 0.3) }}
      className="relative list-none"
    >
      {/* swipe backgrounds */}
      <div className="absolute inset-0 flex items-center justify-between overflow-hidden rounded-[22px] px-6">
        <motion.div style={{ opacity: doneOpacity, scale: doneScale }} className="flex items-center gap-2 text-emerald-600">
          <Check className="size-5" strokeWidth={2.8} />
          <span className="text-sm font-bold">{item.done ? 'Undo' : 'Been there'}</span>
        </motion.div>
        <motion.div style={{ opacity: delOpacity, scale: delScale }} className="flex items-center gap-2 text-red-500">
          <span className="text-sm font-bold">Delete</span>
          <Trash2 className="size-5" strokeWidth={2.4} />
        </motion.div>
      </div>

      <motion.div
        style={{ x }}
        drag="x"
        dragDirectionLock
        dragConstraints={{ left: 0, right: 0 }}
        dragElastic={0.55}
        dragSnapToOrigin={false}
        onDragStart={() => (dragged.current = true)}
        onDragEnd={onDragEnd}
        onTap={() => {
          if (dragged.current || Math.abs(x.get()) > 4) return
          onOpen(item)
        }}
        whileTap={{ scale: 0.985 }}
        className="relative flex cursor-pointer items-center gap-3.5 rounded-[22px] bg-surface p-3.5 pr-3 card-shadow"
      >
        <div className="relative shrink-0">
          <div
            className="grid size-12 place-items-center rounded-2xl text-[22px]"
            style={{ background: c.tint, filter: item.done ? 'grayscale(0.7)' : undefined }}
          >
            <CatArt name={item.category} size={30} />
          </div>
          {owner && (
            <span className="absolute -right-1.5 -bottom-1.5">
              <Avatar profile={owner} size={22} ring />
            </span>
          )}
        </div>
        <div className="min-w-0 flex-1">
          <div
            className={`truncate text-[15.5px] font-bold tracking-tight ${item.done ? 'text-ink-3 line-through decoration-2' : ''}`}
          >
            {item.title}
          </div>
          <div className="mt-0.5 flex items-center gap-1 truncate text-[13px] text-ink-2">
            {owner && <span className="shrink-0 font-semibold text-ink-2">@{owner.username} ·</span>}
            {item.location ? (
              <>
                <MapPin className="size-3.5 shrink-0 text-ink-3" />
                <span className="truncate">{item.location}</span>
              </>
            ) : item.note ? (
              <span className="truncate">{item.note}</span>
            ) : (
              <span style={{ color: c.ink }} className="font-semibold">
                {c.label}
              </span>
            )}
          </div>
          {hasMeta && (
            <div className="mt-1 flex items-center gap-1.5 text-[11.5px] font-semibold">
              {distance != null && (
                <span className="flex items-center gap-1 rounded-full bg-paper-2 px-2 py-0.5 text-ink-2">
                  <Navigation2 className="size-3 rotate-45 text-accent" strokeWidth={2.6} />
                  {formatKm(distance)}
                </span>
              )}
              {price && <span className="rounded-full bg-paper-2 px-2 py-0.5 text-ink-2">{price}</span>}
              {closed && <span className="rounded-full bg-amber-500/15 px-2 py-0.5 text-amber-700 dark:text-amber-300">Closed today</span>}
            </div>
          )}
        </div>
        <CheckButton done={item.done} onToggle={() => onToggle(item.id)} />
      </motion.div>
    </motion.li>
  )
}))

function CheckButton({ done, onToggle }: { done: boolean; onToggle: () => void }) {
  // The card around this button is draggable (swipe) and tappable (open). Both use native
  // pointerdown listeners, so a React stopPropagation is too late — stop it natively here,
  // otherwise the card swallows the press and the tick never toggles.
  const ref = useRef<HTMLButtonElement>(null)
  useEffect(() => {
    const el = ref.current
    if (!el) return
    const stop = (e: Event) => e.stopPropagation()
    el.addEventListener('pointerdown', stop)
    return () => el.removeEventListener('pointerdown', stop)
  }, [])
  return (
    <button
      ref={ref}
      type="button"
      aria-label={done ? 'Mark as not visited' : 'Mark as visited'}
      onClick={(e) => {
        e.stopPropagation()
        if (!done) success()
        onToggle()
      }}
      className="grid size-11 shrink-0 place-items-center transition-transform active:scale-[0.85]"
    >
      <motion.div
        className="grid size-7 place-items-center rounded-full border-2"
        initial={false}
        animate={{
          backgroundColor: done ? '#10b981' : 'rgba(255,255,255,0)',
          borderColor: done ? '#10b981' : 'var(--color-line)',
          scale: done ? [1, 1.25, 1] : 1,
        }}
        transition={{ duration: 0.35 }}
      >
        <svg viewBox="0 0 24 24" className="size-4" fill="none" stroke="white" strokeWidth={3.2} strokeLinecap="round" strokeLinejoin="round">
          <motion.path
            d="M5 12.5l4.5 4.5L19 7.5"
            initial={false}
            animate={{ pathLength: done ? 1 : 0 }}
            transition={{ duration: 0.3, delay: done ? 0.08 : 0 }}
          />
        </svg>
      </motion.div>
    </button>
  )
}
