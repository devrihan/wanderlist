import { useCallback, useMemo, useState } from 'react'
import { DEFAULT_SETTINGS, type Geo, type Item, type Settings, type SpotInfo } from './types'
import { cycleAnchor, dateKey, pickItems, picksFor, type Overrides } from './weekend'

const uid = () => Math.random().toString(36).slice(2, 10) + Date.now().toString(36)

/**
 * A throwaway, in-memory stand-in for the real store, used while private mode is on.
 * Same shape as the bits of `useStore` the screens use. Nothing is saved or synced;
 * `reset()` wipes it when private mode is turned off.
 */
export function useDecoy(me: string, now: Date) {
  const [items, setItems] = useState<Item[]>([])
  const [settings, setSettings] = useState<Settings>(DEFAULT_SETTINGS)
  const [overrides, setOverrides] = useState<Overrides>({})

  const pool = items
  const anchorKey = dateKey(cycleAnchor(settings.weekday, now))
  const picks = useMemo(() => picksFor(pool, settings, anchorKey, overrides), [pool, settings, anchorKey, overrides])

  const add = useCallback(
    (data: Omit<Item, 'id' | 'done' | 'createdAt'>) =>
      setItems((xs) => [{ ...data, id: uid(), done: false, createdAt: Date.now(), owner: me }, ...xs]),
    [me],
  )

  const update = useCallback((id: string, patch: Partial<Item>) => {
    setItems((xs) => xs.map((x) => (x.id === id ? { ...x, note: undefined, location: undefined, ...patch } : x)))
  }, [])

  const setInfo = useCallback((id: string, info: SpotInfo | undefined) => {
    setItems((xs) => xs.map((x) => (x.id === id ? { ...x, info } : x)))
  }, [])

  const setGeo = useCallback((id: string, geo: Geo) => {
    setItems((xs) => xs.map((x) => (x.id === id ? { ...x, geo } : x)))
  }, [])

  const editList = useCallback((name: string, to: string | null) => {
    setItems((xs) =>
      xs.map((x) => {
        if (!x.lists?.includes(name)) return x
        const next = x.lists.filter((l) => l !== name)
        if (to && !next.includes(to)) next.push(to)
        return { ...x, lists: next.length ? next : undefined }
      }),
    )
  }, [])

  const toggleDone = useCallback(
    (id: string) =>
      setItems((xs) =>
        xs.map((x) =>
          x.id !== id ? x : x.done ? { ...x, done: false, doneBy: undefined, doneAt: undefined } : { ...x, done: true, doneBy: me, doneAt: Date.now() },
        ),
      ),
    [me],
  )

  const remove = useCallback(
    (id: string) => {
      const index = items.findIndex((x) => x.id === id)
      const item = items[index]
      if (!item) return () => {}
      setItems((xs) => xs.filter((x) => x.id !== id))
      return () =>
        setItems((xs) => {
          const next = [...xs]
          next.splice(Math.min(index, next.length), 0, item)
          return next
        })
    },
    [items],
  )

  const shuffle = useCallback(() => {
    const pending = pool.filter((i) => !i.done)
    const current = new Set(picks.map((p) => p.id))
    const fresh = pending.filter((p) => !current.has(p.id))
    const next = pickItems(fresh.length >= settings.picks ? fresh : pending, settings.picks, uid())
    setOverrides({ [anchorKey]: next.map((n) => n.id) })
  }, [pool, picks, settings.picks, anchorKey])

  const swapOne = useCallback(
    (id: string) => {
      const shown = new Set(picks.map((p) => p.id))
      const candidates = pool.filter((p) => !p.done && !shown.has(p.id))
      if (!candidates.length) return false
      const replacement = candidates[Math.floor(Math.random() * candidates.length)]
      setOverrides({ [anchorKey]: picks.map((p) => (p.id === id ? replacement.id : p.id)) })
      return true
    },
    [pool, picks, anchorKey],
  )

  const reset = useCallback(() => {
    setItems([])
    setSettings(DEFAULT_SETTINGS)
    setOverrides({})
  }, [])

  return { items, settings, setSettings, picks, pool, add, update, setInfo, setGeo, editList, toggleDone, remove, shuffle, swapOne, reset }
}
