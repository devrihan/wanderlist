import { motion } from 'framer-motion'
import { CatArt } from './CatArt'
import { Check, FolderPlus, Link2, Loader2, MapPin, Plus, RotateCcw, StickyNote, Trash2, X } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { hasLink, spotFromLink } from '../lib/ai'
import { success, tap } from '../lib/haptics'
import { CATEGORIES, type CategoryId, type Item } from '../lib/types'
import { Sheet } from './Sheet'

interface Props {
  open: boolean
  editing: Item | null
  onClose: () => void
  onSave: (data: { title: string; category: CategoryId; note?: string; location?: string; lists?: string[] }) => void
  onDelete: (id: string) => void
  onToggleDone: (id: string) => void
  /** Text shared from another app; `key` changes for each new share. */
  shared?: { text: string; key: number } | null
  /** Collections already in use, to pick from. */
  allLists: string[]
  /** New spots start in this collection (the one being viewed). */
  defaultList?: string | null
}

type LinkState = { status: 'idle' } | { status: 'loading' } | { status: 'done' } | { status: 'error'; message: string }

export function ItemSheet({ open, editing, onClose, onSave, onDelete, onToggleDone, shared, allLists, defaultList }: Props) {
  const [title, setTitle] = useState('')
  const [category, setCategory] = useState<CategoryId>('place')
  const [location, setLocation] = useState('')
  const [note, setNote] = useState('')
  const [lists, setLists] = useState<string[]>([])
  const [shake, setShake] = useState(0)
  const [link, setLink] = useState('')
  const [linkState, setLinkState] = useState<LinkState>({ status: 'idle' })
  const titleRef = useRef<HTMLInputElement>(null)
  const req = useRef(0)

  // Reads the link with the assistant and fills in the form; the user still checks and saves.
  const importLink = (text: string) => {
    const id = ++req.current
    setLinkState({ status: 'loading' })
    spotFromLink(text)
      .then((spot) => {
        if (id !== req.current) return
        setTitle(spot.title)
        setCategory(spot.category)
        setLocation(spot.location)
        setNote(spot.note)
        setLinkState({ status: 'done' })
        success()
      })
      .catch((e: Error) => {
        if (id === req.current) setLinkState({ status: 'error', message: e.message })
      })
  }

  const sharedKey = shared?.key
  useEffect(() => {
    if (!open) return
    req.current++
    setTitle(editing?.title ?? '')
    setCategory(editing?.category ?? 'place')
    setLocation(editing?.location ?? '')
    setNote(editing?.note ?? '')
    setLists(editing ? (editing.lists ?? []) : defaultList ? [defaultList] : [])
    setLinkState({ status: 'idle' })
    setLink('')
    if (editing) return
    if (shared?.text) {
      setLink(shared.text)
      importLink(shared.text)
      return
    }
    const t = setTimeout(() => titleRef.current?.focus(), 380)
    return () => clearTimeout(t)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, editing, sharedKey])

  const onLinkInput = (value: string) => {
    setLink(value)
    if (hasLink(value) && !hasLink(link)) importLink(value)
    if (!value) {
      req.current++
      setLinkState({ status: 'idle' })
    }
  }
  const busy = linkState.status === 'loading'

  const submit = (e?: React.FormEvent) => {
    e?.preventDefault()
    if (!title.trim()) {
      setShake((s) => s + 1)
      titleRef.current?.focus()
      return
    }
    onSave({
      title: title.trim(),
      category,
      location: location.trim() || undefined,
      note: note.trim() || undefined,
      lists: lists.length ? lists : undefined,
    })
  }

  return (
    <Sheet
      open={open}
      onClose={onClose}
      title={
        <div className="flex items-baseline justify-between">
          <h2 className="text-[26px] font-bold tracking-tight">
            {editing ? 'Edit ' : 'New '}
            <span className="font-serif text-[30px] font-normal italic text-accent">spot</span>
          </h2>
          {editing && (
            <span className="text-xs font-medium text-ink-3">
              Added {new Date(editing.createdAt).toLocaleDateString(undefined, { day: 'numeric', month: 'short' })}
            </span>
          )}
        </div>
      }
    >
      <form onSubmit={submit} className="flex flex-col gap-5 pt-2 pb-2">
        {!editing && (
          <div>
            <div className="glass relative flex items-center rounded-2xl">
              {busy ? (
                <Loader2 className="pointer-events-none absolute left-4 size-[18px] animate-spin text-accent" />
              ) : (
                <Link2 className="pointer-events-none absolute left-4 size-[18px] text-accent" />
              )}
              <input
                value={link}
                onChange={(e) => onLinkInput(e.target.value)}
                placeholder="Paste a reel, Maps or Zomato link"
                inputMode="url"
                className="h-[52px] w-full bg-transparent pr-11 pl-11 text-[14.5px] font-medium outline-none placeholder:text-ink-3"
              />
              {link && (
                <button
                  type="button"
                  aria-label="Clear link"
                  onClick={() => onLinkInput('')}
                  className="absolute right-1.5 grid size-10 place-items-center text-ink-3"
                >
                  <X className="size-4" />
                </button>
              )}
            </div>
            <p
              className={`mt-1.5 px-1 text-[12.5px] ${linkState.status === 'error' ? 'text-red-600' : 'text-ink-3'}`}
              aria-live="polite"
            >
              {linkState.status === 'loading'
                ? 'Reading the link…'
                : linkState.status === 'done'
                  ? 'Filled in from the link — check it and add.'
                  : linkState.status === 'error'
                    ? linkState.message
                    : 'Or share a link to Wanderlist from any app.'}
            </p>
          </div>
        )}

        <motion.div
          className={busy ? 'animate-pulse' : ''}
          key={shake}
          animate={shake ? { x: [0, -10, 10, -6, 6, 0] } : {}}
          transition={{ duration: 0.4 }}
        >
          <input
            ref={titleRef}
            disabled={busy}
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            placeholder="Where do you want to go?"
            className="field text-[17px] font-semibold"
            enterKeyHint="next"
            maxLength={80}
          />
        </motion.div>

        <div>
          <Label>Category</Label>
          <div className="grid grid-cols-3 gap-2">
            {CATEGORIES.map((c) => {
              const active = c.id === category
              return (
                <motion.button
                  type="button"
                  key={c.id}
                  whileTap={{ scale: 0.94 }}
                  onClick={() => {
                    tap()
                    setCategory(c.id)
                  }}
                  className="relative flex flex-col items-center gap-1 rounded-2xl border-[1.5px] px-2 py-3 text-[13px] font-semibold transition-colors"
                  style={{
                    background: active ? c.tint : 'var(--color-surface)',
                    borderColor: active ? c.ink : 'var(--color-line)',
                    color: active ? c.ink : 'var(--color-ink-2)',
                  }}
                >
                  <motion.span
                    className="text-2xl leading-none"
                    animate={{ scale: active ? 1.15 : 1, rotate: active ? [0, -12, 8, 0] : 0 }}
                    transition={{ type: 'spring', stiffness: 500, damping: 18 }}
                  >
                    <CatArt name={c.id} size={30} />
                  </motion.span>
                  {c.label}
                </motion.button>
              )
            })}
          </div>
        </div>

        <div>
          <Label>Location</Label>
          <div className="relative">
            <MapPin className="pointer-events-none absolute top-1/2 left-4 size-[18px] -translate-y-1/2 text-ink-3" />
            <input
              value={location}
              onChange={(e) => setLocation(e.target.value)}
              placeholder="Area, address or city (optional)"
              className="field pl-11"
              maxLength={120}
            />
          </div>
        </div>

        <div>
          <Label>Notes</Label>
          <div className="relative">
            <StickyNote className="pointer-events-none absolute top-4 left-4 size-[18px] text-ink-3" />
            <textarea
              value={note}
              onChange={(e) => setNote(e.target.value)}
              placeholder="Try the cold brew, go at sunset…"
              rows={2}
              className="field resize-none pl-11"
              maxLength={240}
            />
          </div>
        </div>

        <div>
          <Label>Lists</Label>
          <ListPicker all={allLists} value={lists} onChange={setLists} />
        </div>

        <motion.button
          type="submit"
          disabled={busy}
          whileTap={{ scale: 0.97 }}
          className="mt-1 flex h-14 items-center justify-center gap-2 rounded-2xl bg-ink text-[16px] font-bold text-paper shadow-lg shadow-ink/20 disabled:opacity-50"
        >
          <Check className="size-5" strokeWidth={2.6} />
          {editing ? 'Save changes' : 'Add to list'}
        </motion.button>

        {editing && (
          <div className="grid grid-cols-2 gap-2">
            <motion.button
              type="button"
              whileTap={{ scale: 0.97 }}
              onClick={() => onToggleDone(editing.id)}
              className="flex h-12 items-center justify-center gap-2 rounded-2xl bg-surface text-sm font-semibold text-ink-2 card-shadow"
            >
              {editing.done ? <RotateCcw className="size-4" /> : <Check className="size-4" />}
              {editing.done ? 'Back to list' : 'Been there'}
            </motion.button>
            <motion.button
              type="button"
              whileTap={{ scale: 0.97 }}
              onClick={() => onDelete(editing.id)}
              className="flex h-12 items-center justify-center gap-2 rounded-2xl bg-red-50 text-sm font-semibold text-red-600"
            >
              <Trash2 className="size-4" />
              Delete
            </motion.button>
          </div>
        )}
      </form>
    </Sheet>
  )
}

