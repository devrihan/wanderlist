import { AnimatePresence, motion, useDragControls, type PanInfo } from 'framer-motion'
import { LITE } from '../lib/perf'
import type { ReactNode } from 'react'

export const spring = { type: 'spring', stiffness: 420, damping: 36, mass: 0.9 } as const
/** Short, decisive slide: fewer frames to drop than a settling spring. */
const slide = LITE ? ({ type: 'tween', duration: 0.26, ease: [0.32, 0.72, 0, 1] } as const) : spring

interface Props {
  open: boolean
  onClose: () => void
  children: ReactNode
  title?: ReactNode
}

export function Sheet({ open, onClose, children, title }: Props) {
  const controls = useDragControls()

  const onDragEnd = (_: unknown, info: PanInfo) => {
    if (info.offset.y > 110 || info.velocity.y > 600) onClose()
  }

  return (
    <AnimatePresence>
      {open && (
        <div className="fixed inset-0 z-50 flex items-end justify-center">
          <motion.div
            className="absolute inset-0"
            style={{ background: 'var(--scrim)' }}
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: LITE ? 0.2 : 0.25 }}
            onClick={onClose}
          />
          <motion.div
            role="dialog"
            aria-modal="true"
            className="relative flex max-h-[92dvh] w-full max-w-lg flex-col rounded-t-[32px] glass-sheet will-change-transform"
            initial={{ y: '100%' }}
            animate={{ y: 0 }}
            exit={{ y: '100%' }}
            transition={slide}
            drag="y"
            dragControls={controls}
            dragListener={false}
            dragConstraints={{ top: 0, bottom: 0 }}
            dragElastic={{ top: 0.02, bottom: 0.7 }}
            onDragEnd={onDragEnd}
          >
            <div
              className="flex shrink-0 cursor-grab touch-none flex-col items-center px-6 pt-3 pb-2 active:cursor-grabbing"
              onPointerDown={(e) => controls.start(e)}
            >
              <div className="h-1.5 w-11 rounded-full bg-ink/15" />
              {title && <div className="mt-4 w-full">{title}</div>}
            </div>
            <div className="no-scrollbar overflow-y-auto px-6 pb-safe">{children}</div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  )
}
