import { createAvatar } from '@dicebear/core'
import { adventurer, bigSmile, funEmoji, lorelei, notionists, thumbs } from '@dicebear/collection'

export const AVATAR_STYLES = {
  notionists: { label: 'Sketch', style: notionists },
  adventurer: { label: 'Adventurer', style: adventurer },
  lorelei: { label: 'Lorelei', style: lorelei },
  bigSmile: { label: 'Smiley', style: bigSmile },
  funEmoji: { label: 'Emoji', style: funEmoji },
  thumbs: { label: 'Thumbs', style: thumbs },
} as const

export type AvatarStyle = keyof typeof AVATAR_STYLES

const BACKGROUNDS = ['ffd9c7', 'ffe9b8', 'e6deff', 'ddf3e4', 'e3ecf7', 'fbd5e5', 'f1e4d3']

const cache = new Map<string, string>()

export function avatarUri(style: string, seed: string) {
  const k = `${style}:${seed}`
  const hit = cache.get(k)
  if (hit) return hit
  const def = AVATAR_STYLES[style as AvatarStyle] ?? AVATAR_STYLES.notionists
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  const uri = createAvatar(def.style as any, {
    seed,
    backgroundColor: BACKGROUNDS,
    backgroundType: ['solid'],
    radius: 50,
  }).toDataUri()
  cache.set(k, uri)
  return uri
}

export const randomSeed = () => Math.random().toString(36).slice(2, 10)
