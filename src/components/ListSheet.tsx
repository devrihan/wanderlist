import { motion } from 'framer-motion'
import { Check, Trash2 } from 'lucide-react'
import { useEffect, useState } from 'react'
import { tap, thud } from '../lib/haptics'
import { Sheet } from './Sheet'

interface Props {
  /** The collection being edited; null = closed. */
  name: string | null
  count: number
  taken: string[]
  onClose: () => void
  onRename: (from: string, to: string) => void
  onDelete: (name: string) => void
}

export function ListSheet({ name, count, taken, onClose, onRename, onDelete }: Props) {
  const [last, setLast] = useState(name)
  if (name && name !== last) setLast(name)
  const shown = name ?? last ?? ''
  const [value, setValue] = useState(shown)
  const [confirm, setConfirm] = useState(false)
  useEffect(() => {
    if (name) {
      setValue(name)
      setConfirm(false)
    }
  }, [name])

  const next = value.trim().replace(/\s+/g, ' ').slice(0, 32)
  const clash = next.toLowerCase() !== shown.toLowerCase() && taken.some((t) => t.toLowerCase() === next.toLowerCase())

  return (
    <Sheet
      open={!!name}
      onClose={onClose}
      title={
        <h2 className="text-[26px] font-bold tracking-tight">
          Edit <span className="font-serif text-[30px] font-normal text-accent italic">list</span>
        </h2>
      }
    >
      <form
        className="flex flex-col gap-4 pt-2 pb-2"
        onSubmit={(e) => {
          e.preventDefault()
          if (!next || clash) return
          if (next !== shown) onRename(shown, next)
          onClose()
        }}
      >
        <div>
          <input value={value} onChange={(e) => setValue(e.target.value)} maxLength={32} className="field text-[17px] font-semibold" />
          <p className={`mt-1.5 px-1 text-[12.5px] ${clash ? 'text-red-600' : 'text-ink-3'}`}>
            {clash ? 'You already have a list with that name' : `${count} spot${count === 1 ? '' : 's'} · buddies see your lists too`}
          </p>
        </div>
        <motion.button
          type="submit"
          whileTap={{ scale: 0.97 }}
          disabled={!next || clash}
          className="flex h-14 items-center justify-center gap-2 rounded-2xl bg-ink text-[16px] font-bold text-paper disabled:opacity-50"
        >
          <Check className="size-5" strokeWidth={2.6} />
          Save
        </motion.button>
        <motion.button
          type="button"
          whileTap={{ scale: 0.97 }}
          onClick={() => {
            if (!confirm) {
              tap()
              return setConfirm(true)
            }
            thud()
            onDelete(shown)
            onClose()
          }}
          className="flex h-12 items-center justify-center gap-2 rounded-2xl bg-red-50 text-sm font-semibold text-red-600 dark:bg-red-500/10"
        >
          <Trash2 className="size-4" />
          {confirm ? 'Tap again to delete (spots stay on your list)' : 'Delete list'}
        </motion.button>
      </form>
    </Sheet>
  )
}
