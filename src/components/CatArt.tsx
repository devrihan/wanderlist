import { useId, type ReactNode } from 'react'
import type { CategoryId } from '../lib/types'

export type ArtName = CategoryId | 'map' | 'flag' | 'camera' | 'search' | 'offline'

/**
 * Small glossy illustrations used instead of emoji. Each is drawn on a 48×48 grid
 * with its own gradients and a soft top-left highlight, so they sit well on glass.
 */
export function CatArt({ name, size = 28, className = '' }: { name: ArtName; size?: number; className?: string }) {
  const uid = useId().replace(/:/g, '')
  const g = (k: string) => `${uid}-${k}`
  const url = (k: string) => `url(#${g(k)})`
  const lin = (k: string, a: string, b: string, x2 = 0, y2 = 1) => (
    <linearGradient id={g(k)} x1="0" y1="0" x2={x2} y2={y2}>
      <stop offset="0" stopColor={a} />
      <stop offset="1" stopColor={b} />
    </linearGradient>
  )
  const gloss = (
    <linearGradient id={g('gloss')} x1="0" y1="0" x2="0" y2="1">
      <stop offset="0" stopColor="#fff" stopOpacity="0.75" />
      <stop offset="1" stopColor="#fff" stopOpacity="0" />
    </linearGradient>
  )

  let defs: ReactNode = null
  let body: ReactNode = null

  switch (name) {
    case 'cafe':
      defs = (
        <>
          {lin('cup', '#f7e7d4', '#d9b48c')}
          {lin('coffee', '#8a5a2b', '#4a2c12')}
          {lin('saucer', '#fff6ec', '#e3c9aa')}
        </>
      )
      body = (
        <>
          <path d="M18 9c-2 2.5 2 4 0 7M24 7c-2 3 2 4.5 0 8M30 9c-2 2.5 2 4 0 7" fill="none" stroke="#c9a37e" strokeWidth="2" strokeLinecap="round" opacity="0.8" />
          <ellipse cx="24" cy="39" rx="17" ry="4.5" fill={url('saucer')} />
          <path d="M35 23h2.5a5 5 0 0 1 0 10H34" fill="none" stroke="#d9b48c" strokeWidth="3" />
          <path d="M11 20h26l-2.2 13.5A6 6 0 0 1 28.9 38h-9.8a6 6 0 0 1-5.9-4.5z" fill={url('cup')} />
          <ellipse cx="24" cy="20.5" rx="13" ry="3.2" fill={url('coffee')} />
          <path d="M14 22h9l-1.5 12h-4.2a3 3 0 0 1-2.9-2.3z" fill={url('gloss')} opacity="0.55" />
        </>
      )
      break
    case 'place':
      defs = (
        <>
          {lin('pin', '#ff8ab3', '#d6246a', 0.4, 1)}
          <radialGradient id={g('shadow')}>
            <stop offset="0" stopColor="#000" stopOpacity="0.25" />
            <stop offset="1" stopColor="#000" stopOpacity="0" />
          </radialGradient>
        </>
      )
      body = (
        <>
          <ellipse cx="24" cy="42" rx="9" ry="2.6" fill={url('shadow')} />
          <path d="M24 42s-13-12.6-13-22.5a13 13 0 0 1 26 0C37 29.4 24 42 24 42z" fill={url('pin')} />
          <circle cx="24" cy="19.5" r="5.2" fill="#fff" />
          <path d="M14.5 16a10 10 0 0 1 8-8" fill="none" stroke="#fff" strokeOpacity="0.7" strokeWidth="2.4" strokeLinecap="round" />
        </>
      )
      break
    case 'food':
      defs = (
        <>
          {lin('bowl', '#ffb347', '#e0631a')}
          {lin('soup', '#ffe39a', '#f4b94a')}
        </>
      )
      body = (
        <>
          <path d="M29 6l8 14M33 5l6 15" stroke="#8a5a2b" strokeWidth="2.2" strokeLinecap="round" />
          <ellipse cx="24" cy="22" rx="17" ry="4" fill={url('soup')} />
          <path d="M14 21.5c3-2 5 1 8-1s5 1 8-1 4 1 5 0" fill="none" stroke="#fff6d6" strokeWidth="1.8" strokeLinecap="round" />
          <circle cx="30" cy="20.5" r="3" fill="#fff" />
          <circle cx="30" cy="20.5" r="1.5" fill="#ffb627" />
          <path d="M7 22h34a17 15 0 0 1-34 0z" fill={url('bowl')} />
          <path d="M18 40h12l-1.5 3h-9z" fill="#c24d12" />
          <path d="M10 24h10a12 11 0 0 0 6 9.5A15 14 0 0 1 10 24z" fill={url('gloss')} opacity="0.5" />
        </>
      )
      break
    case 'activity':
      defs = (
        <>
          {lin('pal', '#f4e9ff', '#c9b2f5')}
          {lin('brush', '#a78bfa', '#6d28d9')}
        </>
      )
      body = (
        <>
          <path d="M24 7C13 7 6 14.5 6 23.5S13 41 22 41c3.5 0 4-2.5 3-4.5s-.5-4.5 3-4.5h4c5.5 0 10-3.5 10-9.5C42 14 34 7 24 7z" fill={url('pal')} />
          <circle cx="16" cy="18" r="3.3" fill="#ff4f8b" />
          <circle cx="25" cy="14" r="3.3" fill="#ffb627" />
          <circle cx="33.5" cy="19.5" r="3.3" fill="#22c55e" />
          <circle cx="14" cy="28" r="3.3" fill="#3b82f6" />
          <circle cx="31" cy="27" r="2.6" fill="#f6f1ea" />
          <path d="M9 17a15 13 0 0 1 10-8" fill="none" stroke="#fff" strokeOpacity="0.8" strokeWidth="2" strokeLinecap="round" />
          <path d="M40 30L28.5 41.5" stroke={url('brush')} strokeWidth="3.4" strokeLinecap="round" />
          <path d="M28.5 41.5c-1.5 1.5-4 1.8-5 .8s.5-3 2-4z" fill="#ff4f8b" />
        </>
      )
      break
    case 'nature':
      defs = (
        <>
          {lin('back', '#86efac', '#16a34a')}
          {lin('front', '#4ade80', '#15803d')}
          {lin('sun', '#ffe08a', '#ffb020')}
        </>
      )
      body = (
        <>
          <circle cx="34" cy="13" r="6" fill={url('sun')} />
          <path d="M4 40l13-21 8 12 5-6 14 15z" fill={url('back')} />
          <path d="M17 19l-4.5 7.3 3-1.5 2 2 2.5-2.3z" fill="#fff" opacity="0.9" />
          <path d="M14 40l12-14 12 14z" fill={url('front')} />
          <path d="M6 40h36" stroke="#15803d" strokeWidth="2" strokeLinecap="round" />
        </>
      )
      break
    case 'other':
      defs = lin('star', '#93c5fd', '#4f46e5', 1, 1)
      body = (
        <>
          <path d="M22 6c1.2 8.5 4.5 11.8 13 13-8.5 1.2-11.8 4.5-13 13-1.2-8.5-4.5-11.8-13-13 8.5-1.2 11.8-4.5 13-13z" fill={url('star')} />
          <path d="M37 28c.6 3.8 2 5.2 5.8 5.8-3.8.6-5.2 2-5.8 5.8-.6-3.8-2-5.2-5.8-5.8 3.8-.6 5.2-2 5.8-5.8z" fill="#ff8ab3" />
          <circle cx="11" cy="36" r="2.2" fill="#ffd27a" />
          <path d="M19 13.5a10 10 0 0 0 2.2-4" fill="none" stroke="#fff" strokeOpacity="0.8" strokeWidth="1.6" strokeLinecap="round" />
        </>
      )
      break
    case 'map':
      defs = lin('map', '#fef3e2', '#f3d9b5')
      body = (
        <>
          <path d="M5 12l12-4 14 4 12-4v28l-12 4-14-4-12 4z" fill={url('map')} />
          <path d="M17 8v28M31 12v28" stroke="#e2c49a" strokeWidth="1.5" />
          <path d="M9 30c4-2 6-8 11-6s6 5 11 1 7-6 9-5" fill="none" stroke="#ff4f8b" strokeWidth="2" strokeDasharray="3 3" strokeLinecap="round" />
          <circle cx="38" cy="19" r="3.4" fill="#ff4f8b" />
          <circle cx="38" cy="19" r="1.3" fill="#fff" />
        </>
      )
      break
    case 'flag':
      defs = lin('flag', '#ff8ab3', '#d6246a', 1, 1)
      body = (
        <>
          <path d="M12 6v36" stroke="#8f8780" strokeWidth="3" strokeLinecap="round" />
          <path d="M13 8c6-3 10 3 16 0s8-1 10 0v16c-2-1-4-3-10 0s-10-3-16 0z" fill={url('flag')} />
          <path d="M16 11c3-1 5 0 7 1" fill="none" stroke="#fff" strokeOpacity="0.7" strokeWidth="1.8" strokeLinecap="round" />
          <ellipse cx="12" cy="42" rx="6" ry="1.8" fill="#000" opacity="0.12" />
        </>
      )
      break
    case 'camera':
      defs = (
        <>
          {lin('cam', '#c4b5fd', '#7c3aed')}
          {lin('lens', '#1e1b4b', '#4338ca', 1, 1)}
        </>
      )
      body = (
        <>
          <path d="M17 12l2.5-4h9L31 12z" fill="#6d28d9" />
          <rect x="5" y="12" width="38" height="27" rx="7" fill={url('cam')} />
          <circle cx="24" cy="25.5" r="8.5" fill="#fff" />
          <circle cx="24" cy="25.5" r="6.3" fill={url('lens')} />
          <circle cx="21.8" cy="23.3" r="1.8" fill="#fff" opacity="0.8" />
          <rect x="34" y="16" width="5" height="3" rx="1.5" fill="#ffd27a" />
          <path d="M8 18a6 6 0 0 1 5-4" fill="none" stroke="#fff" strokeOpacity="0.7" strokeWidth="1.8" strokeLinecap="round" />
        </>
      )
      break
    case 'search':
      defs = lin('glass', '#e0f2fe', '#7dd3fc', 1, 1)
      body = (
        <>
          <path d="M30 30l10 10" stroke="#8f8780" strokeWidth="5" strokeLinecap="round" />
          <circle cx="21" cy="21" r="13" fill={url('glass')} stroke="#ff4f8b" strokeWidth="3.5" />
          <path d="M13.5 17a9 9 0 0 1 6-5" fill="none" stroke="#fff" strokeWidth="2.4" strokeLinecap="round" />
        </>
      )
      break
    case 'offline':
      defs = lin('cloud', '#e0e7ff', '#a5b4fc')
      body = (
        <>
          <path d="M14 36a8 8 0 0 1-.8-16A11 11 0 0 1 34.6 17 9.5 9.5 0 0 1 35 36z" fill={url('cloud')} />
          <path d="M8 8l32 32" stroke="#ff4f8b" strokeWidth="3.4" strokeLinecap="round" />
          <path d="M16 23a7 7 0 0 1 6-6" fill="none" stroke="#fff" strokeOpacity="0.8" strokeWidth="2" strokeLinecap="round" />
        </>
      )
      break
  }

  return (
    <svg viewBox="0 0 48 48" width={size} height={size} className={className} aria-hidden>
      <defs>
        {defs}
        {gloss}
      </defs>
      {body}
    </svg>
  )
}
