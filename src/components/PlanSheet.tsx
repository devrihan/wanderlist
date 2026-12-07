import { Share } from '@capacitor/share'
import { AnimatePresence, motion } from 'framer-motion'
import { ArrowLeft, Car, Check, Clock, Loader2, Map as MapIcon, Plus, Route, Share2, Sparkles, TrainFront, X } from 'lucide-react'
import { useEffect, useMemo, useState } from 'react'
import { planDay, type DayPlan, type PlanRequest, type Transport } from '../lib/ai'
import { distanceTo, formatKm, km, posOf } from '../lib/geo'
import { success, tap } from '../lib/haptics'
import { isClosedOn } from '../lib/hours'
import { catOf, WEEKDAYS_LONG, type Item, type LatLng } from '../lib/types'
import { CatArt } from './CatArt'
import { Sheet } from './Sheet'

interface Props {
  open: boolean
  /** Spots to start with (weekend picks, a list, a map area). */
  initial: string[]
  /** Every spot still to visit, to add more from. */
  items: Item[]
  here: LatLng | null
  now: Date
  onClose: () => void
  onOpen: (item: Item) => void
}

const STARTS = ['9:00 AM', '11:00 AM', '2:00 PM', '5:00 PM']
const TRANSPORTS: { id: Transport; label: string; Icon: typeof Car }[] = [
  { id: 'cab', label: 'Cab / auto', Icon: Car },
  { id: 'transit', label: 'Metro & walk', Icon: TrainFront },
  { id: 'own', label: 'Own ride', Icon: Route },
]
const MAX = 8

/** Today, plus the coming Saturday and Sunday. */
function dayOptions(now: Date) {
  const out: { label: string; date: Date }[] = []
  const add = (d: Date, label: string) => {
    if (!out.some((o) => o.date.toDateString() === d.toDateString())) out.push({ label, date: d })
  }
  add(now, 'Today')
  for (let k = 1; k <= 7 && out.length < 3; k++) {
    const d = new Date(now)
    d.setDate(now.getDate() + k)
    if (d.getDay() === 6 || d.getDay() === 0) add(d, k === 1 ? 'Tomorrow' : WEEKDAYS_LONG[d.getDay()])
  }
  return out
}

// The last plan survives closing the sheet for this session.
let lastPlan: { key: string; plan: DayPlan; ids: string[]; day: number } | null = null

