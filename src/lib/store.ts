import { App as CapApp } from '@capacitor/app'
import { Capacitor } from '@capacitor/core'
import { Preferences } from '@capacitor/preferences'
import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { reschedule } from './notify'
import { loadArray, loadObject, save } from './storage'
import { supabase } from './supabase'
import { DEFAULT_SETTINGS, type BuddyRow, type CategoryId, type Geo, type Item, type Profile, type Settings, type SpotInfo } from './types'
import { cycleAnchor, dateKey, pickItems, picksFor, type Overrides } from './weekend'

const uid = () => Math.random().toString(36).slice(2, 10) + Date.now().toString(36)

interface ItemRow {
  id: string
  owner: string
  title: string
  category: string
  note: string | null
  location: string | null
  done: boolean
  done_by: string | null
  done_at: string | null
  created_at: string
  info?: SpotInfo | null
  geo?: Geo | null
  lists?: string[] | null
}

const fromRow = (r: ItemRow): Item => ({
  id: r.id,
  owner: r.owner,
  title: r.title,
  category: r.category as CategoryId,
  note: r.note ?? undefined,
  location: r.location ?? undefined,
  done: r.done,
  doneBy: r.done_by ?? undefined,
  doneAt: r.done_at ? Date.parse(r.done_at) : undefined,
  createdAt: Date.parse(r.created_at),
  info: r.info ?? undefined,
  geo: r.geo ?? undefined,
  lists: r.lists?.length ? r.lists : undefined,
})

const toRow = (i: Item) => ({
  id: i.id,
  owner: i.owner,
  title: i.title,
  category: i.category,
  note: i.note ?? null,
  location: i.location ?? null,
  done: i.done,
  done_by: i.doneBy ?? null,
  done_at: i.doneAt ? new Date(i.doneAt).toISOString() : null,
  created_at: new Date(i.createdAt).toISOString(),
  info: i.info ?? null,
  geo: i.geo ?? null,
  lists: i.lists ?? [],
})

export interface Buddy {
  rowId: string
  profile: Profile
}
export interface Invite {
  rowId: string
  email: string
  profile?: Profile
}

