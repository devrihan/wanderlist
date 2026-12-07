import { Capacitor, SystemBars, SystemBarsStyle } from '@capacitor/core'
import { useCallback, useEffect, useState } from 'react'

export type ThemePref = 'light' | 'dark' | 'system'

const KEY = 'wanderlist:theme'
const media = typeof matchMedia === 'function' ? matchMedia('(prefers-color-scheme: dark)') : null

export function readTheme(): ThemePref {
  try {
    const v = localStorage.getItem(KEY)
    return v === 'dark' || v === 'light' || v === 'system' ? v : 'light'
  } catch {
    return 'light'
  }
}

export function applyTheme(pref: ThemePref) {
  const dark = pref === 'dark' || (pref === 'system' && !!media?.matches)
  const root = document.documentElement
  root.classList.toggle('dark', dark)
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', dark ? '#09090f' : '#f6f1ea')
  if (Capacitor.isNativePlatform()) {
    // DARK = light icons on a dark background.
    SystemBars.setStyle({ style: dark ? SystemBarsStyle.Dark : SystemBarsStyle.Light }).catch(() => {})
  }
  return dark
}

export function useTheme() {
  const [pref, setPref] = useState<ThemePref>(readTheme)

  useEffect(() => {
    applyTheme(pref)
    if (pref !== 'system' || !media) return
    const on = () => applyTheme('system')
    media.addEventListener('change', on)
    return () => media.removeEventListener('change', on)
  }, [pref])

  const set = useCallback((p: ThemePref) => {
    try {
      localStorage.setItem(KEY, p)
    } catch {
      /* ignore */
    }
    setPref(p)
  }, [])

  return { pref, set }
}
