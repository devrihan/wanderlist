import { Capacitor } from '@capacitor/core'
import { Share } from '@capacitor/share'
import { AnimatePresence, motion } from 'framer-motion'
import { ArrowLeft, Check, Loader2, LogOut, Mail, Pencil, Send, Share2, UserMinus, X } from 'lucide-react'
import { useEffect, useState } from 'react'
import { success, tap } from '../lib/haptics'
import type { Buddy, Invite } from '../lib/store'
import type { Profile } from '../lib/types'
import { Avatar, nameOf, shortName } from './Avatar'
import { ProfileEditor } from './ProfileEditor'
import { Sheet } from './Sheet'

const APP_LINK = 'https://github.com/devrihan/wanderlist/releases/latest'

interface Props {
  open: boolean
  onClose: () => void
  me: Profile
  buddies: Buddy[]
  incoming: Invite[]
  outgoing: Invite[]
  onInvite: (email: string) => Promise<'invited' | 'accepted'>
  onRespond: (rowId: string, accept: boolean) => void
  onRemove: (rowId: string) => void
  onSaveProfile: (p: { username: string; avatar_style: string; avatar_seed: string }) => Promise<void>
  onSignOut: () => void
  toast: (msg: string) => void
}

export async function shareInvite(email: string, me: Profile) {
  const text = `I added you as my Wanderlist buddy 🗺️ — let's plan weekends together! Get the app: ${APP_LINK} and sign in with Google using ${email}. I'm @${me.username}.`
  try {
    if (Capacitor.isNativePlatform()) await Share.share({ title: 'Join me on Wanderlist', text, dialogTitle: 'Send invite' })
    else if (navigator.share) await navigator.share({ title: 'Join me on Wanderlist', text })
    else await navigator.clipboard.writeText(text)
  } catch {
    /* user closed the share sheet */
  }
}