/** `paused`: private mode is on — cancel reminders (their text names real plans). */
export function useStore(me: string, myEmail: string, onError: (msg: string) => void, paused = false) {
  const [ready, setReady] = useState(false)
  const [items, setItems] = useState<Item[]>([])
  const [profiles, setProfiles] = useState<Record<string, Profile>>({})
  const [buddyRows, setBuddyRows] = useState<BuddyRow[]>([])
  const [settings, setSettings] = useState<Settings>(DEFAULT_SETTINGS)
  const [overrides, setOverrides] = useState<Overrides>({})
  const [now, setNow] = useState(() => new Date())
  const [syncing, setSyncing] = useState(false)
  const [loaded, setLoaded] = useState(false)
  const errRef = useRef(onError)
  errRef.current = onError
  const cacheKey = `items:${me}`

  const fail = (e: unknown) => {
    const msg = e && typeof e === 'object' && 'message' in e ? String((e as { message: string }).message) : 'Something went wrong'
    errRef.current(msg.includes('fetch') ? "You're offline — changes will need a connection" : msg)
  }

  const refresh = useCallback(async () => {
    setSyncing(true)
    const [it, pr, bu] = await Promise.all([
      supabase.from('items').select('*').order('created_at', { ascending: false }),
      supabase.from('profiles').select('id,email,username,display_name,avatar_style,avatar_seed'),
      supabase.from('buddies').select('*'),
    ])
    setSyncing(false)
    if (it.error || pr.error || bu.error) return fail(it.error ?? pr.error ?? bu.error)
    const profs = Object.fromEntries((pr.data as Profile[]).map((p) => [p.id, p]))
    setItems((it.data as ItemRow[]).map(fromRow))
    setProfiles(profs)
    setBuddyRows(bu.data as BuddyRow[])
    setLoaded(true)
    save(`social:${me}`, { profiles: profs, buddyRows: bu.data })
  }, [me])

  // Initial load: cached data first for an instant UI, then the server.
  useEffect(() => {
    let alive = true
    ;(async () => {
      const [cached, social, s, o, legacy] = await Promise.all([
        loadArray<Item>(cacheKey),
        loadObject<{ profiles: Record<string, Profile>; buddyRows: BuddyRow[] }>(`social:${me}`, { profiles: {}, buddyRows: [] }),
        loadObject<Settings>('settings', DEFAULT_SETTINGS),
        loadObject<Overrides>('overrides', {}),
        loadArray<Item>('items'),
      ])
      if (!alive) return
      setItems(cached)
      setProfiles(social.profiles)
      setBuddyRows(social.buddyRows)
      if (social.profiles[me]) setLoaded(true)
      setSettings(s)
      setOverrides(o)
      setReady(true)

      // One-time upload of spots saved before accounts existed.
      if (legacy.length) {
        const { error } = await supabase
          .from('items')
          .upsert(legacy.map((i) => toRow({ ...i, owner: me })), { onConflict: 'id', ignoreDuplicates: true })
        if (!error) await Preferences.remove({ key: 'items' })
      }
      await refresh()
      setLoaded(true)
    })()
    const t = setInterval(() => setNow(new Date()), 60_000)
    return () => {
      alive = false
      clearInterval(t)
    }
  }, [me, cacheKey, refresh])

  // Live updates from buddies.
  useEffect(() => {
    const ch = supabase
      .channel(`sync:${me}`)
      .on('postgres_changes', { event: '*', schema: 'public', table: 'items' }, (p) => {
        if (p.eventType === 'DELETE') {
          const id = (p.old as { id?: string }).id
          setItems((xs) => xs.filter((x) => x.id !== id))
        } else {
          const next = fromRow(p.new as ItemRow)
          setItems((xs) => {
            const i = xs.findIndex((x) => x.id === next.id)
            if (i === -1) return [next, ...xs]
            const copy = [...xs]
            copy[i] = next
            return copy
          })
        }
      })
      .on('postgres_changes', { event: '*', schema: 'public', table: 'buddies' }, () => refresh())
      .on('postgres_changes', { event: 'UPDATE', schema: 'public', table: 'profiles' }, (p) => {
        const pr = p.new as Profile
        setProfiles((m) => (m[pr.id] ? { ...m, [pr.id]: pr } : m))
      })
      .subscribe()

    // Coming back to the app: one refetch at most every 20s (resume + visibilitychange both fire).
    let last = Date.now()
    const soft = () => {
      if (Date.now() - last < 20_000) return
      last = Date.now()
      refresh()
    }
    const sub = Capacitor.isNativePlatform() ? CapApp.addListener('resume', soft) : null
    const onFocus = () => document.visibilityState === 'visible' && soft()
    document.addEventListener('visibilitychange', onFocus)
    return () => {
      supabase.removeChannel(ch)
      sub?.then((h) => h.remove())
      document.removeEventListener('visibilitychange', onFocus)
    }
  }, [me, refresh])

  // Derived buddy data.
  const { buddies, incoming, outgoing } = useMemo(() => {
    const buddies: Buddy[] = []
    const incoming: Invite[] = []
    const outgoing: Invite[] = []
    for (const r of buddyRows) {
      const mineSent = r.inviter === me
      if (r.status === 'accepted') {
        const other = mineSent ? r.invitee : r.inviter
        const p = other ? profiles[other] : undefined
        if (p) buddies.push({ rowId: r.id, profile: p })
      } else if (r.status === 'pending') {
        if (mineSent) outgoing.push({ rowId: r.id, email: r.invitee_email, profile: r.invitee ? profiles[r.invitee] : undefined })
        else if (r.invitee === me || r.invitee_email.toLowerCase() === myEmail.toLowerCase())
          incoming.push({ rowId: r.id, email: r.invitee_email, profile: profiles[r.inviter] })
      }
    }
    return { buddies, incoming, outgoing }
  }, [buddyRows, profiles, me, myEmail])

  const buddyIds = useMemo(() => new Set(buddies.map((b) => b.profile.id)), [buddies])
  // Only show spots from me and current buddies (a removed buddy's spots disappear).
  const visibleItems = useMemo(
    () => items.filter((i) => !i.owner || i.owner === me || buddyIds.has(i.owner)),
    [items, me, buddyIds],
  )
  const pool = useMemo(
    () => (settings.includeBuddies ? visibleItems : visibleItems.filter((i) => !i.owner || i.owner === me)),
    [visibleItems, settings.includeBuddies, me],
  )

  // Persist + reschedule notifications.
  const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)
  useEffect(() => {
    if (!ready) return
    // One batched write + reschedule after things settle, instead of on every change.
    clearTimeout(timer.current)
    timer.current = setTimeout(() => {
      save(cacheKey, items)
      save('settings', settings)
      save('overrides', overrides)
      reschedule(pool, paused ? { ...settings, enabled: false } : settings, overrides).catch(() => {})
    }, paused ? 0 : 600)
  }, [items, pool, settings, overrides, ready, cacheKey, paused])

  const anchor = useMemo(() => cycleAnchor(settings.weekday, now), [settings.weekday, now])
  const anchorKey = dateKey(anchor)
  const picks = useMemo(() => picksFor(pool, settings, anchorKey, overrides), [pool, settings, anchorKey, overrides])

  // ── item mutations (optimistic) ───────────────────────────────────────────
  const add = useCallback(
    (data: Omit<Item, 'id' | 'done' | 'createdAt'>) => {
      const item: Item = { ...data, id: uid(), done: false, createdAt: Date.now(), owner: me }
      setItems((xs) => [item, ...xs])
      supabase.from('items').insert(toRow(item)).then(({ error }) => {
        if (error) {
          setItems((xs) => xs.filter((x) => x.id !== item.id))
          fail(error)
        }
      })
    },
    [me],
  )

  const patchItem = useCallback(
    (id: string, patch: Partial<Item>) => {
      let before: Item | undefined
      setItems((xs) =>
        xs.map((x) => {
          if (x.id !== id) return x
          before = x
          return { ...x, ...patch }
        }),
      )
      const row: Record<string, unknown> = {}
      if ('title' in patch) row.title = patch.title
      if ('category' in patch) row.category = patch.category
      if ('note' in patch) row.note = patch.note ?? null
      if ('location' in patch) row.location = patch.location ?? null
      if ('done' in patch) row.done = patch.done
      if ('doneBy' in patch) row.done_by = patch.doneBy ?? null
      if ('info' in patch) row.info = patch.info ?? null
      if ('geo' in patch) row.geo = patch.geo ?? null
      if ('lists' in patch) row.lists = patch.lists ?? []
      if ('doneAt' in patch) row.done_at = patch.doneAt ? new Date(patch.doneAt).toISOString() : null
      supabase.from('items').update(row).eq('id', id).then(({ error }) => {
        if (error) {
          if (before) setItems((xs) => xs.map((x) => (x.id === id ? before! : x)))
          fail(error)
        }
      })
    },
    [],
  )

  const update = useCallback(
    (id: string, patch: Partial<Item>) =>
      patchItem(id, { note: undefined, location: undefined, ...patch }),
    [patchItem],
  )

  const setInfo = useCallback((id: string, info: SpotInfo | undefined) => patchItem(id, { info }), [patchItem])
  const setGeo = useCallback((id: string, geo: Geo) => patchItem(id, { geo }), [patchItem])

  // ── collections (stored as names on each spot) ────────────────────────────
  const itemsRef = useRef(items)
  itemsRef.current = items
  /** Rename (to a name) or delete (to null) a collection on every spot in it. */
  const editList = useCallback(
    (name: string, to: string | null) => {
      for (const x of itemsRef.current) {
        if (!x.lists?.includes(name)) continue
        const next = x.lists.filter((l) => l !== name)
        if (to && !next.includes(to)) next.push(to)
        patchItem(x.id, { lists: next.length ? next : undefined })
      }
    },
    [patchItem],
  )

  const toggleDone = useCallback(
    (id: string) => {
      const x = items.find((i) => i.id === id)
      if (!x) return
      patchItem(id, x.done ? { done: false, doneBy: undefined, doneAt: undefined } : { done: true, doneBy: me, doneAt: Date.now() })
    },
    [items, me, patchItem],
  )

  const remove = useCallback(
    (id: string) => {
      const index = items.findIndex((x) => x.id === id)
      const item = items[index]
      if (!item) return () => {}
      setItems((xs) => xs.filter((x) => x.id !== id))
      supabase.from('items').delete().eq('id', id).then(({ error }) => {
        if (error) {
          setItems((xs) => [item, ...xs])
          fail(error)
        }
      })
      return () => {
        setItems((xs) => {
          const next = [...xs]
          next.splice(Math.min(index, next.length), 0, item)
          return next
        })
        supabase.from('items').upsert(toRow(item)).then(({ error }) => error && fail(error))
      }
    },
    [items],
  )

  // ── weekend picks ─────────────────────────────────────────────────────────
  const setOverride = useCallback(
    (ids: string[]) => {
      setOverrides((o) => {
        const cutoff = dateKey(new Date(Date.now() - 14 * 86_400_000))
        const kept = Object.fromEntries(Object.entries(o).filter(([k]) => k >= cutoff))
        return { ...kept, [anchorKey]: ids }
      })
    },
    [anchorKey],
  )

  const shuffle = useCallback(() => {
    const pending = pool.filter((i) => !i.done)
    const current = new Set(picks.map((p) => p.id))
    const fresh = pending.filter((p) => !current.has(p.id))
    const next = pickItems(fresh.length >= settings.picks ? fresh : pending, settings.picks, uid())
    setOverride(next.map((n) => n.id))
  }, [pool, picks, settings.picks, setOverride])

  const swapOne = useCallback(
    (id: string) => {
      const shown = new Set(picks.map((p) => p.id))
      const candidates = pool.filter((p) => !p.done && !shown.has(p.id))
      if (!candidates.length) return false
      const replacement = candidates[Math.floor(Math.random() * candidates.length)]
      setOverride(picks.map((p) => (p.id === id ? replacement.id : p.id)))
      return true
    },
    [pool, picks, setOverride],
  )

  // ── buddies & profile ─────────────────────────────────────────────────────
  const sendInvite = useCallback(
    async (email: string) => {
      const { data, error } = await supabase.rpc('send_invite', { p_email: email })
      if (error) throw new Error(error.message)
      await refresh()
      return data as 'invited' | 'accepted'
    },
    [refresh],
  )

  const respond = useCallback(
    async (rowId: string, accept: boolean) => {
      setBuddyRows((rs) => rs.map((r) => (r.id === rowId ? { ...r, status: accept ? 'accepted' : 'declined', invitee: me } : r)))
      const { error } = await supabase.rpc('respond_invite', { p_id: rowId, p_accept: accept })
      if (error) fail(error)
      await refresh()
    },
    [me, refresh],
  )

  const removeBuddy = useCallback(
    async (rowId: string) => {
      setBuddyRows((rs) => rs.filter((r) => r.id !== rowId))
      const { error } = await supabase.from('buddies').delete().eq('id', rowId)
      if (error) fail(error)
      await refresh()
    },
    [refresh],
  )

  const updateProfile = useCallback(
    async (patch: Partial<Pick<Profile, 'username' | 'display_name' | 'avatar_style' | 'avatar_seed'>>) => {
      const { error } = await supabase.from('profiles').update(patch).eq('id', me)
      if (error) throw new Error(error.code === '23505' ? 'That username is taken' : error.message)
      setProfiles((m) => ({ ...m, [me]: { ...m[me], ...patch } as Profile }))
    },
    [me],
  )

  return {
    ready,
    loaded,
    syncing,
    me,
    myProfile: profiles[me] as Profile | undefined,
    profiles,
    items: visibleItems,
    settings,
    setSettings,
    now,
    anchor,
    picks,
    pool,
    add,
    update,
    setInfo,
    setGeo,
    editList,
    toggleDone,
    remove,
    shuffle,
    swapOne,
    buddies,
    incoming,
    outgoing,
    sendInvite,
    respond,
    removeBuddy,
    updateProfile,
    refresh,
  }
}

export type Store = ReturnType<typeof useStore>
