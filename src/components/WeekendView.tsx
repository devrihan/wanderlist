import { AnimatePresence, motion } from 'framer-motion'
import { LITE } from '../lib/perf'
import { CatArt } from './CatArt'
import { AlertTriangle, Bell, BellOff, Check, ChevronRight, Clock, Dices, Navigation, RefreshCw, Sparkles, Wallet } from 'lucide-react'
import { mapsUrl } from '../lib/ai'
import { forwardRef, memo, useState } from 'react'
import { success, tap, thud } from '../lib/haptics'
import { catOf, WEEKDAYS_LONG, type Item, type Profile, type Settings } from '../lib/types'
import { Avatar } from './Avatar'
import { formatTime, reminderDates } from '../lib/weekend'
import { weekendWarning } from '../lib/hours'
import { weekendLabel } from './ListView'

interface Props {
  picks: Item[]
  pendingCount: number
  settings: Settings
  now: Date
  permission: string
  onShuffle: () => void
  onSwap: (id: string) => boolean
  onDone: (id: string) => void
  onOpen: (item: Item) => void
  onAdd: () => void
  onSettings: () => void
  onEnableNotifications: () => void
  me: string
  profiles: Record<string, Profile>
  onPlan: (ids: string[]) => void
}


function weekendRange(now: Date) {
  const sat = new Date(now)
  const d = now.getDay()
  sat.setDate(now.getDate() + (d === 0 ? -1 : 6 - d))
  const sun = new Date(sat)
  sun.setDate(sat.getDate() + 1)
  const f = (x: Date) => x.toLocaleDateString(undefined, { weekday: 'short', day: 'numeric', month: 'short' })
  return `${f(sat)} – ${f(sun)}`
}

