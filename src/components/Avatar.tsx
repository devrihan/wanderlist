import { useAvatar } from '../lib/avatar'
import type { Profile } from '../lib/types'

interface Props {
  profile?: Pick<Profile, 'avatar_style' | 'avatar_seed' | 'username'> | null
  size?: number
  ring?: boolean
  className?: string
}

export function Avatar({ profile, size = 36, ring, className = '' }: Props) {
  const src = useAvatar(profile?.avatar_style, profile?.avatar_seed)
  return (
    <span
      className={`inline-grid shrink-0 place-items-center overflow-hidden rounded-full bg-paper-2 ${ring ? 'ring-2 ring-white' : ''} ${className}`}
      style={{ width: size, height: size }}
    >
      {src ? (
        <img src={src} alt={profile?.username ? `@${profile.username}` : 'avatar'} className="size-full" draggable={false} />
      ) : profile ? null : (
        <span className="text-[45%] text-ink-3">?</span>
      )}
    </span>
  )
}

/** A bare avatar image that loads its style on demand. */
export function AvatarImg({ avatarStyle, seed, alt = '', className = '' }: { avatarStyle: string; seed: string; alt?: string; className?: string }) {
  const src = useAvatar(avatarStyle, seed)
  return src ? (
    <img src={src} alt={alt} className={className} draggable={false} />
  ) : (
    <span className={`block bg-paper-2 ${className}`} />
  )
}

export function AvatarStack({ profiles, size = 28, max = 3 }: { profiles: Profile[]; size?: number; max?: number }) {
  const shown = profiles.slice(0, max)
  const extra = profiles.length - shown.length
  return (
    <span className="flex items-center">
      {shown.map((p, i) => (
        <span key={p.id} style={{ marginLeft: i ? -size * 0.32 : 0, zIndex: max - i }} className="relative">
          <Avatar profile={p} size={size} ring />
        </span>
      ))}
      {extra > 0 && (
        <span
          style={{ width: size, height: size, marginLeft: -size * 0.32 }}
          className="relative grid place-items-center rounded-full bg-ink text-[11px] font-bold text-paper ring-2 ring-white"
        >
          +{extra}
        </span>
      )}
    </span>
  )
}

export const nameOf = (p?: Profile | null) => (p?.username ? `@${p.username}` : p?.display_name || p?.email || 'Someone')
export const shortName = (p?: Profile | null) => p?.username || p?.display_name?.split(' ')[0] || p?.email?.split('@')[0] || 'Someone'
