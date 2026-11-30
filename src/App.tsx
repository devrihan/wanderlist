import { App as CapApp } from '@capacitor/app'
import { LocalNotifications } from '@capacitor/local-notifications'
import { AnimatePresence, MotionConfig, motion } from 'framer-motion'
import { useCallback, useEffect, useRef, useState } from 'react'
import { FilterSheet } from './components/FilterSheet'
import { ItemSheet } from './components/ItemSheet'
import { ListView } from './components/ListView'
import { SettingsSheet } from './components/SettingsSheet'
import { TabBar, type Tab } from './components/TabBar'
import { Toast, type ToastData } from './components/Toast'
import { WeekendView } from './components/WeekendView'
import { ensurePermission, isNative, permissionState, sendTest } from './lib/notify'
import { applyFilters, DEFAULT_FILTERS, type Filters, type ListTab } from './lib/filters'
import { useStore } from './lib/store'
import type { Item } from './lib/types'

export default function App() {
  const s = useStore()
  const [tab, setTab] = useState<Tab>('list')
  const [sheet, setSheet] = useState<null | 'item' | 'settings' | 'filters'>(null)
  const [editing, setEditing] = useState<Item | null>(null)
  const [listTab, setListTab] = useState<ListTab>('todo')
  const [filters, setFilters] = useState<Filters>(DEFAULT_FILTERS)
  const [toast, setToast] = useState<ToastData | null>(null)
  const [permission, setPermission] = useState<string>('web')
  const toastTimer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)

  const refreshPermission = useCallback(() => {
    permissionState().then(setPermission).catch(() => {})
  }, [])

  const showToast = useCallback((message: string, action?: ToastData['action']) => {
    clearTimeout(toastTimer.current)
    setToast({ id: Date.now(), message, action })
    toastTimer.current = setTimeout(() => setToast(null), action ? 4500 : 2200)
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

  const requestPermission = async () => {
    await ensurePermission()
    refreshPermission()
    // trigger a reschedule now that we may have permission
    s.setSettings((x) => ({ ...x }))
  }

  const openAdd = () => {
    setEditing(null)
    setSheet('item')
  }
  const openEdit = (item: Item) => {
    setEditing(item)
    setSheet('item')
  }

  const remove = (id: string) => {
    const item = s.items.find((i) => i.id === id)
    const undo = s.remove(id)
    setSheet(null)
    showToast(`Removed “${item?.title ?? 'item'}”`, { label: 'Undo', run: undo })
  }

  const toggleDone = (id: string) => {
    const item = s.items.find((i) => i.id === id)
    s.toggleDone(id)
    if (item && !item.done) showToast('Nice! Moved to Been there ✨', { label: 'Undo', run: () => s.toggleDone(id) })
  }

  if (!s.ready) return <div className="h-full bg-paper" />

  return (
    <MotionConfig reducedMotion="user">
      <div className="grain relative mx-auto min-h-full max-w-lg">
        <main className="relative z-[1]">
          <AnimatePresence mode="wait" initial={false}>
            <motion.div
              key={tab}
              initial={{ opacity: 0, x: tab === 'weekend' ? 24 : -24 }}
              animate={{ opacity: 1, x: 0 }}
              exit={{ opacity: 0, x: tab === 'weekend' ? -24 : 24 }}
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
                  onSettings={() => setSheet('settings')}
                  tab={listTab}
                  onTab={(t) => {
                    setListTab(t)
                    setFilters((f) => ({ ...f, query: '', categories: [] }))
                  }}
                  filters={filters}
                  onFilters={setFilters}
                  onOpenFilters={() => setSheet('filters')}
                />
              ) : (
                <WeekendView
                  picks={s.picks}
                  pendingCount={s.items.filter((i) => !i.done).length}
                  settings={s.settings}
                  now={s.now}
                  permission={permission}
                  onShuffle={s.shuffle}
                  onSwap={s.swapOne}
                  onDone={toggleDone}
                  onAdd={openAdd}
                  onSettings={() => setSheet('settings')}
                  onEnableNotifications={requestPermission}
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
          resultCount={applyFilters(s.items, filters, listTab).length}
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
        />
      </div>
    </MotionConfig>
  )
}
