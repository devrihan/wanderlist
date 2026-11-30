import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { loadArray, loadObject, save } from './storage'
import { reschedule } from './notify'
import { DEFAULT_SETTINGS, type Item, type Settings } from './types'
import { cycleAnchor, dateKey, pickItems, picksFor, type Overrides } from './weekend'

const uid = () => Math.random().toString(36).slice(2, 10) + Date.now().toString(36)

export function useStore() {
  const [ready, setReady] = useState(false)
  const [items, setItems] = useState<Item[]>([])
  const [settings, setSettings] = useState<Settings>(DEFAULT_SETTINGS)
  const [overrides, setOverrides] = useState<Overrides>({})
  const [now, setNow] = useState(() => new Date())

  useEffect(() => {
    ;(async () => {
      const [i, s, o] = await Promise.all([
        loadArray<Item>('items'),
        loadObject<Settings>('settings', DEFAULT_SETTINGS),
        loadObject<Overrides>('overrides', {}),
      ])
      setItems(i)
      setSettings(s)
      setOverrides(o)
      setReady(true)
    })()
    const t = setInterval(() => setNow(new Date()), 60_000)
    return () => clearInterval(t)
  }, [])

  // Persist + reschedule (debounced) whenever data changes.
  const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)
  useEffect(() => {
    if (!ready) return
    save('items', items)
    save('settings', settings)
    save('overrides', overrides)
    clearTimeout(timer.current)
    timer.current = setTimeout(() => {
      reschedule(items, settings, overrides).catch(() => {})
    }, 600)
  }, [items, settings, overrides, ready])

  const anchor = useMemo(() => cycleAnchor(settings.weekday, now), [settings.weekday, now])
  const anchorKey = dateKey(anchor)
  const picks = useMemo(
    () => picksFor(items, settings, anchorKey, overrides),
    [items, settings, anchorKey, overrides],
  )

  const add = useCallback((data: Omit<Item, 'id' | 'done' | 'createdAt'>) => {
    setItems((xs) => [{ ...data, id: uid(), done: false, createdAt: Date.now() }, ...xs])
  }, [])

  const update = useCallback((id: string, patch: Partial<Item>) => {
    setItems((xs) => xs.map((x) => (x.id === id ? { ...x, ...patch } : x)))
  }, [])

  const toggleDone = useCallback((id: string) => {
    setItems((xs) =>
      xs.map((x) => (x.id === id ? { ...x, done: !x.done, doneAt: !x.done ? Date.now() : undefined } : x)),
    )
  }, [])

  const remove = useCallback((id: string) => {
    let removed: { item: Item; index: number } | undefined
    setItems((xs) => {
      const index = xs.findIndex((x) => x.id === id)
      if (index >= 0) removed = { item: xs[index], index }
      return xs.filter((x) => x.id !== id)
    })
    return () => {
      if (!removed) return
      const r = removed
      setItems((xs) => {
        const next = [...xs]
        next.splice(Math.min(r.index, next.length), 0, r.item)
        return next
      })
    }
  }, [])

  const setOverride = useCallback(
    (ids: string[]) => {
      setOverrides((o) => {
        // keep only recent cycles
        const cutoff = dateKey(new Date(Date.now() - 14 * 86_400_000))
        const kept = Object.fromEntries(Object.entries(o).filter(([k]) => k >= cutoff))
        return { ...kept, [anchorKey]: ids }
      })
    },
    [anchorKey],
  )

  const shuffle = useCallback(() => {
    const pending = items.filter((i) => !i.done)
    const current = new Set(picks.map((p) => p.id))
    // Prefer items not currently shown, when there are enough of them.
    const fresh = pending.filter((p) => !current.has(p.id))
    const pool = fresh.length >= settings.picks ? fresh : pending
    const next = pickItems(pool, settings.picks, uid())
    setOverride(next.map((n) => n.id))
  }, [items, picks, settings.picks, setOverride])

  const swapOne = useCallback(
    (id: string) => {
      const pending = items.filter((i) => !i.done)
      const shown = new Set(picks.map((p) => p.id))
      const candidates = pending.filter((p) => !shown.has(p.id))
      if (!candidates.length) return false
      const replacement = candidates[Math.floor(Math.random() * candidates.length)]
      setOverride(picks.map((p) => (p.id === id ? replacement.id : p.id)))
      return true
    },
    [items, picks, setOverride],
  )

  return {
    ready,
    items,
    settings,
    setSettings,
    now,
    anchor,
    picks,
    add,
    update,
    toggleDone,
    remove,
    shuffle,
    swapOne,
  }
}

export type Store = ReturnType<typeof useStore>
