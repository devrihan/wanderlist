import { useEffect, useState } from 'react'

// Each style is ~50–400 KB of SVG data, so they're loaded on demand instead of
// shipping all of them in the startup bundle.
type StyleDef = Parameters<typeof import('@dicebear/core').createAvatar>[0]
const load = <T,>(p: Promise<T>, pick: (m: T) => unknown) => p.then((m) => pick(m) as StyleDef)

export const AVATAR_STYLES = {
  notionists: { label: 'Sketch', load: () => load(import('@dicebear/notionists'), (m) => m) },
  adventurer: { label: 'Adventurer', load: () => load(import('@dicebear/adventurer'), (m) => m) },
  lorelei: { label: 'Lorelei', load: () => load(import('@dicebear/lorelei'), (m) => m) },
  bigSmile: { label: 'Smiley', load: () => load(import('@dicebear/big-smile'), (m) => m) },
  funEmoji: { label: 'Emoji', load: () => load(import('@dicebear/fun-emoji'), (m) => m) },
  thumbs: { label: 'Thumbs', load: () => load(import('@dicebear/thumbs'), (m) => m) },
} as const

export type AvatarStyle = keyof typeof AVATAR_STYLES

const BACKGROUNDS = ['ffd9c7', 'ffe9b8', 'e6deff', 'ddf3e4', 'e3ecf7', 'fbd5e5', 'f1e4d3']

const cache = new Map<string, string>()
const pending = new Map<string, Promise<string>>()
const CACHE_KEY = 'avatar-cache:v1'

// Persist rendered avatars so the next launch shows them instantly, without loading any style.
try {
  const saved = JSON.parse(localStorage.getItem(CACHE_KEY) ?? '{}') as Record<string, string>
  for (const [k, v] of Object.entries(saved)) cache.set(k, v)
} catch {
  /* ignore */
}
let persistTimer: ReturnType<typeof setTimeout> | undefined
const persist = () => {
  clearTimeout(persistTimer)
  persistTimer = setTimeout(() => {
    try {
      localStorage.setItem(CACHE_KEY, JSON.stringify(Object.fromEntries([...cache].slice(-40))))
    } catch {
      /* quota — not important */
    }
  }, 1000)
}

const keyOf = (style: string, seed: string) => `${style}:${seed}`

/** Synchronous lookup: the data URI if already rendered, otherwise undefined. */
export const cachedAvatar = (style: string, seed: string) => cache.get(keyOf(style, seed))

export function avatarUri(style: string, seed: string): Promise<string> {
  const k = keyOf(style, seed)
  const hit = cache.get(k)
  if (hit) return Promise.resolve(hit)
  let p = pending.get(k)
  if (!p) {
    const def = AVATAR_STYLES[style as AvatarStyle] ?? AVATAR_STYLES.notionists
    p = Promise.all([import('@dicebear/core'), def.load()]).then(([{ createAvatar }, s]) => {
      const uri = createAvatar(s, { seed, backgroundColor: BACKGROUNDS, backgroundType: ['solid'], radius: 50 }).toDataUri()
      cache.set(k, uri)
      pending.delete(k)
      persist()
      return uri
    })
    pending.set(k, p)
  }
  return p
}

export function useAvatar(style?: string, seed?: string) {
  const [uri, setUri] = useState(() => (style && seed ? cachedAvatar(style, seed) : undefined))
  useEffect(() => {
    if (!style || !seed) return setUri(undefined)
    const hit = cachedAvatar(style, seed)
    if (hit) return setUri(hit)
    let alive = true
    avatarUri(style, seed).then((u) => alive && setUri(u), () => {})
    return () => {
      alive = false
    }
  }, [style, seed])
  return uri
}

export const randomSeed = () => Math.random().toString(36).slice(2, 10)
