import { motion } from 'framer-motion'
import { BellRing, EyeOff, Moon, Send, Smartphone, Sun } from 'lucide-react'
import { useState } from 'react'
import { tap } from '../lib/haptics'
import type { ThemePref } from '../lib/theme'
import { WEEKDAYS, WEEKDAYS_LONG, type Item, type Settings } from '../lib/types'
import { formatTime, joinNames } from '../lib/weekend'
import { CatArt } from './CatArt'
import { Sheet } from './Sheet'

interface Props {
  open: boolean
  onClose: () => void
  settings: Settings
  onChange: (s: Settings) => void
  picks: Item[]
  permission: string
  onTest: () => Promise<boolean>
  onRequestPermission: () => void
  stats: { total: number; done: number }
  hasBuddies: boolean
  /** Private mode controls. Left out while private mode is on, so the section doesn't exist. */
  privacy?: { hasPin: boolean; onSetPin: () => void; onRemovePin: () => void }
  theme: ThemePref
  onTheme: (t: ThemePref) => void
}

const THEMES = [
  { id: 'light' as const, label: 'Light', Icon: Sun },
  { id: 'dark' as const, label: 'Dark', Icon: Moon },
  { id: 'system' as const, label: 'System', Icon: Smartphone },
]

export function SettingsSheet({ open, onClose, settings, onChange, picks, permission, onTest, onRequestPermission, stats, hasBuddies, privacy, theme, onTheme }: Props) {
  const [sent, setSent] = useState<'idle' | 'sent' | 'fail'>('idle')
  const set = (patch: Partial<Settings>) => {
    tap()
    onChange({ ...settings, ...patch })
  }
  const time = `${String(settings.hour).padStart(2, '0')}:${String(settings.minute).padStart(2, '0')}`

  return (
    <Sheet
      open={open}
      onClose={onClose}
      title={
        <h2 className="text-[26px] font-bold tracking-tight">
          Your <span className="font-serif text-[30px] font-normal text-accent italic">settings</span>
        </h2>
      }
    >
      <div className="flex flex-col gap-4 pt-2 pb-2">
        {/* appearance */}
        <div>
          <Label>Appearance</Label>
          <div className="glass flex rounded-[20px] p-1.5">
            {THEMES.map(({ id, label, Icon }) => {
              const active = theme === id
              return (
                <button
                  key={id}
                  aria-pressed={active}
                  onClick={() => {
                    tap()
                    onTheme(id)
                  }}
                  className={`relative flex h-14 flex-1 flex-col items-center justify-center gap-0.5 rounded-[15px] text-[12.5px] font-bold transition-colors ${active ? 'text-ink' : 'text-ink-3'}`}
                >
                  {active && (
                    <motion.span
                      layoutId="theme-pill"
                      className="absolute inset-0 rounded-[15px] bg-surface card-shadow"
                      transition={{ type: 'spring', stiffness: 500, damping: 36 }}
                    />
                  )}
                  <Icon className="relative size-[18px]" />
                  <span className="relative">{label}</span>
                </button>
              )
            })}
          </div>
        </div>

        <Label>Weekend nudge</Label>
        {/* toggle */}
        <div className="flex items-center gap-3.5 rounded-[22px] bg-surface p-4 card-shadow">
          <div className="grid size-11 place-items-center rounded-2xl bg-accent/12 text-accent">
            <BellRing className="size-5" />
          </div>
          <div className="flex-1">
            <div className="text-[15px] font-bold">Weekly reminder</div>
            <div className="text-[13px] text-ink-2">
              {settings.enabled
                ? `Every ${WEEKDAYS_LONG[settings.weekday]} at ${formatTime(settings.hour, settings.minute)}`
                : 'Off'}
            </div>
          </div>
          <Switch on={settings.enabled} onChange={(v) => set({ enabled: v })} />
        </div>

        {permission === 'denied' && settings.enabled && (
          <div className="rounded-2xl bg-amber-50 p-3.5 text-[13px] text-amber-800">
            Notifications are blocked. Allow them for Wanderlist in your phone's Settings → Apps → Notifications.
          </div>
        )}
        {permission === 'prompt' && settings.enabled && (
          <button
            onClick={onRequestPermission}
            className="rounded-2xl gel px-4 py-3 text-[14px] font-bold text-white"
          >
            Allow notifications
          </button>
        )}

        <motion.div
          animate={{ opacity: settings.enabled ? 1 : 0.4 }}
          className={`flex flex-col gap-4 ${settings.enabled ? '' : 'pointer-events-none'}`}
        >
          <div>
            <Label>Day</Label>
            <div className="flex justify-between gap-1.5">
              {WEEKDAYS.map((d, i) => {
                const active = settings.weekday === i
                return (
                  <motion.button
                    key={d}
                    whileTap={{ scale: 0.88 }}
                    onClick={() => set({ weekday: i })}
                    className={`relative grid aspect-square flex-1 place-items-center rounded-2xl text-[13px] font-bold ${active ? 'text-white' : 'bg-surface text-ink-2 card-shadow'}`}
                  >
                    {active && (
                      <motion.span
                        layoutId="day-pill"
                        className="gel absolute inset-0 rounded-2xl"
                        transition={{ type: 'spring', stiffness: 500, damping: 34 }}
                      />
                    )}
                    <span className="relative">{d.slice(0, 2)}</span>
                  </motion.button>
                )
              })}
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <Label>Time</Label>
              <input
                type="time"
                value={time}
                onChange={(e) => {
                  const [h, m] = e.target.value.split(':').map(Number)
                  if (!Number.isNaN(h) && !Number.isNaN(m)) onChange({ ...settings, hour: h, minute: m })
                }}
                className="field h-[52px] text-[16px] font-bold"
              />
            </div>
            <div>
              <Label>Ideas per nudge</Label>
              <div className="flex h-[52px] rounded-2xl bg-paper-2 p-1">
                {([1, 2, 3] as const).map((n) => (
                  <button
                    key={n}
                    onClick={() => set({ picks: n })}
                    className={`relative flex-1 rounded-xl text-[15px] font-bold ${settings.picks === n ? 'text-ink' : 'text-ink-3'}`}
                  >
                    {settings.picks === n && (
                      <motion.span
                        layoutId="picks-pill"
                        className="absolute inset-0 rounded-xl bg-surface card-shadow"
                        transition={{ type: 'spring', stiffness: 500, damping: 36 }}
                      />
                    )}
                    <span className="relative">{n}</span>
                  </button>
                ))}
              </div>
            </div>
          </div>

          {hasBuddies && (
            <div className="flex items-center gap-3.5 rounded-[22px] bg-surface p-4 card-shadow">
              <div className="grid size-11 place-items-center rounded-2xl bg-paper-2"><CatArt name="map" size={26} /></div>
              <div className="flex-1">
                <div className="text-[15px] font-bold">Include buddies' spots</div>
                <div className="text-[13px] text-ink-2">Mix their ideas into your weekend picks</div>
              </div>
              <Switch on={settings.includeBuddies} onChange={(v) => set({ includeBuddies: v })} />
            </div>
          )}

          {/* preview */}
          <div>
            <Label>Preview</Label>
            <div className="rounded-[20px] bg-ink/[0.04] p-3">
              <div className="rounded-2xl bg-surface p-3.5 card-shadow">
                <div className="flex items-center gap-2 text-[11.5px] text-ink-3">
                  <span className="grid size-4 place-items-center rounded-full bg-accent text-[9px] text-white">●</span>
                  Wanderlist · {WEEKDAYS[settings.weekday]} {formatTime(settings.hour, settings.minute)}
                </div>
                <div className="mt-1.5 text-[14px] font-bold">Weekend is coming</div>
                <div className="text-[13px] leading-snug text-ink-2">
                  {picks.length
                    ? `How about ${joinNames(picks.map((p) => p.title))}?`
                    : 'Your list is empty — add a few spots for the weekend.'}
                </div>
              </div>
            </div>
          </div>

          <motion.button
            whileTap={{ scale: 0.97 }}
            onClick={async () => {
              tap()
              const ok = await onTest()
              setSent(ok ? 'sent' : 'fail')
              setTimeout(() => setSent('idle'), 3000)
            }}
            className="flex h-12 items-center justify-center gap-2 rounded-2xl bg-ink text-[14px] font-bold text-paper"
          >
            <Send className="size-4" />
            {sent === 'sent' ? 'Arriving in 3 seconds…' : sent === 'fail' ? 'Only works in the Android app' : 'Send a test notification'}
          </motion.button>
        </motion.div>

        {privacy && (
          <div className="mt-2 rounded-[22px] bg-surface p-4 card-shadow">
            <div className="flex items-center gap-3.5">
              <div className="grid size-11 place-items-center rounded-2xl bg-ink/[0.06] text-ink-2">
                <EyeOff className="size-5" />
              </div>
              <div className="flex-1">
                <div className="text-[15px] font-bold">Private mode</div>
                <div className="text-[13px] text-ink-2">{privacy.hasPin ? 'PIN set' : 'Set a PIN to start'}</div>
              </div>
            </div>
            <p className="mt-3 text-[13px] leading-snug text-ink-2">
              Hold the <b className="text-ink">Where to next?</b> heading for 1 second to hide your list, buddies and profile. To bring
              them back, hold it for 2 seconds and enter your PIN.
            </p>
            <div className="mt-3 flex gap-2">
              <button
                onClick={() => {
                  tap()
                  privacy.onSetPin()
                }}
                className="h-10 flex-1 rounded-xl bg-ink text-[13.5px] font-bold text-paper"
              >
                {privacy.hasPin ? 'Change PIN' : 'Set a PIN'}
              </button>
              {privacy.hasPin && (
                <button
                  onClick={() => {
                    tap()
                    privacy.onRemovePin()
                  }}
                  className="h-10 flex-1 rounded-xl bg-paper-2 text-[13.5px] font-bold text-ink-2"
                >
                  Remove PIN
                </button>
              )}
            </div>
          </div>
        )}

        <div className="mt-2 grid grid-cols-2 gap-3">
          <Stat value={stats.total - stats.done} label="To explore" />
          <Stat value={stats.done} label="Been there" />
        </div>
        <p className="pt-1 pb-1 text-center text-[12px] text-ink-3">Wanderlist · picks change every week</p>
      </div>
    </Sheet>
  )
}

function Stat({ value, label }: { value: number; label: string }) {
  return (
    <div className="rounded-[20px] bg-surface p-4 card-shadow">
      <div className="font-serif text-[34px] leading-none">{value}</div>
      <div className="mt-1 text-[12px] font-semibold text-ink-3">{label}</div>
    </div>
  )
}

function Label({ children }: { children: React.ReactNode }) {
  return <div className="mb-2 px-1 text-[12px] font-bold tracking-[0.08em] text-ink-3 uppercase">{children}</div>
}

function Switch({ on, onChange }: { on: boolean; onChange: (v: boolean) => void }) {
  return (
    <button
      role="switch"
      aria-checked={on}
      onClick={() => onChange(!on)}
      className={`flex h-8 w-[52px] items-center rounded-full p-1 transition-colors duration-300 ${on ? 'justify-end bg-accent' : 'justify-start bg-ink/15'}`}
    >
      <motion.span layout transition={{ type: 'spring', stiffness: 600, damping: 32 }} className="size-6 rounded-full bg-white shadow" />
    </button>
  )
}
