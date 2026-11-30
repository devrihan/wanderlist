import { App as CapApp } from '@capacitor/app'
import { LocalNotifications } from '@capacitor/local-notifications'
import type { User } from '@supabase/supabase-js'
import { AnimatePresence, MotionConfig, motion } from 'framer-motion'
import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { BuddiesSheet } from './components/BuddiesSheet'
import { FilterSheet } from './components/FilterSheet'
import { ItemSheet } from './components/ItemSheet'
import { ListView } from './components/ListView'
import { Onboarding } from './components/Onboarding'
import { SettingsSheet } from './components/SettingsSheet'
import { SignInScreen } from './components/SignInScreen'
import { TabBar, type Tab } from './components/TabBar'
import { Toast, type ToastData } from './components/Toast'
import { WeekendView } from './components/WeekendView'
import { signOut, useSession } from './lib/auth'
import { applyFilters, DEFAULT_FILTERS, type Filters, type ListTab } from './lib/filters'
import { ensurePermission, isNative, permissionState, sendTest } from './lib/notify'
import { useStore } from './lib/store'
import type { Item } from './lib/types'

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

  const s = useStore(user.id, user.email ?? '', showToast)
  const [tab, setTab] = useState<Tab>('list')
  const [sheet, setSheet] = useState<null | 'item' | 'settings' | 'filters' | 'buddies'>(null)
  const [editing, setEditing] = useState<Item | null>(null)
  const [listTab, setListTab] = useState<ListTab>('todo')
  const [filters, setFilters] = useState<Filters>(DEFAULT_FILTERS)
  const [permission, setPermission] = useState<string>('web')

  const refreshPermission = useCallback(() => {
    permissionState().then(setPermission).catch(() => {})
  }, [])

  // Native wiring: permission state, notification taps, back button, resume.
  const sheetRef = useRef(sheet)
  const tabRef = useRef(tab)
  sheetRef.current = sheet
  tabRef.current = tab
  useEffect(() => {
    refreshPermission()
    if (!isNative) return
    const subs = [
      LocalNotifications.addListener('localNotificationActionPerformed', () => {
        setSheet(null)
        setTab('weekend')
      }),
      CapApp.addListener('backButton', () => {
        if (sheetRef.current) setSheet(null)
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

  const requestPermission = useCallback(async () => {
    await ensurePermission()
    refreshPermission()
    sRef.current.setSettings((x) => ({ ...x })) // reschedule with the new permission
  }, [refreshPermission])

  const openAdd = useCallback(() => {
    setEditing(null)
    setSheet('item')
  }, [])
  const openEdit = useCallback((item: Item) => {
    setEditing(item)
    setSheet('item')
  }, [])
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

  const buddyProfiles = useMemo(() => s.buddies.map((b) => b.profile), [s.buddies])

  if (!s.ready || (!s.myProfile && !s.loaded)) return <Splash />

  if (!s.myProfile) {
    return (
      <div className="grid h-full place-items-center px-8 text-center">
        <div>
          <div className="text-4xl">📡</div>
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
      <main className="relative z-[1]">
        <AnimatePresence mode="wait" initial={false}>
          <motion.div
            key={tab}
            initial={{ opacity: 0, x: tab === 'weekend' ? 24 : -24 }}
            animate={{ opacity: 1, x: 0 }}
            exit={{ opacity: 0, x: tab === 'weekend' ? -24 : 24, transition: { duration: 0.12, ease: 'easeIn' } }}
            transition={{ duration: 0.22, ease: [0.32, 0.72, 0, 1] }}
          >
            {tab === 'list' ? (
              <ListView
                items={s.items}
                now={s.now}
                onOpen={openEdit}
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
                profiles={s.profiles}
                buddies={buddyProfiles}
                incoming={s.incoming}
                onBuddies={openBuddies}
                onRespond={respond}
              />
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
                onAdd={openAdd}
                onSettings={openSettings}
                onEnableNotifications={requestPermission}
                me={me.id}
                profiles={s.profiles}
              />
            )}
          </motion.div>
        </AnimatePresence>
      </main>

      <TabBar
        tab={tab}
        onTab={(t) => {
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
        onClose={() => setSheet(null)}
        onSave={(data) => {
          if (editing) {
            s.update(editing.id, data)
            showToast('Saved')
          } else {
            const first = s.items.length === 0
            s.add(data)
            showToast(`Added “${data.title}”`)
            if (first && permission === 'prompt') setTimeout(requestPermission, 700)
          }
          setSheet(null)
        }}
        onDelete={remove}
        onToggleDone={(id) => {
          toggleDone(id)
          setSheet(null)
        }}
      />

      <FilterSheet
        open={sheet === 'filters'}
        onClose={() => setSheet(null)}
        filters={filters}
        onChange={setFilters}
        resultCount={applyFilters(s.items, filters, listTab, me.id).length}
        people={[me, ...buddyProfiles]}
        me={me.id}
      />

      <SettingsSheet
        open={sheet === 'settings'}
        onClose={() => setSheet(null)}
        settings={s.settings}
        onChange={async (next) => {
          s.setSettings(next)
          if (next.enabled && !s.settings.enabled && permission !== 'granted') requestPermission()
        }}
        picks={s.picks}
        permission={permission}
        onTest={() => sendTest(s.picks)}
        onRequestPermission={requestPermission}
        stats={{ total: s.items.length, done: s.items.filter((i) => i.done).length }}
        hasBuddies={s.buddies.length > 0}
      />

      <BuddiesSheet
        open={sheet === 'buddies'}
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
    </div>
  )
}