export function BuddiesSheet(p: Props) {
  const [mode, setMode] = useState<'main' | 'edit'>('main')
  const [email, setEmail] = useState('')
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState<string | null>(null)
  const [confirmRemove, setConfirmRemove] = useState<string | null>(null)

  useEffect(() => {
    if (!p.open) {
      setMode('main')
      setErr(null)
      setConfirmRemove(null)
    }
  }, [p.open])

  const invite = async (e: React.FormEvent) => {
    e.preventDefault()
    const v = email.trim().toLowerCase()
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(v)) return setErr('Enter a valid email')
    setBusy(true)
    setErr(null)
    try {
      const res = await p.onInvite(v)
      success()
      setEmail('')
      if (res === 'accepted') p.toast("They'd already invited you — you're buddies now 🎉")
      else {
        p.toast('Invite sent ✉️')
        shareInvite(v, p.me)
      }
    } catch (e) {
      setErr(e instanceof Error ? e.message : 'Could not send invite')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Sheet
      open={p.open}
      onClose={p.onClose}
      title={
        <div className="flex items-center gap-2">
          {mode === 'edit' && (
            <motion.button
              initial={{ opacity: 0, x: 8 }}
              animate={{ opacity: 1, x: 0 }}
              whileTap={{ scale: 0.9 }}
              onClick={() => setMode('main')}
              className="-ml-2 grid size-9 place-items-center rounded-full text-ink-2"
              aria-label="Back"
            >
              <ArrowLeft className="size-5" />
            </motion.button>
          )}
          <h2 className="text-[26px] font-bold tracking-tight">
            {mode === 'edit' ? (
              <>
                Your <span className="font-serif text-[30px] font-normal text-accent italic">look</span>
              </>
            ) : (
              <>
                Your <span className="font-serif text-[30px] font-normal text-accent italic">buddies</span>
              </>
            )}
          </h2>
        </div>
      }
    >
      <AnimatePresence mode="wait" initial={false}>
        {mode === 'edit' ? (
          <motion.div key="edit" initial={{ opacity: 0, x: 30 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: 30 }} className="pt-2 pb-2">
            <ProfileEditor
              profile={p.me}
              cta="Save"
              onSave={async (x) => {
                await p.onSaveProfile(x)
                setMode('main')
                p.toast('Profile updated')
              }}
            />
          </motion.div>
        ) : (
          <motion.div key="main" initial={{ opacity: 0, x: -30 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: -30 }} className="flex flex-col gap-5 pt-2 pb-2">
            {/* me */}
            <motion.button
              whileTap={{ scale: 0.98 }}
              onClick={() => {
                tap()
                setMode('edit')
              }}
              className="flex items-center gap-3.5 rounded-[24px] bg-white p-4 text-left card-shadow"
            >
              <Avatar profile={p.me} size={56} />
              <div className="min-w-0 flex-1">
                <div className="truncate text-[17px] font-bold tracking-tight">@{p.me.username}</div>
                <div className="truncate text-[13px] text-ink-3">{p.me.email}</div>
              </div>
              <span className="grid size-9 place-items-center rounded-full bg-paper-2 text-ink-2">
                <Pencil className="size-4" />
              </span>
            </motion.button>

            {/* incoming */}
            {p.incoming.length > 0 && (
              <Section title="Invites for you">
                {p.incoming.map((inv) => (
                  <InviteRow key={inv.rowId} invite={inv} onRespond={p.onRespond} />
                ))}
              </Section>
            )}

            {/* add */}
            <Section title="Add a buddy">
              <form onSubmit={invite} className="flex flex-col gap-2">
                <div className="flex gap-2">
                  <div className="relative flex-1">
                    <Mail className="pointer-events-none absolute top-1/2 left-4 size-[18px] -translate-y-1/2 text-ink-3" />
                    <input
                      type="email"
                      inputMode="email"
                      autoCapitalize="none"
                      value={email}
                      onChange={(e) => {
                        setEmail(e.target.value)
                        setErr(null)
                      }}
                      placeholder="Their Google email"
                      className="field h-12 py-0 pl-11"
                    />
                  </div>
                  <motion.button
                    whileTap={{ scale: 0.9 }}
                    disabled={busy || !email.trim()}
                    className="grid size-12 shrink-0 place-items-center rounded-2xl bg-accent text-white shadow-lg shadow-accent/30 disabled:opacity-50"
                    aria-label="Send invite"
                  >
                    {busy ? <Loader2 className="size-5 animate-spin" /> : <Send className="size-5" />}
                  </motion.button>
                </div>
                <p className={`px-1 text-[12.5px] ${err ? 'text-red-600' : 'text-ink-3'}`}>
                  {err ?? 'They sign in with this email, accept your invite, and you both see and edit each other’s spots.'}
                </p>
              </form>
            </Section>

            {/* outgoing */}
            {p.outgoing.length > 0 && (
              <Section title="Waiting for them">
                <AnimatePresence initial={false}>
                  {p.outgoing.map((inv) => (
                    <motion.div
                      key={inv.rowId}
                      layout
                      initial={{ opacity: 0, y: 8 }}
                      animate={{ opacity: 1, y: 0 }}
                      exit={{ opacity: 0, x: -40 }}
                      className="flex items-center gap-3 rounded-[20px] bg-white p-3 card-shadow"
                    >
                      {inv.profile ? (
                        <Avatar profile={inv.profile} size={40} />
                      ) : (
                        <span className="grid size-10 place-items-center rounded-full bg-paper-2 text-ink-3">
                          <Mail className="size-[18px]" />
                        </span>
                      )}
                      <div className="min-w-0 flex-1">
                        <div className="truncate text-[14.5px] font-bold">{inv.profile?.username ? `@${inv.profile.username}` : inv.email}</div>
                        <div className="flex items-center gap-1.5 text-[12px] text-ink-3">
                          <motion.span
                            className="size-1.5 rounded-full bg-amber-400"
                            animate={{ opacity: [1, 0.3, 1] }}
                            transition={{ duration: 1.6, repeat: Infinity }}
                          />
                          {inv.profile ? 'Hasn’t accepted yet' : 'Hasn’t joined yet'}
                        </div>
                      </div>
                      <IconBtn label="Share invite" onClick={() => shareInvite(inv.email, p.me)}>
                        <Share2 className="size-4" />
                      </IconBtn>
                      <IconBtn label="Cancel invite" onClick={() => p.onRemove(inv.rowId)}>
                        <X className="size-4" />
                      </IconBtn>
                    </motion.div>
                  ))}
                </AnimatePresence>
              </Section>
            )}

            {/* buddies */}
            <Section title={`Buddies${p.buddies.length ? ` · ${p.buddies.length}` : ''}`}>
              {p.buddies.length === 0 ? (
                <div className="rounded-[20px] border-2 border-dashed border-line px-4 py-6 text-center text-[13.5px] text-ink-2">
                  No buddies yet. Invite someone you go out with 👯
                </div>
              ) : (
                <AnimatePresence initial={false}>
                  {p.buddies.map((b) => (
                    <motion.div
                      key={b.rowId}
                      layout
                      initial={{ opacity: 0, y: 8 }}
                      animate={{ opacity: 1, y: 0 }}
                      exit={{ opacity: 0, x: -40 }}
                      className="flex items-center gap-3 rounded-[20px] bg-white p-3 card-shadow"
                    >
                      <Avatar profile={b.profile} size={44} />
                      <div className="min-w-0 flex-1">
                        <div className="truncate text-[15px] font-bold">{nameOf(b.profile)}</div>
                        <div className="truncate text-[12px] text-ink-3">{b.profile.display_name ?? b.profile.email}</div>
                      </div>
                      <AnimatePresence mode="wait" initial={false}>
                        {confirmRemove === b.rowId ? (
                          <motion.div key="c" initial={{ opacity: 0, scale: 0.9 }} animate={{ opacity: 1, scale: 1 }} exit={{ opacity: 0 }} className="flex gap-1.5">
                            <button onClick={() => setConfirmRemove(null)} className="rounded-xl bg-paper-2 px-3 py-2 text-[12.5px] font-bold text-ink-2">
                              Keep
                            </button>
                            <button
                              onClick={() => {
                                p.onRemove(b.rowId)
                                setConfirmRemove(null)
                                p.toast(`Removed ${shortName(b.profile)}`)
                              }}
                              className="rounded-xl bg-red-50 px-3 py-2 text-[12.5px] font-bold text-red-600"
                            >
                              Remove
                            </button>
                          </motion.div>
                        ) : (
                          <motion.div key="r" initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}>
                            <IconBtn label="Remove buddy" onClick={() => setConfirmRemove(b.rowId)}>
                              <UserMinus className="size-4" />
                            </IconBtn>
                          </motion.div>
                        )}
                      </AnimatePresence>
                    </motion.div>
                  ))}
                </AnimatePresence>
              )}
            </Section>

            <button
              onClick={p.onSignOut}
              className="mt-1 flex h-12 items-center justify-center gap-2 rounded-2xl text-[14px] font-bold text-ink-3"
            >
              <LogOut className="size-4" />
              Sign out
            </button>
          </motion.div>
        )}
      </AnimatePresence>
    </Sheet>
  )
}

