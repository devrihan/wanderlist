import { Capacitor } from '@capacitor/core'
import { LocalNotifications } from '@capacitor/local-notifications'
import type { Item, Settings } from './types'
import { dateKey, joinNames, picksFor, reminderDates, type Overrides } from './weekend'

const WEEKS = 12
const BASE_ID = 7000
export const isNative = Capacitor.isNativePlatform()

const TITLES = [
  'Weekend is coming ✨',
  'Almost the weekend 🎉',
  'Your weekend, sorted 🗺️',
  'Plans for the weekend? 👀',
  'Weekend mode: loading… ☀️',
]

export async function permissionState(): Promise<'granted' | 'denied' | 'prompt' | 'web'> {
  if (!isNative) return 'web'
  const p = await LocalNotifications.checkPermissions()
  if (p.display === 'granted') return 'granted'
  if (p.display === 'denied') return 'denied'
  return 'prompt'
}

export async function ensurePermission(): Promise<boolean> {
  if (!isNative) return false
  let p = await LocalNotifications.checkPermissions()
  if (p.display !== 'granted' && p.display !== 'denied') {
    p = await LocalNotifications.requestPermissions()
  }
  return p.display === 'granted'
}

async function ensureChannel() {
  try {
    await LocalNotifications.createChannel({
      id: 'weekend',
      name: 'Weekend ideas',
      description: 'Your weekly nudge with places to go',
      importance: 4,
      visibility: 1,
      vibration: true,
    })
  } catch {
    /* channels only exist on Android */
  }
}

function body(picks: Item[]) {
  if (!picks.length) return 'Your list is empty — add a few spots for the weekend.'
  return `How about ${joinNames(picks.map((p) => p.title))}?`
}

function largeBody(picks: Item[]) {
  if (!picks.length) return undefined
  return 'You could go to:\n' + picks.map((p) => `• ${p.title}${p.location ? ` — ${p.location}` : ''}`).join('\n')
}

export async function reschedule(items: Item[], settings: Settings, overrides: Overrides) {
  if (!isNative) return
  const pending = await LocalNotifications.getPending()
  const ours = pending.notifications.filter((n) => n.id >= BASE_ID && n.id < BASE_ID + 100)
  if (ours.length) await LocalNotifications.cancel({ notifications: ours.map((n) => ({ id: n.id })) })
  if (!settings.enabled) return
  const perm = await LocalNotifications.checkPermissions()
  if (perm.display !== 'granted') return
  await ensureChannel()

  const dates = reminderDates(settings, WEEKS)
  await LocalNotifications.schedule({
    notifications: dates.map((d, i) => {
      const picks = picksFor(items, settings, dateKey(d), overrides)
      return {
        id: BASE_ID + i,
        channelId: 'weekend',
        title: TITLES[(d.getDate() + d.getMonth()) % TITLES.length],
        body: body(picks),
        largeBody: largeBody(picks),
        schedule: { at: d, allowWhileIdle: true },
        extra: { tab: 'weekend' },
      }
    }),
  })
}

export async function sendTest(picks: Item[]) {
  if (!isNative) return false
  if (!(await ensurePermission())) return false
  await ensureChannel()
  await LocalNotifications.schedule({
    notifications: [
      {
        id: 6999,
        channelId: 'weekend',
        title: TITLES[0],
        body: body(picks),
        largeBody: largeBody(picks),
        schedule: { at: new Date(Date.now() + 3000), allowWhileIdle: true },
        extra: { tab: 'weekend' },
      },
    ],
  })
  return true
}
