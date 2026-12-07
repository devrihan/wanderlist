import { AnimatePresence, motion } from 'framer-motion'

export interface ToastData {
  id: number
  message: string
  action?: { label: string; run: () => void }
}

export function Toast({ toast, onDismiss }: { toast: ToastData | null; onDismiss: () => void }) {
  return (
    <div className="pointer-events-none fixed inset-x-0 z-[45] flex justify-center px-5" style={{ bottom: 'calc(var(--sab) + 92px)' }}>
      <AnimatePresence mode="wait">
        {toast && (
          <motion.div
            key={toast.id}
            initial={{ y: 30, opacity: 0, scale: 0.9 }}
            animate={{ y: 0, opacity: 1, scale: 1 }}
            exit={{ y: 20, opacity: 0, scale: 0.95 }}
            transition={{ type: 'spring', stiffness: 450, damping: 32 }}
            className="pointer-events-auto flex max-w-sm items-center gap-3 glass-strong rounded-2xl py-2.5 pr-2.5 pl-4 text-[14px] font-semibold text-ink"
          >
            <span className="truncate">{toast.message}</span>
            {toast.action && (
              <button
                onClick={() => {
                  toast.action!.run()
                  onDismiss()
                }}
                className="shrink-0 rounded-xl bg-accent/15 px-3 py-1.5 text-[13px] font-bold text-accent-ink"
              >
                {toast.action.label}
              </button>
            )}
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}