export function InviteRow({ invite, onRespond }: { invite: Invite; onRespond: (id: string, accept: boolean) => void }) {
  return (
    <motion.div
      layout
      initial={{ opacity: 0, scale: 0.96 }}
      animate={{ opacity: 1, scale: 1 }}
      exit={{ opacity: 0, scale: 0.9 }}
      className="flex items-center gap-3 rounded-[20px] bg-white p-3 card-shadow"
    >
      <Avatar profile={invite.profile} size={44} />
      <div className="min-w-0 flex-1">
        <div className="truncate text-[14.5px] font-bold">{nameOf(invite.profile)}</div>
        <div className="text-[12px] text-ink-2">wants to be your buddy</div>
      </div>
      <motion.button
        whileTap={{ scale: 0.88 }}
        onClick={() => onRespond(invite.rowId, false)}
        aria-label="Decline"
        className="grid size-10 place-items-center rounded-xl bg-paper-2 text-ink-2"
      >
        <X className="size-[18px]" />
      </motion.button>
      <motion.button
        whileTap={{ scale: 0.88 }}
        onClick={() => {
          success()
          onRespond(invite.rowId, true)
        }}
        className="flex h-10 items-center gap-1.5 rounded-xl bg-accent px-3.5 text-[13px] font-bold text-white shadow-md shadow-accent/30"
      >
        <Check className="size-4" strokeWidth={3} />
        Accept
      </motion.button>
    </motion.div>
  )
}

function Section({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <div>
      <div className="mb-2 px-1 text-[12px] font-bold tracking-[0.08em] text-ink-3 uppercase">{title}</div>
      <div className="flex flex-col gap-2">{children}</div>
    </div>
  )
}

function IconBtn({ label, onClick, children }: { label: string; onClick: () => void; children: React.ReactNode }) {
  return (
    <motion.button
      whileTap={{ scale: 0.88 }}
      onClick={() => {
        tap()
        onClick()
      }}
      aria-label={label}
      className="grid size-9 place-items-center rounded-xl bg-paper-2 text-ink-2"
    >
      {children}
    </motion.button>
  )
}
