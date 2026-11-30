import { motion } from 'framer-motion'
import type { Profile } from '../lib/types'
import { ProfileEditor } from './ProfileEditor'

export function Onboarding({
  profile,
  onSave,
}: {
  profile: Profile
  onSave: (p: { username: string; avatar_style: string; avatar_seed: string }) => Promise<void>
}) {
  const first = profile.display_name?.split(' ')[0]
  return (
    <div className="mx-auto min-h-full max-w-lg px-6 pt-safe pb-safe">
      <motion.div initial={{ opacity: 0, y: 14 }} animate={{ opacity: 1, y: 0 }} className="mt-6 mb-6">
        <div className="text-[13px] font-bold tracking-[0.1em] text-accent uppercase">Welcome{first ? `, ${first}` : ''} 👋</div>
        <h1 className="mt-2 text-[36px] leading-[1.02] font-extrabold tracking-[-0.035em]">
          Make it
          <span className="font-serif text-[44px] font-normal tracking-normal text-accent italic"> yours</span>
        </h1>
        <p className="mt-2 text-[14.5px] text-ink-2">Pick a username and an avatar — buddies will see them next to your spots.</p>
      </motion.div>
      <motion.div initial={{ opacity: 0, y: 20 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.1 }}>
        <ProfileEditor profile={profile} cta="Let's go" onSave={onSave} />
      </motion.div>
    </div>
  )
}