export function PlanSheet({ open, initial, items, here, now, onClose, onOpen }: Props) {
  const [ids, setIds] = useState<string[]>([])
  const days = useMemo(() => dayOptions(now), [now])
  const [dayIdx, setDayIdx] = useState(0)
  const [start, setStart] = useState(STARTS[1])
  const [transport, setTransport] = useState<Transport>('cab')
  const [picking, setPicking] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [plan, setPlan] = useState<DayPlan | null>(null)

  const initialKey = initial.join(',')
  useEffect(() => {
    if (!open) return
    setError(null)
    setPicking(false)
    // Reopening with the same spots shows the plan made before.
    if (lastPlan && lastPlan.key === initialKey) {
      setIds(lastPlan.ids)
      setPlan(lastPlan.plan)
      setDayIdx(lastPlan.day)
      return
    }
    setIds(initial.filter((id) => items.some((i) => i.id === id)).slice(0, MAX))
    setPlan(null)
    // Weekends by default when there's a weekend coming.
    setDayIdx(days.length > 1 && now.getDay() !== 6 && now.getDay() !== 0 ? 1 : 0)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, initialKey])

  const byId = useMemo(() => new Map(items.map((i) => [i.id, i])), [items])
  const chosen = ids.map((id) => byId.get(id)).filter((x): x is Item => !!x)
  const day = days[Math.min(dayIdx, days.length - 1)]

  // Add-more list: closest to the chosen spots (or to you) first.
  const others = useMemo(() => {
    const center = chosen.map(posOf).find(Boolean) ?? here
    return items
      .filter((i) => !i.done && !ids.includes(i.id))
      .sort((a, b) => (distanceTo(a, center ?? null) ?? 1e9) - (distanceTo(b, center ?? null) ?? 1e9))
  }, [items, ids, chosen, here])

  const make = async () => {
    if (!chosen.length || busy) return
    tap()
    setBusy(true)
    setError(null)
    const weekday = day.date.getDay()
    const req: PlanRequest = {
      day: `${WEEKDAYS_LONG[weekday]}${day.label === 'Today' ? ' (today)' : ''}`,
      start,
      transport,
      from: here ? { label: 'their current location', ...here } : undefined,
      spots: chosen.map((i) => {
        const p = posOf(i)
        return {
          id: i.id,
          title: i.title,
          category: catOf(i.category).label,
          where: i.location || i.info?.address || '',
          hours: i.info?.hours,
          closedToday: isClosedOn(i, weekday) || undefined,
          bestTime: i.info?.bestTime,
          price: i.info?.price,
          ...(p ?? {}),
        }
      }),
    }
    // Straight-line distances between everything we can place.
    const placed = chosen.flatMap((i) => ((p) => (p ? [{ name: i.title, p }] : []))(posOf(i)))
    if (here) placed.unshift({ name: 'start', p: here })
    if (placed.length > 1) {
      req.distances = {}
      for (let a = 0; a < placed.length; a++)
        for (let b = a + 1; b < placed.length; b++) req.distances[`${placed[a].name} → ${placed[b].name}`] = km(placed[a].p, placed[b].p)
    }
    try {
      const p = await planDay(req)
      lastPlan = { key: initialKey, plan: p, ids, day: dayIdx }
      setPlan(p)
      success()
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
    }
  }

  const routeUrl = (p: DayPlan) => {
    const stops = p.stops.map((s) => byId.get(s.id)).filter((x): x is Item => !!x)
    const point = (i: Item) => {
      const pos = posOf(i)
      return pos && !i.geo?.approx ? `${pos.lat},${pos.lng}` : [i.title, i.location || i.info?.address].filter(Boolean).join(', ')
    }
    const dest = stops[stops.length - 1]
    const mode = transport === 'transit' ? 'transit' : 'driving'
    const q = new URLSearchParams({ api: '1', destination: point(dest), travelmode: mode })
    if (stops.length > 1) q.set('waypoints', stops.slice(0, -1).map(point).join('|'))
    return `https://www.google.com/maps/dir/?${q.toString().replace(/%7C/g, '|')}`
  }

  const share = async (p: DayPlan) => {
    tap()
    const lines = [
      `${p.title} — ${WEEKDAYS_LONG[day.date.getDay()]}`,
      p.summary,
      '',
      ...p.stops.map((s) => `${s.time} · ${byId.get(s.id)?.title ?? ''}${s.note ? ` — ${s.note}` : ''}`),
      '',
      'Planned with Wanderlist',
    ]
    const text = lines.filter((l, i) => l || lines[i - 1]).join('\n')
    try {
      await Share.share({ title: p.title, text })
    } catch {
      /* cancelled */
    }
  }

  return (
    <Sheet
      open={open}
      onClose={onClose}
      title={
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-[26px] font-bold tracking-tight">
            {plan ? 'Your ' : 'Plan a '}
            <span className="font-serif text-[30px] font-normal text-accent italic">day</span>
          </h2>
          {plan && (
            <button
              onClick={() => {
                tap()
                setPlan(null)
              }}
              className="flex items-center gap-1 text-[13px] font-bold text-accent-ink"
            >
              <ArrowLeft className="size-4" /> Change
            </button>
          )}
        </div>
      }
    >
      <AnimatePresence mode="wait" initial={false}>
        {plan ? (
          <motion.div key="plan" initial={{ opacity: 0, x: 20 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: 20 }} className="pt-2 pb-3">
            <PlanView plan={plan} byId={byId} onOpen={onOpen} fromYou={!!here} />
            <div className="mt-4 flex gap-2">
              <a
                href={routeUrl(plan)}
                target="_blank"
                rel="noreferrer"
                onClick={() => tap()}
                className="flex h-12 flex-1 items-center justify-center gap-2 rounded-2xl bg-ink text-[14px] font-bold text-paper"
              >
                <MapIcon className="size-4" /> Route in Maps
              </a>
              <button
                onClick={() => share(plan)}
                className="flex h-12 flex-1 items-center justify-center gap-2 rounded-2xl bg-accent/10 text-[14px] font-bold text-accent-ink"
              >
                <Share2 className="size-4" /> Share
              </button>
            </div>
            <button onClick={make} disabled={busy} className="mx-auto mt-3 flex items-center gap-1.5 text-[13px] font-semibold text-ink-3">
              {busy ? <Loader2 className="size-3.5 animate-spin" /> : <Sparkles className="size-3.5" />}
              Try another plan
            </button>
            {error && <p className="mt-2 text-center text-[12.5px] text-red-600">{error}</p>}
          </motion.div>
        ) : (
          <motion.div key="setup" initial={{ opacity: 0, x: -20 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: -20 }} className="flex flex-col gap-5 pt-2 pb-3">
            <div>
              <Label>
                Spots · {chosen.length}/{MAX}
              </Label>
              <div className="flex flex-col gap-1.5">
                <AnimatePresence initial={false}>
                  {chosen.map((i) => (
                    <motion.div
                      key={i.id}
                      layout
                      initial={{ opacity: 0, height: 0 }}
                      animate={{ opacity: 1, height: 'auto' }}
                      exit={{ opacity: 0, height: 0 }}
                      className="overflow-hidden"
                    >
                      <SpotRow item={i} here={here} weekday={day.date.getDay()}>
                        <button
                          onClick={() => {
                            tap()
                            setIds((xs) => xs.filter((x) => x !== i.id))
                          }}
                          aria-label={`Remove ${i.title}`}
                          className="grid size-8 place-items-center rounded-full bg-paper-2 text-ink-3"
                        >
                          <X className="size-4" />
                        </button>
                      </SpotRow>
                    </motion.div>
                  ))}
                </AnimatePresence>
              </div>
              {chosen.length < MAX && others.length > 0 && (
                <button
                  onClick={() => {
                    tap()
                    setPicking((p) => !p)
                  }}
                  className="mt-2 flex w-full items-center justify-center gap-1.5 rounded-2xl border-[1.5px] border-dashed border-line py-3 text-[13.5px] font-semibold text-ink-2"
                >
                  <Plus className="size-4" /> {picking ? 'Done adding' : chosen.length ? 'Add more spots' : 'Pick spots'}
                </button>
              )}
              <AnimatePresence initial={false}>
                {picking && (
                  <motion.div initial={{ opacity: 0, height: 0 }} animate={{ opacity: 1, height: 'auto' }} exit={{ opacity: 0, height: 0 }} className="overflow-hidden">
                    <div className="mt-2 flex max-h-72 flex-col gap-1.5 overflow-y-auto">
                      {others.map((i) => (
                        <button
                          key={i.id}
                          disabled={chosen.length >= MAX}
                          onClick={() => {
                            tap()
                            setIds((xs) => [...xs, i.id])
                          }}
                          className="text-left disabled:opacity-40"
                        >
                          <SpotRow item={i} here={here} weekday={day.date.getDay()}>
                            <span className="grid size-8 place-items-center rounded-full bg-accent/10 text-accent-ink">
                              <Plus className="size-4" />
                            </span>
                          </SpotRow>
                        </button>
                      ))}
                    </div>
                  </motion.div>
                )}
              </AnimatePresence>
            </div>

            <div>
              <Label>When</Label>
              <Segment options={days.map((d) => d.label)} value={dayIdx} onChange={setDayIdx} />
              <div className="mt-2">
                <Segment options={STARTS} value={STARTS.indexOf(start)} onChange={(i) => setStart(STARTS[i])} />
              </div>
            </div>

            <div>
              <Label>Getting around</Label>
              <div className="grid grid-cols-3 gap-2">
                {TRANSPORTS.map(({ id, label, Icon }) => {
                  const on = transport === id
                  return (
                    <button
                      key={id}
                      onClick={() => {
                        tap()
                        setTransport(id)
                      }}
                      className={`flex flex-col items-center gap-1 rounded-2xl border-[1.5px] py-3 text-[12.5px] font-semibold transition-colors ${on ? 'border-ink bg-ink text-paper' : 'border-line bg-surface text-ink-2'}`}
                    >
                      <Icon className="size-5" />
                      {label}
                    </button>
                  )
                })}
              </div>
            </div>

            {error && <p className="text-center text-[13px] text-red-600">{error}</p>}

            <motion.button
              whileTap={{ scale: 0.97 }}
              disabled={!chosen.length || busy}
              onClick={make}
              className="gel flex h-14 items-center justify-center gap-2 rounded-2xl text-[16px] font-bold text-white disabled:opacity-50"
            >
              {busy ? <Loader2 className="size-5 animate-spin" /> : <Sparkles className="size-5" />}
              {busy ? 'Planning your day…' : chosen.length === 1 ? 'Plan around this spot' : `Plan my day with ${chosen.length} spots`}
            </motion.button>
            <p className="-mt-3 text-center text-[11.5px] text-ink-3">
              AI plan from your spots’ details{here ? ' and where you are' : ''} · check timings before you go
            </p>
          </motion.div>
        )}
      </AnimatePresence>
    </Sheet>
  )
}

