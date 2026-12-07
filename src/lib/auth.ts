import { Capacitor } from '@capacitor/core'
import type { Session } from '@supabase/supabase-js'
import { useEffect, useState } from 'react'
import { supabase } from './supabase'

const webClientId = import.meta.env.VITE_GOOGLE_WEB_CLIENT_ID as string | undefined
const native = Capacitor.isNativePlatform()

// Only needed on Android, so it's loaded on demand rather than in the startup bundle.
let initialized: Promise<typeof import('@capgo/capacitor-social-login').SocialLogin> | null = null
function init() {
  if (!initialized) {
    initialized = import('@capgo/capacitor-social-login').then(async ({ SocialLogin }) => {
      await SocialLogin.initialize({
        google: { webClientId, mode: 'online', skipAuthOnlyAuthorizationAfterSignIn: true },
      })
      return SocialLogin
    })
  }
  return initialized
}

export async function signInWithGoogle() {
  if (!native) {
    const { error } = await supabase.auth.signInWithOAuth({
      provider: 'google',
      options: { redirectTo: window.location.origin + window.location.pathname },
    })
    if (error) throw error
    return
  }
  if (!webClientId) throw new Error('Google sign-in is not configured')
  const SocialLogin = await init()
  const res = await SocialLogin.login({
    provider: 'google',
    options: { style: 'bottom', filterByAuthorizedAccounts: false, autoSelectEnabled: true },
  }).catch(() =>
    // Bottom sheet can fail on some devices/accounts — fall back to the standard picker.
    SocialLogin.login({ provider: 'google', options: { style: 'standard' } }),
  )
  const result = res.result as { idToken?: string | null; responseType?: string }
  if (!result?.idToken) throw new Error('Google did not return a sign-in token')
  const { error } = await supabase.auth.signInWithIdToken({ provider: 'google', token: result.idToken })
  if (error) throw error
}

export async function signOut() {
  if (native) {
    const SocialLogin = await init()
    await SocialLogin.logout({ provider: 'google' }).catch(() => {})
  }
  await supabase.auth.signOut()
}

export function useSession() {
  const [session, setSession] = useState<Session | null>(null)
  const [loading, setLoading] = useState(true)
  useEffect(() => {
    supabase.auth.getSession().then(({ data }) => {
      setSession(data.session)
      setLoading(false)
    })
    const { data } = supabase.auth.onAuthStateChange((_e, s) => {
      setSession(s)
      setLoading(false)
    })
    return () => data.subscription.unsubscribe()
  }, [])
  return { session, loading }
}
