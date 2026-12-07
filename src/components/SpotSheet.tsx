import { AnimatePresence, motion } from 'framer-motion'
import { CatArt } from './CatArt'
import {
  ArrowUp,
  AlertTriangle,
  CalendarCheck,
  Check,
  Folder,
  Navigation2,
  Clock,
  ExternalLink,
  MapPin,
  Navigation,
  Pencil,
  RefreshCw,
  RotateCcw,
  Sparkles,
  Star,
  Sun,
  Ticket,
  Wallet,
} from 'lucide-react'
import { Fragment, useEffect, useRef, useState, type ReactNode } from 'react'
import { askSpot, bookingFor, bookingUrl, copyFor, fetchInfo, infoInflight as inflight, mapsUrl, PLATFORMS, type ChatMsg } from '../lib/ai'
import { formatKm } from '../lib/geo'
import { closedLabel } from '../lib/hours'
import { success, tap } from '../lib/haptics'
import { catOf, type Item, type Profile, type SpotInfo } from '../lib/types'
import { Avatar } from './Avatar'
import { Sheet } from './Sheet'

interface Props {
  item: Item | null
  onClose: () => void
  onEdit: (item: Item) => void
  onToggleDone: (id: string) => void
  onInfo: (id: string, info: SpotInfo) => void
  owner?: Profile
  /** km from the user, when known */
  distance?: number | null
}

// Survive closing/reopening the sheet during a session.
const chats = new Map<string, ChatMsg[]>()

export function SpotSheet({ item, onClose, onEdit, onToggleDone, onInfo, owner, distance }: Props) {
  // Keep showing the last item while the sheet animates out.
  const [last, setLast] = useState(item)
  if (item && item !== last) setLast(item)
  const shown = item ?? last
  return (
    <Sheet open={!!item} onClose={onClose} title={shown && <Header item={shown} owner={owner} distance={distance} onEdit={() => onEdit(shown)} />}>
      {shown && <Body key={shown.id} item={shown} onToggleDone={onToggleDone} onInfo={onInfo} />}
    </Sheet>
  )
}

function Header({ item, owner, distance, onEdit }: { item: Item; owner?: Profile; distance?: number | null; onEdit: () => void }) {
  const c = catOf(item.category)
  return (
    <div className="flex items-start gap-3.5">
      <div className="grid size-14 shrink-0 place-items-center rounded-[18px] text-[26px]" style={{ background: c.tint }}>
        <CatArt name={item.category} size={36} />
      </div>
      <div className="min-w-0 flex-1 pt-0.5">
        <div className="text-[11px] font-bold tracking-[0.08em] uppercase" style={{ color: c.ink }}>
          {c.label}
          {item.done && <span className="ml-2 text-emerald-600">· Been there</span>}
        </div>
        <h2 className="mt-0.5 text-[22px] leading-tight font-bold tracking-tight">{item.title}</h2>
        {(item.location || item.info?.address) && (
          <div className="mt-1 flex items-center gap-1 text-[13px] text-ink-2">
            <MapPin className="size-3.5 shrink-0 text-ink-3" />
            <span className="truncate">{item.location || item.info?.address}</span>
          </div>
        )}
        {owner && (
          <div className="mt-1.5 flex items-center gap-1.5 text-[12px] font-semibold text-ink-2">
            <Avatar profile={owner} size={18} />
            Added by @{owner.username}
          </div>
        )}
        {(distance != null || item.lists?.length) && (
          <div className="mt-2 flex flex-wrap gap-1.5">
            {distance != null && (
              <span className="flex items-center gap-1 rounded-full bg-paper-2 px-2.5 py-1 text-[11.5px] font-semibold text-ink-2">
                <Navigation2 className="size-3 rotate-45 text-accent" strokeWidth={2.6} />
                {formatKm(distance)} away
              </span>
            )}
            {item.lists?.map((l) => (
              <span key={l} className="flex items-center gap-1 rounded-full bg-paper-2 px-2.5 py-1 text-[11.5px] font-semibold text-ink-2">
                <Folder className="size-3" /> {l}
              </span>
            ))}
          </div>
        )}
      </div>
      <motion.button
        whileTap={{ scale: 0.9 }}
        onClick={() => {
          tap()
          onEdit()
        }}
        aria-label="Edit spot"
        className="grid size-10 shrink-0 place-items-center rounded-full bg-surface text-ink-2 card-shadow"
      >
        <Pencil className="size-4" />
      </motion.button>
    </div>
  )
}