function Label({ children }: { children: React.ReactNode }) {
  return <div className="mb-2 px-1 text-[12px] font-bold tracking-[0.08em] text-ink-3 uppercase">{children}</div>
}

function ListPicker({ all, value, onChange }: { all: string[]; value: string[]; onChange: (v: string[]) => void }) {
  const [adding, setAdding] = useState(false)
  const [name, setName] = useState('')
  const options = [...new Set([...all, ...value])]
  const add = () => {
    const n = name.trim().replace(/\s+/g, ' ').slice(0, 32)
    if (n) {
      const existing = options.find((o) => o.toLowerCase() === n.toLowerCase()) ?? n
      if (!value.includes(existing)) onChange([...value, existing])
    }
    setName('')
    setAdding(false)
  }
  return (
    <div className="flex flex-wrap gap-2">
      {options.map((l) => {
        const on = value.includes(l)
        return (
          <motion.button
            key={l}
            type="button"
            whileTap={{ scale: 0.94 }}
            onClick={() => {
              tap()
              onChange(on ? value.filter((x) => x !== l) : [...value, l])
            }}
            className={`flex items-center gap-1.5 rounded-full border-[1.5px] px-3.5 py-2 text-[13.5px] font-semibold transition-colors ${on ? 'border-ink bg-ink text-paper' : 'border-line bg-surface text-ink-2'}`}
          >
            {on && <Check className="size-3.5" strokeWidth={3} />}
            {l}
          </motion.button>
        )
      })}
      {adding ? (
        <div className="flex items-center gap-1 rounded-full border-[1.5px] border-accent bg-surface py-1 pr-1 pl-3.5">
          <input
            autoFocus
            value={name}
            onChange={(e) => setName(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault()
                add()
              } else if (e.key === 'Escape') setAdding(false)
            }}
            onBlur={add}
            placeholder="Goa trip, Date ideas…"
            maxLength={32}
            enterKeyHint="done"
            className="w-36 bg-transparent text-[13.5px] font-semibold outline-none placeholder:text-ink-3"
          />
          <button type="button" onMouseDown={(e) => e.preventDefault()} onClick={add} aria-label="Add list" className="grid size-7 place-items-center rounded-full bg-accent text-white">
            <Plus className="size-4" strokeWidth={2.8} />
          </button>
        </div>
      ) : (
        <motion.button
          type="button"
          whileTap={{ scale: 0.94 }}
          onClick={() => {
            tap()
            setAdding(true)
          }}
          className="flex items-center gap-1.5 rounded-full border-[1.5px] border-dashed border-line px-3.5 py-2 text-[13.5px] font-semibold text-ink-3"
        >
          <FolderPlus className="size-4" />
          {options.length ? 'New list' : 'Add to a list'}
        </motion.button>
      )}
    </div>
  )
}