export const WeekendView = memo(function WeekendView(p: Props) {
  const [spin, setSpin] = useState(0)
  const next = reminderDates(p.settings, 1, p.now)[0]
  const label = weekendLabel(p.now)
  const notifOk = p.permission === 'granted' || p.permission === 'web'

  return (
    <div className="pt-safe pb-36">
      <div className="px-5">
        <motion.h1
          initial={{ opacity: 0, y: 12 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ type: 'spring', stiffness: 300, damping: 30 }}
          className="mt-3 text-[40px] leading-[1.02] font-extrabold tracking-[-0.035em]"
        >
          This
          <br />
          <span className="font-serif text-[50px] font-normal tracking-[-0.01em] text-accent italic">weekend</span>
        </motion.h1>
        <p className="mt-2 text-[14px] text-ink-2">{weekendRange(p.now)}</p>

        {/* hero */}
        <motion.div
          initial={{ opacity: 0, scale: 0.96 }}
          animate={{ opacity: 1, scale: 1 }}
          transition={{ type: 'spring', stiffness: 260, damping: 26, delay: 0.05 }}
          className="relative mt-5 overflow-hidden rounded-[28px] p-5 text-white"
          style={{ background: 'linear-gradient(135deg, #FF4F8B 0%, #FF8AB3 45%, #B794FF 100%)' }}
        >
          <motion.div
            className="absolute -top-14 -right-10 size-44 rounded-full bg-white/20 blur-[2px]"
            animate={LITE ? undefined : { scale: [1, 1.08, 1], rotate: [0, 20, 0] }}
            transition={{ duration: 8, repeat: Infinity, ease: 'easeInOut' }}
          />
          <motion.div
            className="absolute -bottom-16 -left-8 size-40 rounded-full bg-[#FFD27A]/40 blur-xl"
            animate={LITE ? undefined : { x: [0, 20, 0] }}
            transition={{ duration: 7, repeat: Infinity, ease: 'easeInOut' }}
          />
          <div className="relative">
            <div className="text-[12px] font-bold tracking-[0.12em] uppercase opacity-85">{label}</div>
            <div className="mt-1 font-serif text-[32px] leading-tight">
              {p.picks.length ? (
                <>
                  {p.picks.length === 1 ? 'One idea' : `${p.picks.length} ideas`} <em>for you</em>
                </>
              ) : (
                <>
                  Nothing <em>planned</em> yet
                </>
              )}
            </div>
            <motion.button
              whileTap={{ scale: 0.95 }}
              disabled={p.pendingCount < 2}
              onClick={() => {
                thud()
                setSpin((s) => s + 1)
                p.onShuffle()
              }}
              className="mt-4 flex items-center gap-2 rounded-full bg-white/95 py-2.5 pr-4 pl-3 text-[14px] font-bold text-accent-ink shadow-lg shadow-black/10 disabled:opacity-60"
            >
              <motion.span animate={{ rotate: spin * 360 }} transition={{ type: 'spring', stiffness: 200, damping: 15 }}>
                <Dices className="size-[18px]" />
              </motion.span>
              Shuffle picks
            </motion.button>
          </div>
        </motion.div>

        {/* picks */}
        <div className="relative mt-4 flex flex-col gap-3">
          <AnimatePresence mode="popLayout" initial={true}>
            {p.picks.map((item, i) => (
              <PickCard
                key={item.id}
                item={item}
                index={i}
                canSwap={p.pendingCount > p.picks.length}
                owner={item.owner && item.owner !== p.me ? p.profiles[item.owner] : undefined}
                onSwap={() => p.onSwap(item.id)}
                onDone={() => p.onDone(item.id)}
                onOpen={() => p.onOpen(item)}
              />
            ))}
          </AnimatePresence>
        </div>

        {p.picks.length > 0 && (
          <motion.button
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ delay: 0.25 }}
            whileTap={{ scale: 0.97 }}
            onClick={() => {
              tap()
              p.onPlan(p.picks.map((i) => i.id))
            }}
            className="gel mt-3 flex h-14 w-full items-center justify-center gap-2 rounded-[20px] text-[15px] font-bold text-white"
          >
            <Sparkles className="size-[18px]" strokeWidth={2.4} />
            Plan my day with {p.picks.length === 1 ? 'this' : 'these'}
          </motion.button>
        )}

        {p.pendingCount === 0 && (
          <motion.button
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            whileTap={{ scale: 0.97 }}
            onClick={p.onAdd}
            className="mt-1 w-full rounded-[24px] border-2 border-dashed border-line py-8 text-center"
          >
            <CatArt name="map" size={44} className="mx-auto" />
            <div className="mt-2 text-[15px] font-bold">Add a few spots</div>
            <div className="mt-0.5 text-[13px] text-ink-2">We'll pick from them every week.</div>
          </motion.button>
        )}
        {p.pendingCount > 0 && p.pendingCount < p.settings.picks && (
          <p className="mt-3 px-2 text-center text-[12.5px] text-ink-3">
            Add more to your list to get {p.settings.picks} ideas each weekend.
          </p>
        )}

        {/* reminder */}
        <motion.button
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.2 }}
          whileTap={{ scale: 0.98 }}
          onClick={() => {
            tap()
            if (!notifOk && p.settings.enabled) p.onEnableNotifications()
            else p.onSettings()
          }}
          className="mt-5 flex w-full items-center gap-3.5 rounded-[22px] bg-surface p-4 text-left card-shadow"
        >
          <div
            className={`grid size-11 place-items-center rounded-2xl ${p.settings.enabled && notifOk ? 'bg-accent/12 text-accent' : 'bg-paper-2 text-ink-3'}`}
          >
            {p.settings.enabled && notifOk ? <Bell className="size-5" /> : <BellOff className="size-5" />}
          </div>
          <div className="min-w-0 flex-1">
            {!p.settings.enabled ? (
              <>
                <div className="text-[15px] font-bold">Weekly nudge is off</div>
                <div className="text-[13px] text-ink-2">Turn it on in settings</div>
              </>
            ) : !notifOk ? (
              <>
                <div className="text-[15px] font-bold">Enable notifications</div>
                <div className="text-[13px] text-ink-2">So we can nudge you every {WEEKDAYS_LONG[p.settings.weekday]}</div>
              </>
            ) : (
              <>
                <div className="text-[15px] font-bold">Next nudge</div>
                <div className="text-[13px] text-ink-2">
                  {next?.toLocaleDateString(undefined, { weekday: 'long', day: 'numeric', month: 'short' })} ·{' '}
                  {formatTime(p.settings.hour, p.settings.minute)}
                </div>
              </>
            )}
          </div>
          <ChevronRight className="size-5 text-ink-3" />
        </motion.button>
      </div>
    </div>
  )
})


const PickCard = forwardRef<
  HTMLDivElement,
  { item: Item; index: number; canSwap: boolean; onSwap: () => void; onDone: () => void; onOpen: () => void; owner?: Profile }
