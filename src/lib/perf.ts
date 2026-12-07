import { Capacitor } from '@capacitor/core'

/**
 * Lighter rendering for the Android app (WebView on a phone GPU), or anywhere with reduced
 * motion, or `?lite` on the web to preview it: no live blur, no looping decoration, no
 * per-card entrance animations. Looks the same at rest; costs far less while moving.
 */
export const LITE =
  Capacitor.getPlatform() === 'android' ||
  (typeof matchMedia === 'function' && matchMedia('(prefers-reduced-motion: reduce)').matches) ||
  (typeof location !== 'undefined' && new URLSearchParams(location.search).has('lite'))

if (LITE && typeof document !== 'undefined') document.documentElement.classList.add('lite')
