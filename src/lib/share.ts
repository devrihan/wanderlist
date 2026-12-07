import { Capacitor, registerPlugin, type PluginListenerHandle } from '@capacitor/core'
import { useEffect, useRef } from 'react'

interface SharePlugin {
  takePending(): Promise<{ text?: string | null }>
  addListener(event: 'shared', cb: (d: { text: string }) => void): Promise<PluginListenerHandle>
}

/** Native side: android/app/src/main/java/com/devrihan/wanderlist/SharePlugin.java */
const Share = registerPlugin<SharePlugin>('ShareTarget')

/** Calls `onText` with text shared to Wanderlist from another app, both on launch and while open. */
export function useSharedText(onText: (text: string) => void) {
  const cb = useRef(onText)
  useEffect(() => {
    cb.current = onText
  })
  useEffect(() => {
    if (!Capacitor.isNativePlatform()) return
    const sub = Share.addListener('shared', (d) => d.text && cb.current(d.text))
    Share.takePending()
      .then((r) => r.text && cb.current(r.text))
      .catch(() => {})
    return () => {
      sub.then((h) => h.remove())
    }
  }, [])
}