>(function PickCard({ item, index, canSwap, onSwap, onDone, onOpen, owner }, ref) {
  const c = catOf(item.category)
  const [swapSpin, setSwapSpin] = useState(0)
  const warn = weekendWarning(item)
  const price = item.info?.free ? 'Free' : item.info?.price
  const hours = item.info?.hours
  return (
    <motion.div
      ref={ref}
      layout
      initial={{ opacity: 0, y: 24, rotate: index % 2 ? 2 : -2, scale: 0.95 }}
      animate={{ opacity: 1, y: 0, rotate: 0, scale: 1 }}
      exit={{ opacity: 0, x: index % 2 ? -60 : 60, rotate: index % 2 ? -6 : 6, scale: 0.9, transition: { duration: 0.22 } }}
      transition={{ type: 'spring', stiffness: 320, damping: 28, delay: 0.08 + index * 0.07 }}
      className="rounded-[24px] bg-surface p-4 card-shadow"
    >
      <div className="flex items-start gap-3.5">
        <div className="grid size-14 shrink-0 place-items-center rounded-[18px] text-[26px]" style={{ background: c.tint }}>
          <CatArt name={item.category} size={36} />
        </div>
        <div className="min-w-0 flex-1 pt-0.5">
          <div className="flex items-center gap-2">
            <span className="font-serif text-[15px] text-ink-3 italic">0{index + 1}</span>
            <span className="text-[11px] font-bold tracking-[0.08em] uppercase" style={{ color: c.ink }}>
              {c.label}
            </span>
          </div>
          <div className="mt-0.5 text-[18px] leading-snug font-bold tracking-tight">{item.title}</div>
          {item.location && <div className="mt-0.5 truncate text-[13px] text-ink-2">{item.location}</div>}
          {owner && (
            <div className="mt-1.5 flex items-center gap-1.5 text-[12px] font-semibold text-ink-2">
              <Avatar profile={owner} size={18} />
              Added by @{owner.username}
            </div>
          )}
          {item.note && <div className="mt-1.5 line-clamp-2 text-[13px] text-ink-2 italic">“{item.note}”</div>}
        </div>
      </div>
      {(price || hours || warn) && (
        <div className="mt-3 flex flex-wrap gap-1.5">
          {warn && (
            <span className="flex items-center gap-1.5 rounded-full bg-amber-500/15 px-2.5 py-1 text-[12px] font-bold text-amber-700 dark:text-amber-300">
              <AlertTriangle className="size-3.5" /> {warn}
            </span>
          )}
          {price && (
            <span className="flex max-w-full items-center gap-1.5 rounded-full bg-paper-2 px-2.5 py-1 text-[12px] font-semibold text-ink-2">
              <Wallet className="size-3.5 shrink-0" /> <span className="truncate">{price}</span>
            </span>
          )}
          {hours && (
            <span className="flex max-w-full items-center gap-1.5 rounded-full bg-paper-2 px-2.5 py-1 text-[12px] font-semibold text-ink-2">
              <Clock className="size-3.5 shrink-0" /> <span className="truncate">{hours}</span>
            </span>
          )}
        </div>
      )}
      <div className="mt-3.5 flex gap-2">
        <motion.a
          whileTap={{ scale: 0.96 }}
          href={mapsUrl(item)}
          target="_blank"
          rel="noreferrer"
          onClick={() => tap()}
          className="flex h-10 flex-1 items-center justify-center gap-1.5 rounded-xl bg-ink text-[13px] font-bold text-paper"
        >
          <Navigation className="size-3.5" strokeWidth={2.6} />
          Go
        </motion.a>
        <motion.button
          whileTap={{ scale: 0.96 }}
          onClick={() => {
            tap()
            onOpen()
          }}
          className="flex h-10 flex-1 items-center justify-center gap-1.5 rounded-xl bg-accent/10 text-[13px] font-bold text-accent-ink"
        >
          <Sparkles className="size-3.5" strokeWidth={2.6} />
          Details
        </motion.button>
        {canSwap && (
          <motion.button
            whileTap={{ scale: 0.92 }}
            aria-label="Swap for another idea"
            onClick={() => {
              tap()
              setSwapSpin((s) => s + 1)
              onSwap()
            }}
            className="grid size-10 place-items-center rounded-xl bg-paper-2 text-ink-2"
          >
            <motion.span animate={{ rotate: swapSpin * 180 }} className="grid place-items-center">
              <RefreshCw className="size-4" strokeWidth={2.4} />
            </motion.span>
          </motion.button>
        )}
        <motion.button
          whileTap={{ scale: 0.92 }}
          aria-label="Mark as visited"
          onClick={() => {
            success()
            onDone()
          }}
          className="flex h-10 items-center gap-1.5 rounded-xl bg-emerald-50 px-3.5 text-[13px] font-bold text-emerald-700"
        >
          <Check className="size-4" strokeWidth={2.8} />
          Been
        </motion.button>
      </div>
    </motion.div>
  )
})
