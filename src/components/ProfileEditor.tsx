import { AnimatePresence, motion } from 'framer-motion'
import { AtSign, Check, Dices, Loader2, X } from 'lucide-react'
import { useEffect, useMemo, useState } from 'react'
import { AVATAR_STYLES, randomSeed, type AvatarStyle } from '../lib/avatar'
import { AvatarImg } from './Avatar'
import { tap, thud } from '../lib/haptics'
import { supabase } from '../lib/supabase'
import type { Profile } from '../lib/types'

interface Props {
  profile: Profile
  cta: string
  onSave: (p: { username: string; avatar_style: string; avatar_seed: string }) => Promise<void>
}

const clean = (s: string) =>
  s
    .toLowerCase()
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replace(/[^a-z0-9_.]/g, '')
    .slice(0, 20)

export function suggestUsername(p: Profile) {
  const base = clean(p.display_name?.split(' ')[0] || p.email.split('@')[0])
  return base.length >= 3 ? base : `${base}wander`.slice(0, 20)
}

export function ProfileEditor({ profile, cta, onSave }: Props) {
  const [username, setUsername] = useState(profile.username ?? suggestUsername(profile))
  const [style, setStyle] = useState<string>(profile.avatar_style)
  const [seed, setSeed] = useState(profile.avatar_seed)
  const [seeds, setSeeds] = useState(() => Array.from({ length: 7 }, randomSeed))
  const [spin, setSpin] = useState(0)
  const [check, setCheck] = useState<'idle' | 'checking' | 'ok' | 'taken' | 'invalid'>('idle')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const valid = /^[a-z0-9_.]{3,20}$/.test(username)

  useEffect(() => {
    if (!valid) {
      setCheck(username ? 'invalid' : 'idle')
      return
    }
    if (username === profile.username) {
      setCheck('ok')
      return
    }
    setCheck('checking')
    const t = setTimeout(async () => {
      const { data, error } = await supabase.rpc('username_available', { p_name: username })
      setCheck(error ? 'idle' : data ? 'ok' : 'taken')
    }, 350)
    return () => clearTimeout(t)
  }, [username, valid, profile.username])

  const options = useMemo(() => [seed, ...seeds.filter((s) => s !== seed)].slice(0, 8), [seed, seeds])

  const save = async () => {
    if (!valid || check === 'taken') return
    setSaving(true)
    setError(null)
    try {
      await onSave({ username, avatar_style: style, avatar_seed: seed })
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not save')
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="flex flex-col gap-5">
      {/* big avatar */}
      <div className="flex flex-col items-center">
        <div className="relative">
          <AnimatePresence mode="popLayout">
            <motion.div
              key={`${style}:${seed}`}
              className="size-32 rounded-full shadow-xl shadow-ink/15 ring-4 ring-white"
              initial={{ scale: 0.6, opacity: 0, rotate: -20 }}
              animate={{ scale: 1, opacity: 1, rotate: 0 }}
              exit={{ scale: 0.6, opacity: 0, rotate: 20 }}
              transition={{ type: 'spring', stiffness: 380, damping: 22 }}
            >
              <AvatarImg avatarStyle={style} seed={seed} alt="Your avatar" className="size-full rounded-full" />
            </motion.div>
          </AnimatePresence>
          <motion.button
            whileTap={{ scale: 0.85 }}
            onClick={() => {
              thud()
              setSpin((s) => s + 1)
              setSeed(randomSeed())
              setSeeds(Array.from({ length: 7 }, randomSeed))
            }}
            aria-label="Random avatar"
            className="absolute -right-1 -bottom-1 grid size-11 place-items-center rounded-full bg-accent text-white shadow-lg shadow-accent/40 ring-4 ring-paper"
          >
            <motion.span animate={{ rotate: spin * 360 }} transition={{ type: 'spring', stiffness: 200, damping: 14 }}>
              <Dices className="size-5" />
            </motion.span>
          </motion.button>
        </div>
      </div>

      {/* style */}
      <div>
        <Label>Style</Label>
        <div className="no-scrollbar -mx-6 flex gap-2 overflow-x-auto px-6 pb-1">
          {(Object.keys(AVATAR_STYLES) as AvatarStyle[]).map((st) => {
            const on = st === style
            return (
              <motion.button
                key={st}
                whileTap={{ scale: 0.92 }}
                onClick={() => {
                  tap()
                  setStyle(st)
                }}
                className={`flex shrink-0 flex-col items-center gap-1.5 rounded-2xl border-[1.5px] p-2 pb-1.5 transition-colors ${on ? 'border-accent bg-accent/8' : 'border-line bg-white'}`}
              >
                <AvatarImg avatarStyle={st} seed={seed} className="size-12 rounded-full" />
                <span className={`text-[11.5px] font-bold ${on ? 'text-accent-ink' : 'text-ink-3'}`}>{AVATAR_STYLES[st].label}</span>
              </motion.button>
            )
          })}
        </div>
      </div>

      {/* variations */}
      <div>
        <Label>Pick a look</Label>
        <div className="grid grid-cols-4 gap-2.5">
          {options.map((s, i) => (
            <motion.button
              key={s}
              initial={{ opacity: 0, scale: 0.6 }}
              animate={{ opacity: 1, scale: 1 }}
              transition={{ delay: i * 0.03, type: 'spring', stiffness: 400, damping: 22 }}
              whileTap={{ scale: 0.9 }}
              onClick={() => {
                tap()
                setSeed(s)
              }}
              className={`relative aspect-square rounded-full p-0.5 transition-shadow ${s === seed ? 'ring-[3px] ring-accent' : ''}`}
            >
              <AvatarImg avatarStyle={style} seed={s} className="size-full rounded-full" />
            </motion.button>
          ))}
        </div>
      </div>

      {/* username */}
      <div>
        <Label>Username</Label>
        <div className="relative">
          <AtSign className="pointer-events-none absolute top-1/2 left-4 size-[18px] -translate-y-1/2 text-ink-3" />
          <input
            value={username}
            onChange={(e) => setUsername(clean(e.target.value))}
            placeholder="yourname"
            autoCapitalize="none"
            autoCorrect="off"
            spellCheck={false}
            className="field pr-11 pl-11 text-[16px] font-bold"
          />
          <span className="absolute top-1/2 right-4 -translate-y-1/2">
            {check === 'checking' && <Loader2 className="size-[18px] animate-spin text-ink-3" />}
            {check === 'ok' && <Check className="size-[18px] text-emerald-600" strokeWidth={3} />}
            {(check === 'taken' || check === 'invalid') && <X className="size-[18px] text-red-500" strokeWidth={3} />}
          </span>
        </div>
        <p className={`mt-1.5 px-1 text-[12.5px] ${check === 'taken' || check === 'invalid' ? 'text-red-600' : 'text-ink-3'}`}>
          {check === 'taken'
            ? 'That one is taken — try another'
            : check === 'invalid'
              ? '3–20 characters: letters, numbers, _ or .'
              : 'This is how buddies will see you'}
        </p>
      </div>

      {error && <p className="text-center text-[13px] text-red-600">{error}</p>}

      <motion.button
        whileTap={{ scale: 0.97 }}
        disabled={!valid || check === 'taken' || check === 'checking' || saving}
        onClick={save}
        className="flex h-14 items-center justify-center gap-2 rounded-2xl bg-ink text-[16px] font-bold text-paper shadow-lg shadow-ink/20 disabled:opacity-50"
      >
        {saving ? <Loader2 className="size-5 animate-spin" /> : <Check className="size-5" strokeWidth={2.6} />}
        {cta}
      </motion.button>
    </div>
  )
}

function Label({ children }: { children: React.ReactNode }) {
  return <div className="mb-2 px-1 text-[12px] font-bold tracking-[0.08em] text-ink-3 uppercase">{children}</div>
}
