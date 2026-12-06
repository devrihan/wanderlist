import { useCallback, useEffect, useState } from 'react'
import { loadObject, save } from './storage'

// Private mode: hides the real list, buddies and profile behind a blank-looking
// app. State lives only on this device; the PIN is stored salted + hashed.

const KEY = 'privacy'

interface Stored {
  on: boolean
  pinHash: string | null
  salt: string | null
}

const EMPTY: Stored = { on: false, pinHash: null, salt: null }

async function hash(pin: string, salt: string) {
  const data = new TextEncoder().encode(`${salt}:${pin}`)
  const buf = await crypto.subtle.digest('SHA-256', data)
  return Array.from(new Uint8Array(buf), (b) => b.toString(16).padStart(2, '0')).join('')
}

const newSalt = () => Array.from(crypto.getRandomValues(new Uint8Array(16)), (b) => b.toString(16).padStart(2, '0')).join('')

export function usePrivacy() {
  const [state, setState] = useState<Stored>(EMPTY)
  const [ready, setReady] = useState(false)

  useEffect(() => {
    loadObject<Stored>(KEY, EMPTY).then((s) => {
      // Never stay locked without a PIN to unlock with.
      setState(s.pinHash ? s : { ...s, on: false })
      setReady(true)
    })
  }, [])

  const commit = useCallback((next: Stored) => {
    setState(next)
    save(KEY, next)
  }, [])

  /** Set (or replace) the PIN. Optionally turn private mode on at the same time. */
  const setPin = useCallback(
    async (pin: string, turnOn = false) => {
      const salt = newSalt()
      const pinHash = await hash(pin, salt)
      setState((s) => {
        const next = { on: turnOn || s.on, pinHash, salt }
        save(KEY, next)
        return next
      })
    },
    [],
  )

  const removePin = useCallback(() => commit(EMPTY), [commit])

  const enable = useCallback(() => {
    setState((s) => {
      if (!s.pinHash) return s
      const next = { ...s, on: true }
      save(KEY, next)
      return next
    })
  }, [])

  /** Returns true and turns private mode off when the PIN matches. */
  const unlock = useCallback(
    async (pin: string) => {
      if (!state.pinHash || !state.salt) return false
      if ((await hash(pin, state.salt)) !== state.pinHash) return false
      commit({ ...state, on: false })
      return true
    },
    [state, commit],
  )

  return { ready, on: state.on, hasPin: !!state.pinHash, setPin, removePin, enable, unlock }
}
