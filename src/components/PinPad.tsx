import { AnimatePresence, motion, useAnimationControls } from 'framer-motion'
import { Delete } from 'lucide-react'
import { useEffect, useState } from 'react'
import { success, tap, thud } from '../lib/haptics'
import { spring } from './Sheet'

const LENGTH = 4

export type PinMode = 'set' | 'unlock'

interface Props {
  open: boolean
  mode: PinMode
  onClose: () => void
  /** 'set': called once the PIN is entered twice and matches. */
  onSet?: (pin: string) => void
  /** 'unlock': resolve true if the PIN was right. A wrong PIN shakes and closes. */
  onUnlock?: (pin: string) => Promise<boolean>
}

export function PinPad({ open, mode, onClose, onSet, onUnlock }: Props) {
  const [pin, setPin] = useState('')
  const [first, setFirst] = useState<string | null>(null)
  const [mismatch, setMismatch] = useState(false)
  const [busy, setBusy] = useState(false)
  const shake = useAnimationControls()

  useEffect(() => {
    if (!open) {
      setPin('')
      setFirst(null)
      setMismatch(false)
      setBusy(false)
    }
  }, [open])

  const wrong = async () => {
    thud()
    await shake.start({ x: [0, -14, 12, -9, 6, -3, 0], transition: { duration: 0.42 } })
  }

  const complete = async (value: string) => {
    if (mode === 'unlock') {
      setBusy(true)
      const ok = await onUnlock?.(value)
      if (ok) {
        success()
        onClose()
        return
      }
      await wrong()
      onClose()
      return
    }
    if (first === null) {
      setFirst(value)
      setPin('')
      setMismatch(false)
      return
    }
    if (value === first) {
      success()
      onSet?.(value)
      onClose()
      return
    }
    await wrong()
    setFirst(null)
    setPin('')
    setMismatch(true)
  }

  const press = (d: string) => {
    if (busy || pin.length >= LENGTH) return
    tap()
    const next = pin + d
    setPin(next)
    if (next.length === LENGTH) setTimeout(() => complete(next), 120)
  }
  const back = () => {
    if (busy || !pin) return
    tap()
    setPin((p) => p.slice(0, -1))
  }

  const heading =
    mode === 'unlock' ? null : mismatch ? "PINs didn't match — try again" : first === null ? 'Choose a 4-digit PIN' : 'Enter it once more'

  return (
    <AnimatePresence>
      {open && (
        <div className="fixed inset-0 z-[60] flex items-end justify-center">
          <motion.div
            className="absolute inset-0 bg-ink/40"
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={busy ? undefined : onClose}
          />
          <motion.div
            className="relative w-full max-w-lg rounded-t-[32px] bg-paper px-8 pt-6 pb-safe shadow-2xl"
            initial={{ y: '100%' }}
            animate={{ y: 0 }}
            exit={{ y: '100%' }}
            transition={spring}
          >
            {heading && (
              <div className="text-center">
                <div className={`text-[16px] font-bold ${mismatch ? 'text-accent' : ''}`}>{heading}</div>
                {first === null && !mismatch && (
                  <div className="mt-1 text-[13px] text-ink-2">You'll need it to bring your list back</div>
                )}
              </div>
            )}
            <motion.div animate={shake} className={`flex justify-center gap-4 ${heading ? 'mt-5' : 'mt-2'}`}>
              {Array.from({ length: LENGTH }, (_, i) => (
                <motion.span
                  key={i}
                  animate={{ scale: i < pin.length ? 1 : 0.7 }}
                  className={`size-3.5 rounded-full ${i < pin.length ? 'bg-ink' : 'bg-ink/15'}`}
                />
              ))}
            </motion.div>
            <div className="mx-auto mt-6 mb-4 grid max-w-[300px] grid-cols-3 gap-3">
              {['1', '2', '3', '4', '5', '6', '7', '8', '9'].map((d) => (
                <Key key={d} onClick={() => press(d)}>
                  {d}
                </Key>
              ))}
              <span />
              <Key onClick={() => press('0')}>0</Key>
              <Key onClick={back} label="Delete" subtle>
                <Delete className="size-6" />
              </Key>
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  )
}

function Key({ children, onClick, label, subtle }: { children: React.ReactNode; onClick: () => void; label?: string; subtle?: boolean }) {
  return (
    <motion.button
      whileTap={{ scale: 0.9 }}
      onClick={onClick}
      aria-label={label}
      className={`grid h-16 place-items-center rounded-2xl text-[24px] font-bold ${subtle ? 'text-ink-2' : 'bg-surface card-shadow'}`}
    >
      {children}
    </motion.button>
  )
}