function Body({ item, onToggleDone, onInfo }: { item: Item; onToggleDone: (id: string) => void; onInfo: Props['onInfo'] }) {
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [bookOpen, setBookOpen] = useState(false)
  const booking = bookingFor(item.category)
  const info = item.info

  const load = (force = false) => {
    if (!force && (item.info || inflight.has(item.id))) {
      const p = inflight.get(item.id)
      if (p) {
        setLoading(true)
        p.finally(() => setLoading(false)).catch(() => {})
      }
      return
    }
    setLoading(true)
    setError(null)
    const p = fetchInfo(item)
    inflight.set(item.id, p)
    p.then((i) => onInfo(item.id, i))
      .catch((e: Error) => setError(e.message))
      .finally(() => {
        inflight.delete(item.id)
        setLoading(false)
      })
  }

  useEffect(() => {
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  // Hide the ticket button when the assistant knows entry is free and there's no booking page.
  const showBooking =
    booking && !(info?.free && (item.category === 'place' || item.category === 'nature') && !Object.keys(info.links ?? {}).length)

  return (
    <div className="flex flex-col gap-4 pt-3 pb-3">
      {item.note && <p className="rounded-2xl bg-paper-2 px-4 py-3 text-[14px] text-ink-2 italic">“{item.note}”</p>}

      {/* actions */}
      <div className="flex gap-2">
        <motion.a
          whileTap={{ scale: 0.96 }}
          href={mapsUrl(item)}
          target="_blank"
          rel="noreferrer"
          onClick={() => tap()}
          className="flex h-12 flex-1 items-center justify-center gap-2 rounded-2xl bg-ink text-[14px] font-bold text-paper"
        >
          <Navigation className="size-4" strokeWidth={2.6} />
          Navigate
        </motion.a>
        {showBooking && (
          <motion.button
            whileTap={{ scale: 0.96 }}
            onClick={() => {
              tap()
              setBookOpen((o) => !o)
            }}
            className={`flex h-12 flex-1 items-center justify-center gap-2 rounded-2xl text-[14px] font-bold transition-colors ${bookOpen ? 'bg-accent text-white' : 'bg-accent/10 text-accent-ink'}`}
          >
            {item.category === 'cafe' || item.category === 'food' ? (
              <CalendarCheck className="size-4" strokeWidth={2.6} />
            ) : (
              <Ticket className="size-4" strokeWidth={2.6} />
            )}
            {booking.label}
          </motion.button>
        )}
        <motion.button
          whileTap={{ scale: 0.92 }}
          onClick={() => {
            if (!item.done) success()
            onToggleDone(item.id)
          }}
          aria-label={item.done ? 'Back to list' : 'Mark as visited'}
          className={`grid size-12 shrink-0 place-items-center rounded-2xl ${item.done ? 'bg-paper-2 text-ink-2' : 'bg-emerald-50 text-emerald-700'}`}
        >
          {item.done ? <RotateCcw className="size-[18px]" /> : <Check className="size-5" strokeWidth={2.8} />}
        </motion.button>
      </div>

      <AnimatePresence initial={false}>
        {showBooking && bookOpen && (
          <motion.div
            initial={{ height: 0, opacity: 0 }}
            animate={{ height: 'auto', opacity: 1 }}
            exit={{ height: 0, opacity: 0 }}
            transition={{ duration: 0.2 }}
            className="-mt-2 overflow-hidden"
          >
            <div className="grid gap-2 pt-2">
              {booking.platforms.map((p) => {
                const meta = PLATFORMS[p]
                const direct = !!info?.links?.[p]
                return (
                  <a
                    key={p}
                    href={bookingUrl(item, p)}
                    target="_blank"
                    rel="noreferrer"
                    onClick={() => tap()}
                    className="flex items-center gap-3 rounded-2xl bg-surface px-4 py-3 card-shadow active:scale-[0.98]"
                  >
                    <span className="size-2.5 rounded-full" style={{ background: meta.color }} />
                    <span className="flex-1">
                      <span className="block text-[14.5px] font-bold">{meta.label}</span>
                      <span className="block text-[12px] text-ink-3">{direct ? 'Open this spot’s page' : `Search on ${meta.label}`}</span>
                    </span>
                    <ExternalLink className="size-4 text-ink-3" />
                  </a>
                )
              })}
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      {/* AI details */}
      <section className="rounded-[24px] bg-surface p-4 card-shadow">
        <div className="mb-3 flex items-center justify-between">
          <div className="flex items-center gap-1.5 text-[12px] font-bold tracking-[0.08em] text-accent-ink uppercase">
            <Sparkles className="size-3.5" /> Quick guide
          </div>
          {info && !loading && (
            <button onClick={() => load(true)} className="flex items-center gap-1 text-[12px] font-semibold text-ink-3">
              <RefreshCw className="size-3" /> Refresh
            </button>
          )}
        </div>
        {loading && !info ? (
          <Skeleton />
        ) : error && !info ? (
          <div className="py-3 text-center">
            <p className="text-[14px] text-ink-2">{error}</p>
            <button onClick={() => load(true)} className="mt-2 rounded-full bg-ink px-4 py-2 text-[13px] font-bold text-paper">
              Try again
            </button>
          </div>
        ) : info ? (
          <InfoView item={item} info={info} refreshing={loading} />
        ) : null}
      </section>

      <Chat item={item} />
    </div>
  )
}

function Skeleton() {
  return (
    <div className="animate-pulse space-y-2.5" aria-label="Looking it up">
      <div className="h-3.5 w-11/12 rounded-full bg-paper-2" />
      <div className="h-3.5 w-8/12 rounded-full bg-paper-2" />
      <div className="flex gap-2 pt-1">
        <div className="h-7 w-24 rounded-full bg-paper-2" />
        <div className="h-7 w-20 rounded-full bg-paper-2" />
      </div>
      <div className="h-12 rounded-2xl bg-paper-2" />
      <div className="h-12 rounded-2xl bg-paper-2" />
      <p className="pt-1 text-center text-[12px] text-ink-3">Looking it up on the web…</p>
    </div>
  )
}

function InfoView({ item, info, refreshing }: { item: Item; info: SpotInfo; refreshing: boolean }) {
  const copy = copyFor(item.category)
  const stats: { icon: ReactNode; text: string; tone?: string }[] = []
  if (info.price) stats.push({ icon: info.free ? <Ticket className="size-3.5" /> : <Wallet className="size-3.5" />, text: info.price, tone: info.free ? 'bg-emerald-50 text-emerald-700' : undefined })
  if (info.rating) stats.push({ icon: <Star className="size-3.5" />, text: info.rating })
  if (info.hours) stats.push({ icon: <Clock className="size-3.5" />, text: info.hours })
  const closed = closedLabel(item)
  if (closed) stats.unshift({ icon: <AlertTriangle className="size-3.5" />, text: closed, tone: 'bg-amber-500/15 text-amber-700 dark:text-amber-300' })
  if (info.bestTime) stats.push({ icon: <Sun className="size-3.5" />, text: info.bestTime })

  return (
    <div className={`transition-opacity ${refreshing ? 'opacity-50' : ''}`}>
      <p className="text-[14.5px] leading-relaxed text-ink">{info.summary}</p>
      {stats.length > 0 && (
        <div className="mt-3 flex flex-wrap gap-1.5">
          {stats.map((s, i) => (
            <span key={i} className={`flex items-center gap-1.5 rounded-full px-3 py-1.5 text-[12.5px] font-semibold ${s.tone ?? 'bg-paper-2 text-ink-2'}`}>
              {s.icon}
              {s.text}
            </span>
          ))}
        </div>
      )}
      {info.highlights.length > 0 && (
        <>
          <div className="mt-4 mb-2 text-[12px] font-bold tracking-[0.08em] text-ink-3 uppercase">{copy.highlights}</div>
          <ul className="flex flex-col gap-1.5">
            {info.highlights.map((h, i) => (
              <li key={i} className="flex items-start gap-3 rounded-2xl bg-paper/70 px-3.5 py-2.5">
                <span className="font-serif text-[16px] leading-6 text-accent italic">{i + 1}</span>
                <span className="min-w-0 flex-1">
                  <span className="block text-[14.5px] font-bold">{h.name}</span>
                  {h.note && <span className="block text-[12.5px] text-ink-2">{h.note}</span>}
                </span>
                {h.price && <span className="shrink-0 pt-0.5 text-[12.5px] font-bold text-ink-2">{h.price}</span>}
              </li>
            ))}
          </ul>
        </>
      )}
      {info.tips.length > 0 && (
        <>
          <div className="mt-4 mb-1.5 text-[12px] font-bold tracking-[0.08em] text-ink-3 uppercase">Tips</div>
          <ul className="flex flex-col gap-1 text-[13.5px] text-ink-2">
            {info.tips.map((t, i) => (
              <li key={i} className="flex gap-2">
                <span className="text-accent">•</span>
                <span>{t}</span>
              </li>
            ))}
          </ul>
        </>
      )}
      <p className="mt-4 text-[11px] text-ink-3">
        AI summary from the web · may be out of date · {new Date(info.updatedAt).toLocaleDateString(undefined, { day: 'numeric', month: 'short' })}
      </p>
    </div>
  )
}

// ── chat ────────────────────────────────────────────────────────────────────

function Chat({ item }: { item: Item }) {
  const [msgs, setMsgs] = useState<ChatMsg[]>(() => chats.get(item.id) ?? [])
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const endRef = useRef<HTMLDivElement>(null)
  const suggestions = copyFor(item.category).suggestions

  useEffect(() => {
    chats.set(item.id, msgs)
  }, [item.id, msgs])

  const send = async (content: string) => {
    const q = content.trim()
    if (!q || busy) return
    tap()
    const next: ChatMsg[] = [...msgs, { role: 'user', content: q }]
    setMsgs(next)
    setText('')
    setBusy(true)
    setError(null)
    requestAnimationFrame(() => endRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' }))
    try {
      const reply = await askSpot(item, next)
      setMsgs((m) => [...m, { role: 'assistant', content: reply }])
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(false)
      requestAnimationFrame(() => endRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' }))
    }
  }

  return (
    <section className="rounded-[24px] bg-surface p-4 card-shadow">
      <div className="mb-3 flex items-center justify-between">
        <div className="flex items-center gap-1.5 text-[12px] font-bold tracking-[0.08em] text-accent-ink uppercase">
          <Sparkles className="size-3.5" /> Ask anything
        </div>
        {msgs.length > 0 && (
          <button onClick={() => setMsgs([])} className="text-[12px] font-semibold text-ink-3">
            Clear
          </button>
        )}
      </div>

      {msgs.length > 0 && (
        <div className="mb-3 flex flex-col gap-2">
          {msgs.map((m, i) => (
            <motion.div
              key={i}
              initial={{ opacity: 0, y: 6 }}
              animate={{ opacity: 1, y: 0 }}
              className={`max-w-[88%] rounded-[18px] px-3.5 py-2.5 text-[14px] leading-relaxed select-text ${m.role === 'user' ? 'self-end rounded-br-md bg-ink text-paper' : 'self-start rounded-bl-md bg-paper-2 text-ink'}`}
            >
              {m.role === 'assistant' ? <Rich text={m.content} /> : m.content}
            </motion.div>
          ))}
          {busy && (
            <div className="flex gap-1 self-start rounded-[18px] rounded-bl-md bg-paper-2 px-4 py-3.5">
              {[0, 1, 2].map((i) => (
                <motion.span
                  key={i}
                  className="size-1.5 rounded-full bg-ink-3"
                  animate={{ opacity: [0.3, 1, 0.3] }}
                  transition={{ duration: 1, repeat: Infinity, delay: i * 0.15 }}
                />
              ))}
            </div>
          )}
          {error && <p className="text-[12.5px] text-red-600">{error}</p>}
          <div ref={endRef} />
        </div>
      )}

      <div className="no-scrollbar -mx-4 mb-3 flex gap-2 overflow-x-auto px-4">
        {suggestions.map((s) => (
          <button
            key={s}
            disabled={busy}
            onClick={() => send(s)}
            className="shrink-0 rounded-full border-[1.5px] border-line bg-paper/60 px-3.5 py-2 text-[12.5px] font-semibold whitespace-nowrap text-ink-2 active:scale-95 disabled:opacity-50"
          >
            {s}
          </button>
        ))}
      </div>

      <form
        onSubmit={(e) => {
          e.preventDefault()
          send(text)
        }}
        className="relative"
      >
        <input
          value={text}
          onChange={(e) => setText(e.target.value)}
          placeholder={`Ask about ${item.title}…`}
          enterKeyHint="send"
          maxLength={300}
          className="field h-12 py-0 pr-12"
        />
        <button
          type="submit"
          disabled={!text.trim() || busy}
          aria-label="Send"
          className="absolute top-1/2 right-1.5 grid size-9 -translate-y-1/2 place-items-center rounded-xl bg-accent text-white transition-opacity disabled:opacity-30"
        >
          <ArrowUp className="size-[18px]" strokeWidth={2.6} />
        </button>
      </form>
    </section>
  )
}

/** Tiny formatter: **bold** and "- " bullet lines. */
function Rich({ text }: { text: string }) {
  const bold = (s: string) =>
    s.split(/(\*\*[^*]+\*\*)/g).map((part, i) =>
      part.startsWith('**') && part.endsWith('**') ? <strong key={i}>{part.slice(2, -2)}</strong> : <Fragment key={i}>{part}</Fragment>,
    )
  const lines = text.split('\n').filter((l, i, a) => l.trim() || (i > 0 && a[i - 1].trim()))
  return (
    <>
      {lines.map((l, i) => {
        const m = l.match(/^\s*(?:[-*•]|\d+[.)])\s+(.*)/)
        if (m)
          return (
            <div key={i} className="flex gap-1.5 pl-0.5">
              <span className="text-accent">•</span>
              <span>{bold(m[1])}</span>
            </div>
          )
        return l.trim() ? <p key={i}>{bold(l)}</p> : <div key={i} className="h-1.5" />
      })}
    </>
  )
}
