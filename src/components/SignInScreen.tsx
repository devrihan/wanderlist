import { motion } from 'framer-motion'
import { LITE } from '../lib/perf'
import { CatArt, type ArtName } from './CatArt'
import { useState } from 'react'
import { signInWithGoogle } from '../lib/auth'
import { tap } from '../lib/haptics'
import { isConfigured } from '../lib/supabase'

const FLOAT: { e: ArtName; x: string; y: string; d: number }[] = [
  { e: 'cafe', x: '12%', y: '14%', d: 0 },
  { e: 'map', x: '78%', y: '10%', d: 0.4 },
  { e: 'activity', x: '84%', y: '38%', d: 0.8 },
  { e: 'nature', x: '8%', y: '42%', d: 1.1 },
  { e: 'food', x: '62%', y: '24%', d: 0.6 },
  { e: 'place', x: '30%', y: '28%', d: 1.4 },
]

export function SignInScreen() {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const go = async () => {
    tap()
    setBusy(true)
    setError(null)
    try {
      await signInWithGoogle()
    } catch (e) {
      const msg = e instanceof Error ? e.message : String(e)
      setError(/cancel/i.test(msg) ? null : msg)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="relative mx-auto flex min-h-full max-w-lg flex-col overflow-hidden bg-paper">
      {/* glow */}
      <motion.div
        className="absolute -top-32 -right-24 size-[420px] rounded-full opacity-70 blur-3xl"
        style={{ background: 'radial-gradient(circle, #FF8AB3 0%, #FF4F8B55 45%, transparent 70%)' }}
        animate={{ scale: [1, 1.1, 1] }}
        transition={{ duration: 9, repeat: LITE ? 0 : Infinity, ease: 'easeInOut' }}
      />
      <motion.div
        className="absolute top-40 -left-32 size-[360px] rounded-full opacity-60 blur-3xl"
        style={{ background: 'radial-gradient(circle, #B794FF 0%, #B794FF44 45%, transparent 70%)' }}
        animate={{ x: [0, 30, 0] }}
        transition={{ duration: 11, repeat: LITE ? 0 : Infinity, ease: 'easeInOut' }}
      />

      <div className="relative h-[46vh]">
        {FLOAT.map((f, i) => (
          <motion.div
            key={f.e}
            className="glass absolute grid size-16 place-items-center rounded-[22px]"
            style={{ left: f.x, top: `calc(${f.y} + var(--sat))` }}
            initial={{ opacity: 0, scale: 0.4, rotate: i % 2 ? 12 : -12 }}
            animate={{ opacity: 1, scale: 1, rotate: i % 2 ? 6 : -6, y: [0, -12, 0] }}
            transition={{
              opacity: { delay: 0.1 + f.d * 0.25 },
              scale: { delay: 0.1 + f.d * 0.25, type: 'spring', stiffness: 260, damping: 16 },
              y: { duration: 3.2 + i * 0.3, repeat: LITE ? 0 : Infinity, ease: 'easeInOut', delay: f.d },
            }}
          >
            <CatArt name={f.e} size={38} />
          </motion.div>
        ))}
      </div>

      <div className="relative flex flex-1 flex-col justify-end px-7 pb-safe">
        <motion.h1
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.3, type: 'spring', stiffness: 200, damping: 24 }}
          className="text-[52px] leading-[0.95] font-extrabold tracking-[-0.04em]"
        >
          Wander
          <span className="font-serif text-[62px] font-normal tracking-normal text-accent italic">list</span>
        </motion.h1>
        <motion.p
          initial={{ opacity: 0, y: 14 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.42 }}
          className="mt-3 max-w-[300px] text-[16px] leading-snug text-ink-2"
        >
          Save the cafés, places and plans you keep meaning to try — with your buddies. We'll pick a few every weekend.
        </motion.p>

        <motion.button
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.55, type: 'spring', stiffness: 220, damping: 22 }}
          whileTap={{ scale: 0.97 }}
          disabled={busy || !isConfigured}
          onClick={go}
          className="mt-8 mb-2 flex h-[58px] items-center justify-center gap-3 rounded-2xl bg-ink text-[16px] font-bold text-paper shadow-xl shadow-ink/25 disabled:opacity-60"
        >
          {busy ? (
            <motion.span
              className="size-5 rounded-full border-[2.5px] border-paper/30 border-t-paper"
              animate={{ rotate: 360 }}
              transition={{ duration: 0.8, repeat: Infinity, ease: 'linear' }}
            />
          ) : (
            <span className="grid size-7 place-items-center rounded-full bg-white">
              <GoogleG />
            </span>
          )}
          {busy ? 'Signing in…' : 'Continue with Google'}
        </motion.button>

        {error && (
          <motion.p initial={{ opacity: 0 }} animate={{ opacity: 1 }} className="mt-2 text-center text-[13px] text-red-600">
            {error}
          </motion.p>
        )}
        {!isConfigured && (
          <p className="mt-2 text-center text-[13px] text-amber-700">Backend not configured yet (missing Supabase keys).</p>
        )}
        <p className="mt-3 mb-2 text-center text-[12px] text-ink-3">Your list syncs across devices and with buddies you invite.</p>
      </div>
    </div>
  )
}

function GoogleG() {
  return (
    <svg viewBox="0 0 48 48" className="size-[18px]">
      <path fill="#FFC107" d="M43.6 20.5H42V20H24v8h11.3C33.7 32.7 29.2 36 24 36c-6.6 0-12-5.4-12-12s5.4-12 12-12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 12.9 4 4 12.9 4 24s8.9 20 20 20 20-8.9 20-20c0-1.3-.1-2.4-.4-3.5z" />
      <path fill="#FF3D00" d="M6.3 14.7l6.6 4.8C14.7 15.1 19 12 24 12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 16.3 4 9.7 8.3 6.3 14.7z" />
      <path fill="#4CAF50" d="M24 44c5.2 0 9.9-2 13.4-5.2l-6.2-5.2C29.2 35.1 26.7 36 24 36c-5.2 0-9.6-3.3-11.3-8l-6.5 5C9.5 39.6 16.2 44 24 44z" />
      <path fill="#1976D2" d="M43.6 20.5H42V20H24v8h11.3c-.8 2.2-2.2 4.2-4.1 5.6l6.2 5.2C37 39.2 44 34 44 24c0-1.3-.1-2.4-.4-3.5z" />
    </svg>
  )
}