function PlanView({ plan, byId, onOpen, fromYou }: { plan: DayPlan; byId: Map<string, Item>; onOpen: (i: Item) => void; fromYou: boolean }) {
  return (
    <div>
      <div className="rounded-[24px] p-4 text-white" style={{ background: 'linear-gradient(135deg, #FF4F8B 0%, #FF8AB3 45%, #B794FF 100%)' }}>
        <div className="font-serif text-[26px] leading-tight">{plan.title}</div>
        {plan.summary && <p className="mt-1 text-[13.5px] opacity-90">{plan.summary}</p>}
      </div>

      <ol className="relative mt-4 flex flex-col">
        {plan.stops.map((s, n) => {
          const item = byId.get(s.id)
          if (!item) return null
          const c = catOf(item.category)
          return (
            <motion.li
              key={s.id}
              initial={{ opacity: 0, y: 10 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ delay: n * 0.06 }}
              className="relative flex gap-3 pb-4"
            >
              {n < plan.stops.length - 1 && <span className="absolute top-12 bottom-0 left-[23px] w-0.5 rounded-full bg-line" />}
              <div className="grid size-12 shrink-0 place-items-center rounded-2xl" style={{ background: c.tint }}>
                <CatArt name={item.category} size={28} />
              </div>
              <div className="min-w-0 flex-1">
                {s.travel && n > 0 && <div className="mb-1 text-[11.5px] font-semibold text-ink-3">↓ {s.travel}</div>}
                {s.travel && n === 0 && fromYou && <div className="mb-1 text-[11.5px] font-semibold text-ink-3">{s.travel} from you</div>}
                <div className="flex items-baseline gap-2">
                  <span className="text-[13px] font-extrabold text-accent-ink">{s.time}</span>
                  {s.stay && (
                    <span className="flex items-center gap-1 text-[11.5px] font-semibold text-ink-3">
                      <Clock className="size-3" /> {s.stay}
                    </span>
                  )}
                </div>
                <button onClick={() => onOpen(item)} className="block text-left text-[16px] leading-snug font-bold tracking-tight">
                  {item.title}
                </button>
                {s.note && <p className="mt-0.5 text-[13px] text-ink-2">{s.note}</p>}
              </div>
            </motion.li>
          )
        })}
      </ol>

      {plan.skipped.length > 0 && (
        <div className="rounded-2xl bg-paper-2 px-4 py-3">
          <div className="mb-1 text-[12px] font-bold tracking-[0.08em] text-ink-3 uppercase">Left out</div>
          {plan.skipped.map((s) => (
            <div key={s.id} className="text-[13px] text-ink-2">
              <span className="font-bold text-ink">{byId.get(s.id)?.title}</span> — {s.reason}
            </div>
          ))}
        </div>
      )}

      {plan.tips.length > 0 && (
        <ul className="mt-3 flex flex-col gap-1 px-1 text-[13px] text-ink-2">
          {plan.tips.map((t, i) => (
            <li key={i} className="flex gap-2">
              <Check className="mt-0.5 size-3.5 shrink-0 text-accent" strokeWidth={3} />
              <span>{t}</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

function SpotRow({ item, here, weekday, children }: { item: Item; here: LatLng | null; weekday: number; children: React.ReactNode }) {
  const c = catOf(item.category)
  const d = distanceTo(item, here)
  const closed = isClosedOn(item, weekday)
  return (
    <div className="flex items-center gap-3 rounded-2xl bg-surface p-2.5 card-shadow">
      <div className="grid size-10 shrink-0 place-items-center rounded-xl" style={{ background: c.tint }}>
        <CatArt name={item.category} size={24} />
      </div>
      <div className="min-w-0 flex-1">
        <div className="truncate text-[14.5px] font-bold">{item.title}</div>
        <div className="truncate text-[12px] text-ink-3">
          {[d != null && formatKm(d), item.location].filter(Boolean).join(' · ') || c.label}
          {closed && <span className="font-semibold text-amber-700 dark:text-amber-300"> · Closed that day</span>}
        </div>
      </div>
      {children}
    </div>
  )
}

function Segment({ options, value, onChange }: { options: string[]; value: number; onChange: (i: number) => void }) {
  return (
    <div className="flex rounded-2xl bg-paper-2 p-1">
      {options.map((o, i) => (
        <button
          key={o}
          onClick={() => {
            tap()
            onChange(i)
          }}
          className={`flex-1 rounded-xl py-2 text-[13px] font-bold transition-colors ${value === i ? 'bg-surface text-ink card-shadow' : 'text-ink-3'}`}
        >
          {o}
        </button>
      ))}
    </div>
  )
}

function Label({ children }: { children: React.ReactNode }) {
  return <div className="mb-2 px-1 text-[12px] font-bold tracking-[0.08em] text-ink-3 uppercase">{children}</div>
}
