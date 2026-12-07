import { App as CapApp } from '@capacitor/app'
import { LocalNotifications } from '@capacitor/local-notifications'
import type { User } from '@supabase/supabase-js'
import { AnimatePresence, MotionConfig, motion } from 'framer-motion'
import { lazy, Suspense, useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { BuddiesSheet } from './components/BuddiesSheet'
import { CatArt } from './components/CatArt'
import { FilterSheet } from './components/FilterSheet'
import { ItemSheet } from './components/ItemSheet'
import { ListSheet } from './components/ListSheet'
import { PlanSheet } from './components/PlanSheet'
import { ListView } from './components/ListView'
import { Onboarding } from './components/Onboarding'
import { PinPad } from './components/PinPad'
import { SettingsSheet } from './components/SettingsSheet'
import { SignInScreen } from './components/SignInScreen'
import { SpotSheet } from './components/SpotSheet'
import { TAB_ORDER, TabBar, type Tab } from './components/TabBar'
import { Toast, type ToastData } from './components/Toast'
import { WeekendView } from './components/WeekendView'
import { signOut, useSession } from './lib/auth'
import { useDecoy } from './lib/decoy'
import { fetchInfo, infoInflight } from './lib/ai'
import { applyFilters, DEFAULT_FILTERS, listsOf, type Filters, type ListTab } from './lib/filters'
import { distanceTo, useGeocoder, useMyLocation } from './lib/geo'
import { ensurePermission, isNative, permissionState, sendTest } from './lib/notify'
import { thud } from './lib/haptics'
import { usePrivacy } from './lib/privacy'
import { useTheme } from './lib/theme'
import { useSharedText } from './lib/share'
import { useStore } from './lib/store'
import type { Item, Profile } from './lib/types'

// Leaflet and the map only load when the Map tab is first opened.
const MapView = lazy(() => import('./components/MapView'))

const NONE: never[] = []
const NO_PROFILES: Record<string, Profile> = {}
const NO_INVITES: never[] = []

export default function App() {
  const { session, loading } = useSession()
  return (
    <MotionConfig reducedMotion="user">
      <AnimatePresence mode="wait">
        {loading ? (
          <Splash key="splash" />
        ) : !session ? (
          <motion.div key="signin" className="h-full" exit={{ opacity: 0 }} transition={{ duration: 0.25 }}>
            <SignInScreen />
          </motion.div>
        ) : (
          <motion.div key={session.user.id} className="min-h-full" initial={{ opacity: 0 }} animate={{ opacity: 1 }}>
            <Main user={session.user} />
          </motion.div>
        )}
      </AnimatePresence>
    </MotionConfig>
  )
}

function Splash() {
  return (
    <motion.div exit={{ opacity: 0 }} className="grid h-full place-items-center bg-paper">
      <motion.div
        className="size-10 rounded-full border-[3px] border-accent/25 border-t-accent"
        animate={{ rotate: 360 }}
        transition={{ duration: 0.9, repeat: Infinity, ease: 'linear' }}
      />
    </motion.div>
  )
}

function Main({ user }: { user: User }) {
  const [toast, setToast] = useState<ToastData | null>(null)
  const toastTimer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)
  const showToast = useCallback((message: string, action?: ToastData['action']) => {
    clearTimeout(toastTimer.current)
    setToast({ id: Date.now(), message, action })
    toastTimer.current = setTimeout(() => setToast(null), action ? 4500 : 2600)
  }, [])

  const privacy = usePrivacy()
  const theme = useTheme()
  const priv = privacy.on
  const real = useStore(user.id, user.email ?? '', showToast, priv)
  const decoy = useDecoy(user.id, real.now)
  // What the screens show: the real store, or a blank throwaway one in private mode.
  const s = priv ? { ...real, ...decoy } : real
  const [pin, setPin] = useState<null | 'set' | 'set-on' | 'unlock'>(null)
  const [tab, setTab] = useState<Tab>('list')
  const [sheet, setSheet] = useState<null | 'item' | 'spot' | 'settings' | 'filters' | 'buddies' | 'plan' | 'list'>(null)
  const [planIds, setPlanIds] = useState<string[]>([])
  const [editingList, setEditingList] = useState<string | null>(null)
  const [prevTab, setPrevTab] = useState<Tab>('list')
  const [spotId, setSpotId] = useState<string | null>(null)
  const [editing, setEditing] = useState<Item | null>(null)
  const [listTab, setListTab] = useState<ListTab>('todo')
  const [filters, setFilters] = useState<Filters>(DEFAULT_FILTERS)
  const [permission, setPermission] = useState<string>('web')
  const loc = useMyLocation()
  const geoPending = useGeocoder(s.items, s.setGeo, s.loaded !== false)

  const refreshPermission = useCallback(() => {
    permissionState().then(setPermission).catch(() => {})
  }, [])

  // Native wiring: permission state, notification taps, back button, resume.
  const sheetRef = useRef(sheet)
  const tabRef = useRef(tab)
  const pinRef = useRef(pin)
  sheetRef.current = sheet
  tabRef.current = tab
  pinRef.current = pin
  useEffect(() => {
    refreshPermission()
    if (!isNative) return
    const subs = [
      LocalNotifications.addListener('localNotificationActionPerformed', () => {
        setSheet(null)
        setTab('weekend')
      }),
      CapApp.addListener('backButton', () => {
        if (pinRef.current) setPin(null)
        else if (sheetRef.current) setSheet(null)
        else if (tabRef.current !== 'list') setTab('list')
        else CapApp.minimizeApp()
      }),
      CapApp.addListener('resume', refreshPermission),
    ]
    return () => {
      subs.forEach((p) => p.then((h) => h.remove()))
    }
  }, [refreshPermission])

  // Stable handlers (read the latest store via a ref) so the memoized ListView /
  // WeekendView / ItemCards don't re-render when only sheet/toast state changes.
  const sRef = useRef(s)
  sRef.current = s

  // Look up the weekend picks' guides (hours, prices) in the background, so closed days show up.
  const picksKey = s.picks.map((i) => i.id).join(',')
  useEffect(() => {
    if (tab !== 'weekend') return
    let cancelled = false
    ;(async () => {
      for (const it of sRef.current.picks) {
        if (cancelled) break
        if (it.info || infoInflight.has(it.id)) continue
        const p = fetchInfo(it)
        infoInflight.set(it.id, p)
        try {
          sRef.current.setInfo(it.id, await p)
        } catch {
          break // assistant busy or offline: try again next time
        } finally {
          infoInflight.delete(it.id)
        }
      }
    })()
    return () => {
      cancelled = true
    }
  }, [tab, picksKey])

  const requestPermission = useCallback(async () => {
    await ensurePermission()
    refreshPermission()
    sRef.current.setSettings((x) => ({ ...x })) // reschedule with the new permission
  }, [refreshPermission])

  const [shared, setShared] = useState<{ text: string; key: number } | null>(null)
  const openAdd = useCallback(() => {
    setShared(null)
    setEditing(null)
    setSheet('item')
  }, [])
  // "Share → Wanderlist" from Instagram, Maps, Zomato…: open a new plan and fill it from the link.
  useSharedText(
    useCallback((text: string) => {
      setPin(null)
      setTab('list')
      setEditing(null)
      setShared({ text, key: Date.now() })
      setSheet('item')
    }, []),
  )
  const openEdit = useCallback((item: Item) => {
    setShared(null)
    setEditing(item)
    setSheet('item')
  }, [])
  const openSpot = useCallback((item: Item) => {
    setSpotId(item.id)
    setSheet('spot')
  }, [])
  const openPlan = useCallback((ids: string[]) => {
    setPlanIds(ids)
    setSheet('plan')
  }, [])
  const openListEdit = useCallback((name: string) => {
    setEditingList(name)
    setSheet('list')
  }, [])
  const locate = useCallback(async () => {
    const p = await loc.request()
    if (!p) showToast('Couldn’t get your location — check it’s allowed for Wanderlist')
    return p
  }, [loc, showToast])
  // From the filter sheet: "Nearest first" needs the location before it can sort.
  const sheetFilters = useCallback(
    async (f: Filters) => {
      if (f.sort === 'nearest' && !loc.here && !(await locate())) return
      setFilters(f)
    },
    [loc.here, locate],
  )
  const openSettings = useCallback(() => setSheet('settings'), [])
  const openFilters = useCallback(() => setSheet('filters'), [])
  const openBuddies = useCallback(() => setSheet('buddies'), [])
  const changeListTab = useCallback((t: ListTab) => {
    setListTab(t)
    setFilters((f) => ({ ...f, query: '', categories: [] }))
  }, [])

  const remove = useCallback(
    (id: string) => {
      const item = sRef.current.items.find((i) => i.id === id)
      const undo = sRef.current.remove(id)
      setSheet(null)
      showToast(`Removed “${item?.title ?? 'item'}”`, { label: 'Undo', run: undo })
    },
    [showToast],
  )

  const toggleDone = useCallback(
    (id: string) => {
      const item = sRef.current.items.find((i) => i.id === id)
      sRef.current.toggleDone(id)
      if (item && !item.done) showToast('Nice! Moved to Been there ✨', { label: 'Undo', run: () => sRef.current.toggleDone(id) })
    },
    [showToast],
  )

  const respond = useCallback(
    (id: string, accept: boolean) => {
      sRef.current.respond(id, accept)
      if (accept) showToast('You’re buddies now 🎉')
    },
    [showToast],
  )

  const realBuddies = useMemo(() => real.buddies.map((b) => b.profile), [real.buddies])
  const buddyProfiles = priv ? NONE : realBuddies

  // Switching in/out of private mode starts from a clean, neutral view.
  const resetView = useCallback(() => {
    setSheet(null)
    setEditing(null)
    setTab('list')
    setListTab('todo')
    setFilters(DEFAULT_FILTERS)
    window.scrollTo({ top: 0 })
  }, [])
  const enterPrivate = useCallback(() => {
    thud()
    resetView()
    privacy.enable()
  }, [resetView, privacy])
  const unlock = useCallback(
    async (code: string) => {
      const ok = await privacy.unlock(code)
      if (ok) {
        resetView()
        decoy.reset()
      }
      return ok
    },
    [privacy, resetView, decoy],
  )
  const onHold = useCallback(() => {
    if (priv) setPin('unlock')
    else if (privacy.hasPin) enterPrivate()
    else setPin('set-on')
  }, [priv, privacy.hasPin, enterPrivate])

  if (!privacy.ready || !s.ready || (!s.myProfile && !s.loaded)) return <Splash />

  if (!s.myProfile) {
    return (
      <div className="grid h-full place-items-center px-8 text-center">
        <div>
          <CatArt name="offline" size={56} className="mx-auto" />
          <h2 className="mt-3 text-[20px] font-bold">Can't reach Wanderlist</h2>
          <p className="mt-1 text-[14px] text-ink-2">Check your connection and try again.</p>
          <div className="mt-5 flex justify-center gap-2">
            <button onClick={() => s.refresh()} className="rounded-full bg-ink px-5 py-2.5 text-[14px] font-bold text-paper">
              Retry
            </button>
            <button onClick={() => signOut()} className="rounded-full px-5 py-2.5 text-[14px] font-bold text-ink-3">
              Sign out
            </button>
          </div>
        </div>
      </div>
    )
  }

  const me = s.myProfile
  const profiles = priv ? NO_PROFILES : s.profiles
  const spotItem = spotId ? s.items.find((i) => i.id === spotId) : undefined
  const allLists = listsOf(s.items).map((l) => l.name)

  if (!me.username) {
    return (
      <Onboarding
        profile={me}
        onSave={async (p) => {
          await s.updateProfile(p)
          showToast(`Welcome, @${p.username} ✨`)
        }}
      />
    )
  }

  return (
    <div className="grain relative mx-auto min-h-full max-w-lg">
      <AnimatePresence mode="wait" initial={false}>
      <motion.main
        key={priv ? 'private' : 'real'}
        className="relative z-[1]"
        initial={{ opacity: 0, scale: 0.985 }}
        animate={{ opacity: 1, scale: 1 }}
        exit={{ opacity: 0, scale: 0.985, transition: { duration: 0.15, ease: 'easeIn' } }}
        transition={{ duration: 0.3, ease: [0.32, 0.72, 0, 1] }}
      >
        {/* Swap tabs instantly (no waiting on an exit animation), then ease the new one in. */}
          <motion.div
            key={tab}
            initial={{ opacity: 0, x: TAB_ORDER.indexOf(tab) >= TAB_ORDER.indexOf(prevTab) ? 16 : -16 }}
            animate={{ opacity: 1, x: 0 }}
            transition={{ duration: 0.18, ease: [0.32, 0.72, 0, 1] }}
          >
            {tab === 'list' ? (
              <ListView
                items={s.items}
                now={s.now}
                onOpen={openSpot}
                onToggle={toggleDone}
                onDelete={remove}
                onAdd={openAdd}
                onSettings={openSettings}
                tab={listTab}
                onTab={changeListTab}
                filters={filters}
                onFilters={setFilters}
                onOpenFilters={openFilters}
                me={me}
                profiles={profiles}
                buddies={buddyProfiles}
                incoming={priv ? NO_INVITES : s.incoming}
                onBuddies={openBuddies}
                onRespond={respond}
                guest={priv}
                onHold={onHold}
                holdMs={priv ? 2000 : 1000}
                here={loc.here}
                locStatus={loc.status}
                onLocate={locate}
                onEditList={openListEdit}
                onPlan={openPlan}
              />
            ) : tab === 'map' ? (
              <Suspense fallback={<div className="h-[100dvh]" />}>
                <MapView
                  items={s.items}
                  here={loc.here}
                  locStatus={loc.status}
                  onLocate={locate}
                  onOpen={openSpot}
                  pending={geoPending}
                  onPlan={openPlan}
                />
              </Suspense>
            ) : (
              <WeekendView
                picks={s.picks}
                pendingCount={s.pool.filter((i) => !i.done).length}
                settings={s.settings}
                now={s.now}
                permission={permission}
                onShuffle={s.shuffle}
                onSwap={s.swapOne}
                onDone={toggleDone}
                onOpen={openSpot}
                onAdd={openAdd}
                onSettings={openSettings}
                onEnableNotifications={requestPermission}
                me={me.id}
                profiles={profiles}
                onPlan={openPlan}
              />
            )}
          </motion.div>
      </motion.main>
      </AnimatePresence>

      <TabBar
        tab={tab}
        onTab={(t) => {
          setPrevTab(tab)
          setTab(t)
          window.scrollTo({ top: 0 })
        }}
        onAdd={openAdd}
        badge={tab === 'list' ? s.picks.length : 0}
      />
      <Toast toast={toast} onDismiss={() => setToast(null)} />

      <ItemSheet
        open={sheet === 'item'}
        editing={editing}
        shared={shared}
        allLists={allLists}
        defaultList={filters.list}
        onClose={() => setSheet(null)}
        onSave={(data) => {
          if (editing) {
            // Name/place/type changed → the cached AI guide is about something else now.
            const stale =
              data.title !== editing.title || (data.location ?? '') !== (editing.location ?? '') || data.category !== editing.category
            s.update(editing.id, stale ? { ...data, info: undefined } : data)
            showToast('Saved')
          } else {
            const first = s.items.length === 0
            s.add(data)
            showToast(`Added “${data.title}”`)
            if (first && !priv && permission === 'prompt') setTimeout(requestPermission, 700)
          }
          // Edits start from the spot view, so go back to it.
          setSheet(editing ? 'spot' : null)
        }}
        onDelete={remove}
        onToggleDone={(id) => {
          toggleDone(id)
          setSheet(null)
        }}
      />

      <SpotSheet
        item={sheet === 'spot' ? (spotItem ?? null) : null}
        owner={spotItem?.owner && spotItem.owner !== me.id ? profiles[spotItem.owner] : undefined}
        onClose={() => setSheet(null)}
        onEdit={openEdit}
        onToggleDone={toggleDone}
        onInfo={s.setInfo}
        distance={spotItem ? distanceTo(spotItem, loc.here) : null}
      />

      <PlanSheet
        open={sheet === 'plan'}
        initial={planIds}
        items={s.items}
        here={loc.here}
        now={s.now}
        onClose={() => setSheet(null)}
        onOpen={openSpot}
      />

      <ListSheet
        name={sheet === 'list' ? editingList : null}
        count={editingList ? s.items.filter((i) => i.lists?.includes(editingList)).length : 0}
        taken={allLists}
        onClose={() => setSheet(null)}
        onRename={(from, to) => {
          s.editList(from, to)
          setFilters((f) => (f.list === from ? { ...f, list: to } : f))
          showToast(`Renamed to “${to}”`)
        }}
        onDelete={(name) => {
          s.editList(name, null)
          setFilters((f) => (f.list === name ? { ...f, list: null } : f))
          showToast(`Deleted “${name}”`)
        }}
      />

      <FilterSheet
        open={sheet === 'filters'}
        onClose={() => setSheet(null)}
        filters={filters}
        onChange={sheetFilters}
        resultCount={applyFilters(s.items, filters, listTab, me.id, loc.here).length}
        people={[me, ...buddyProfiles]}
        me={me.id}
      />

      <SettingsSheet
        open={sheet === 'settings'}
        onClose={() => setSheet(null)}
        settings={s.settings}
        onChange={async (next) => {
          s.setSettings(next)
          if (!priv && next.enabled && !s.settings.enabled && permission !== 'granted') requestPermission()
        }}
        picks={s.picks}
        permission={permission}
        onTest={() => sendTest(s.picks)}
        onRequestPermission={requestPermission}
        stats={{ total: s.items.length, done: s.items.filter((i) => i.done).length }}
        hasBuddies={buddyProfiles.length > 0}
        theme={theme.pref}
        onTheme={theme.set}
        privacy={
          priv
            ? undefined
            : {
                hasPin: privacy.hasPin,
                onSetPin: () => setPin('set'),
                onRemovePin: () => {
                  privacy.removePin()
                  showToast('PIN removed')
                },
              }
        }
      />

      <BuddiesSheet
        open={sheet === 'buddies' && !priv}
        onClose={() => setSheet(null)}
        me={me}
        buddies={s.buddies}
        incoming={s.incoming}
        outgoing={s.outgoing}
        onInvite={s.sendInvite}
        onRespond={respond}
        onRemove={s.removeBuddy}
        onSaveProfile={s.updateProfile}
        onSignOut={() => {
          setSheet(null)
          signOut()
        }}
        toast={showToast}
      />

      <PinPad
        open={pin !== null}
        mode={pin === 'unlock' ? 'unlock' : 'set'}
        onClose={() => setPin(null)}
        onUnlock={unlock}
        onSet={async (code) => {
          if (pin === 'set-on') {
            resetView()
            await privacy.setPin(code, true)
          } else {
            await privacy.setPin(code)
            showToast('PIN saved 🔒')
          }
        }}
      />
    </div>
  )
}
