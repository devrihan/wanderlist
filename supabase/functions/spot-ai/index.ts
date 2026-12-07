// Wanderlist spot assistant: a thin, authenticated proxy to Groq.
// The Groq key lives only in this function's secrets (GROQ_API_KEY), never in the app.
//
//   POST { action: 'info', spot, kind }            → { info }
//   POST { action: 'chat', spot, kind, info, messages } → { reply }
//   POST { action: 'link', text }                  → { spot: { title, category, location, note } }
//
// Uses gpt-oss-120b with Groq's built-in browser search so answers (dishes, prices,
// tickets) come from the live web; falls back to the model alone if search fails.

const GROQ_URL = 'https://api.groq.com/openai/v1/chat/completions'
const MODEL = Deno.env.get('GROQ_MODEL') ?? 'openai/gpt-oss-120b'
const FALLBACK_MODEL = 'openai/gpt-oss-20b'

const cors = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'authorization, x-client-info, apikey, content-type',
  'Access-Control-Allow-Methods': 'POST, OPTIONS',
}

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { ...cors, 'Content-Type': 'application/json' } })

interface Spot {
  title: string
  category: string
  location: string
  note: string
}
type Msg = { role: 'system' | 'user' | 'assistant'; content: string }

const clip = (s: unknown, n: number) => String(s ?? '').slice(0, n)

/** Remove search citation markers like 【3†L10-L12】 and stray markdown tables. */
const clean = (s: string) =>
  s
    .replace(/【[^】]*】/g, '')
    .replace(/\[\d+\]/g, '')
    .replace(/[ \t]+\n/g, '\n')
    .trim()

const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms))

/**
 * Free tier: each gpt-oss model has its own ~8k tokens/minute budget and one web search
 * can use most of it. So: try search on the big model, then on the small one (separate
 * budget), waiting briefly when Groq says the budget resets soon.
 * `offline` (chat only) answers without search as a last resort; the info card never does,
 * because a made-up card would be cached and shared.
 */
async function groq(messages: Msg[], opts: { json?: boolean; maxTokens: number; offline?: Msg }) {
  const key = Deno.env.get('GROQ_API_KEY')
  if (!key) throw new HttpError(500, 'Assistant is not configured')

  const attempt = async (model: string, search: boolean, msgs = messages) => {
    const res = await fetch(GROQ_URL, {
      method: 'POST',
      headers: { Authorization: `Bearer ${key}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({
        model,
        messages: msgs,
        temperature: 0.3,
        max_completion_tokens: opts.maxTokens,
        reasoning_effort: 'low',
        ...(search ? { tools: [{ type: 'browser_search' }], tool_choice: 'auto' } : {}),
        ...(opts.json && !search ? { response_format: { type: 'json_object' } } : {}),
      }),
    })
    const body = await res.json().catch(() => ({}))
    if (!res.ok) {
      const wait = parseFloat(res.headers.get('retry-after') ?? '')
      throw new HttpError(res.status, body?.error?.message ?? `Groq error ${res.status}`, Number.isFinite(wait) ? wait : undefined)
    }
    return String(body.choices?.[0]?.message?.content ?? '')
  }

  const plan: string[] = [MODEL, FALLBACK_MODEL]
  let last: unknown
  for (const model of plan) {
    for (let tryNo = 0; tryNo < 2; tryNo++) {
      try {
        return await attempt(model, true)
      } catch (e) {
        last = e
        console.error(model, 'failed:', e instanceof Error ? e.message : e)
        // Short wait only if Groq says the budget frees up soon; otherwise move on.
        const wait = e instanceof HttpError ? e.retryAfter : undefined
        if (e instanceof HttpError && e.status === 429 && wait !== undefined && wait <= 8 && tryNo === 0) {
          await sleep(wait * 1000 + 250)
          continue
        }
        break
      }
    }
  }
  if (opts.offline) {
    try {
      return await attempt(FALLBACK_MODEL, false, [...messages.slice(0, 1), opts.offline, ...messages.slice(1)])
    } catch (e) {
      last = e
    }
  }
  if (last instanceof HttpError && (last.status === 429 || last.status === 413))
    throw new HttpError(429, 'The assistant is busy right now — try again in a minute')
  throw last
}

class HttpError extends Error {
  constructor(
    public status: number,
    message: string,
    public retryAfter?: number,
  ) {
    super(message)
  }
}

const spotLine = (s: Spot) =>
  `"${s.title}" (${s.category})${s.location ? ` in/near ${s.location}` : ''}${s.note ? `. The user's own note: ${s.note}` : ''}`

const FOCUS: Record<string, string> = {
  cafe: 'highlights = 3-4 best-loved dishes/drinks with approximate menu prices in ₹. price = approx cost for two. links: look for its pages on district.in, swiggy.com (Dineout) and eazydiner.com.',
  food: 'highlights = 3-4 best dishes with approximate menu prices in ₹. price = approx cost for two. links: look for its pages on district.in, swiggy.com (Dineout) and eazydiner.com.',
  place: 'price = entry ticket (e.g. "Free entry" or "₹50 Indians · ₹600 foreigners"); set free=true if there is no ticket. highlights = 3-4 must-see things. bestTime = best time of day/season. links.official = official ticket page if one exists.',
  nature: 'price = entry fee/permit if any (else "Free"); set free=true if no fee. highlights = 3-4 highlights (viewpoints, trail length, difficulty). bestTime = best season/time. tips should cover what to carry.',
  activity: 'price = typical price per person. highlights = 3-4 things to expect or packages. links: its pages on district.in or bookmyshow.com, and links.official for its own booking site.',
  other: 'highlights = 3-4 notable things about it. price = typical cost if relevant.',
}

async function info(spot: Spot, kind: string) {
  const prompt = `Look up this spot on the web for a weekend plans app (users are mostly in India; use ₹):
${spotLine(spot)}

${FOCUS[kind] ?? FOCUS.other}

Reply with ONLY a JSON object, no prose, no markdown fences:
{
  "summary": "1-2 lively sentences on what it is and why go",
  "address": "full address or area, city",
  "price": "short string",
  "free": false,
  "hours": "short opening hours, e.g. 8 AM–11 PM",
  "rating": "e.g. 4.4 on Google",
  "bestTime": "short",
  "highlights": [{"name": "…", "note": "under 10 words", "price": "₹…"}],
  "tips": ["2-3 short practical tips"],
  "links": {"district": "https://…", "swiggy": "https://…", "eazydiner": "https://…", "bookmyshow": "https://…", "official": "https://…"}
}
If no location is given, assume the best-known place with this name in India. Do at most 2 searches.
Leave out any field you can't find reliably (never invent URLs — only include links you actually saw). Keep every string short.`

  const raw = await groq(
    [
      { role: 'system', content: 'You are a concise local guide. You always answer with valid JSON when asked.' },
      { role: 'user', content: prompt },
    ],
    { json: true, maxTokens: 2500 },
  )
  return normalize(parseJson(clean(raw)))
}

function parseJson(s: string): Record<string, unknown> {
  const start = s.indexOf('{')
  const end = s.lastIndexOf('}')
  if (start === -1 || end <= start) throw new HttpError(502, 'Couldn’t read the assistant’s answer — try again')
  try {
    return JSON.parse(s.slice(start, end + 1))
  } catch {
    throw new HttpError(502, 'Couldn’t read the assistant’s answer — try again')
  }
}

const str = (v: unknown, n = 120) => (typeof v === 'string' && v.trim() ? clean(v).slice(0, n) : undefined)
const HOSTS: Record<string, string> = {
  district: 'district.in',
  swiggy: 'swiggy.com',
  eazydiner: 'eazydiner.com',
  bookmyshow: 'bookmyshow.com',
  official: '',
}

function normalize(o: Record<string, unknown>) {
  const links: Record<string, string> = {}
  const rawLinks = (o.links ?? {}) as Record<string, unknown>
  for (const [k, host] of Object.entries(HOSTS)) {
    const v = rawLinks[k]
    if (typeof v !== 'string') continue
    try {
      const u = new URL(v)
      if (u.protocol === 'https:' && (!host || u.hostname.endsWith(host))) links[k] = u.toString()
    } catch {
      /* skip */
    }
  }
  const highlights = (Array.isArray(o.highlights) ? o.highlights : [])
    .map((h) => (typeof h === 'string' ? { name: h } : (h as Record<string, unknown>)))
    .map((h) => ({ name: str(h.name, 60), note: str(h.note, 80), price: str(h.price, 24) }))
    .filter((h) => h.name)
    .slice(0, 4)
  const tips = (Array.isArray(o.tips) ? o.tips : []).map((t) => str(t, 140)).filter(Boolean).slice(0, 3)
  return {
    summary: str(o.summary, 320) ?? 'No details found yet — try refreshing, or ask below.',
    address: str(o.address, 160),
    price: str(o.price, 60),
    free: o.free === true,
    hours: str(o.hours, 60),
    rating: str(o.rating, 40),
    bestTime: str(o.bestTime, 60),
    highlights,
    tips,
    links,
  }
}

async function chat(spot: Spot, kind: string, known: unknown, messages: Msg[]) {
  const system = `You are Wanderlist's friendly local guide, answering questions about one saved spot:
${spotLine(spot)} [kind: ${kind}]
${spot.location ? '' : 'No location given: assume the best-known place with this name in India.'}
${known ? `What we already know (may be outdated): ${clip(JSON.stringify(known), 2500)}` : ''}

Search the web (at most 2 searches) when you need current facts (menus, prices, timings, tickets). Users are mostly in India: use ₹.
Answer in under 120 words. Plain text, short "- " bullet lines are fine, **bold** for names/prices. No tables, no headings, no links, no citations.
For budget questions, suggest a concrete order with approximate prices and a total. If unsure, say so briefly.`
  const history = messages
    .filter((m) => m && (m.role === 'user' || m.role === 'assistant'))
    .slice(-10)
    .map((m) => ({ role: m.role, content: clip(m.content, 1500) }))
  if (!history.length || history[history.length - 1].role !== 'user') throw new HttpError(400, 'No question')
  const reply = await groq([{ role: 'system', content: system }, ...history], {
    maxTokens: 2000,
    offline: {
      role: 'system',
      content: 'Web search is unavailable right now. Answer only from what you reliably know, start with "I couldn’t check live info, but" and never guess prices or timings.',
    },
  })
  return clean(reply).replace(/^#+\s*/gm, '').replace(/^\|.*\|$/gm, '').trim() || 'Sorry, I couldn’t find an answer — try rephrasing.'
}

// ── shared links ───────────────────────────────────────────────────────────

const CATS = ['place', 'cafe', 'food', 'activity', 'nature', 'other']

/** Plain fetch with no web search, for quick extraction jobs. */
async function quick(messages: Msg[]) {
  const key = Deno.env.get('GROQ_API_KEY')
  if (!key) throw new HttpError(500, 'Assistant is not configured')
  for (const model of [FALLBACK_MODEL, MODEL]) {
    const res = await fetch(GROQ_URL, {
      method: 'POST',
      headers: { Authorization: `Bearer ${key}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({
        model,
        messages,
        temperature: 0.2,
        max_completion_tokens: 900,
        reasoning_effort: 'low',
        response_format: { type: 'json_object' },
      }),
    })
    const body = await res.json().catch(() => ({}))
    if (res.ok) return String(body.choices?.[0]?.message?.content ?? '')
    console.error(model, 'quick failed:', body?.error?.message ?? res.status)
  }
  throw new HttpError(429, 'The assistant is busy right now — try again in a minute')
}

/** Refuse anything that isn't a public web host (no IPs, localhost or internal names). */
function publicUrl(raw: string) {
  let u: URL
  try {
    u = new URL(raw)
  } catch {
    return null
  }
  if (u.protocol !== 'https:' && u.protocol !== 'http:') return null
  const h = u.hostname.toLowerCase()
  if (!h.includes('.') || h === 'localhost' || h.endsWith('.local') || h.endsWith('.internal')) return null
  if (/^[\d.]+$/.test(h) || h.includes(':') || h.startsWith('[')) return null
  return u
}

const decode = (s: string) =>
  s
    .replace(/&amp;/g, '&')
    .replace(/&quot;/g, '"')
    .replace(/&#0?39;|&apos;/g, "'")
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&#x([0-9a-f]+);/gi, (_, x) => String.fromCodePoint(parseInt(x, 16)))
    .replace(/&#(\d+);/g, (_, d) => String.fromCodePoint(Number(d)))

/** Follow redirects by hand (re-checking each hop) and pull the page's title and preview tags. */
async function readPage(start: URL) {
  let url = start
  for (let hop = 0; hop < 6; hop++) {
    const res = await fetch(url, {
      redirect: 'manual',
      signal: AbortSignal.timeout(7000),
      headers: {
        // Many sites (Instagram, Zomato, Maps) only serve preview tags to link-preview bots.
        'User-Agent': 'facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)',
        'Accept-Language': 'en-IN,en;q=0.9',
      },
    })
    const loc = res.headers.get('location')
    if (res.status >= 300 && res.status < 400 && loc) {
      await res.body?.cancel()
      const next = publicUrl(new URL(loc, url).toString())
      if (!next) break
      url = next
      continue
    }
    const type = res.headers.get('content-type') ?? ''
    if (!res.ok || !type.includes('html')) {
      await res.body?.cancel()
      return { url: url.toString(), meta: {} as Record<string, string> }
    }
    // Only the head matters; stop after ~300 KB.
    const reader = res.body!.getReader()
    let html = ''
    const dec = new TextDecoder()
    while (html.length < 300_000) {
      const { done, value } = await reader.read()
      if (done) break
      html += dec.decode(value, { stream: true })
      if (html.includes('</head>')) break
    }
    await reader.cancel().catch(() => {})
    const meta: Record<string, string> = {}
    for (const m of html.matchAll(/<meta\s[^>]*>/gi)) {
      const tag = m[0]
      const key = /(?:property|name)=["']([^"']+)["']/i.exec(tag)?.[1]?.toLowerCase()
      const val = /content=["']([^"']*)["']/i.exec(tag)?.[1]
      if (key && val && /^(og:|twitter:|description$)/.test(key)) meta[key] = decode(val).slice(0, 600)
    }
    const title = /<title[^>]*>([^<]*)<\/title>/i.exec(html)?.[1]
    if (title) meta.title = decode(title).trim().slice(0, 200)
    return { url: url.toString(), meta }
  }
  return { url: url.toString(), meta: {} as Record<string, string> }
}

/** Google Maps keeps the place name in the path (/maps/place/<name>/@…) or in ?q=. */
function mapsHint(raw: string) {
  try {
    let u = new URL(raw)
    const cont = u.searchParams.get('continue')
    if (u.hostname.startsWith('consent.') && cont) u = new URL(cont)
    if (!/google\.[a-z.]+$/.test(u.hostname) || !u.pathname.startsWith('/maps')) return ''
    const place = /\/maps\/place\/([^/]+)/.exec(u.pathname)?.[1]
    const q = u.searchParams.get('q') ?? u.searchParams.get('query')
    const name = place ? decodeURIComponent(place.replace(/\+/g, ' ')) : q
    return name ? `Google Maps place: ${name}` : ''
  } catch {
    return ''
  }
}

/**
 * Instagram no longer puts captions in a post's preview tags, but its public embed page
 * (the one websites use to show a post) still includes the caption and the author.
 */
async function instagramCaption(raw: string) {
  try {
    const u = new URL(raw)
    if (!/(^|\.)instagram\.com$/.test(u.hostname)) return ''
    const code = /^\/(?:[^/]+\/)?(?:p|reels?|tv)\/([A-Za-z0-9_-]+)/.exec(u.pathname)?.[1]
    if (!code) return ''
    const res = await fetch(`https://www.instagram.com/p/${code}/embed/captioned/`, {
      signal: AbortSignal.timeout(7000),
      // Browser user agents get a script-only page; link-preview bots get the caption in HTML.
      headers: { 'User-Agent': 'facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)' },
    })
    if (!res.ok) return ''
    const html = (await res.text()).slice(0, 400_000)
    const block = /class="Caption"[^>]*>([\s\S]*?)<\/div>/.exec(html)?.[1]
    if (!block) return ''
    const user = /class="CaptionUsername"[^>]*>([^<]+)</.exec(block)?.[1]
    const caption = decode(
      block
        .replace(/<a class="CaptionUsername"[\s\S]*?<\/a>/, '')
        .replace(/<br\s*\/?>/gi, '\n')
        .replace(/<[^>]+>/g, ' ')
        .replace(/View all( [\d,]+)? comments/i, ''),
    )
      .replace(/[ \t]+/g, ' ')
      .replace(/\n\s*\n+/g, '\n')
      .trim()
      .slice(0, 1500)
    return caption ? `Instagram post by @${user ?? 'unknown'}. Caption:\n${caption}` : ''
  } catch (e) {
    console.error('instagram embed failed', e)
    return ''
  }
}

async function fromLink(text: string) {
  const urlText = /https?:\/\/[^\s<>"']+/i.exec(text)?.[0]
  const caption = urlText ? text.replace(urlText, '').trim() : text.trim()
  const start = urlText ? publicUrl(urlText.replace(/[).,!?]+$/, '')) : null
  if (!start && !caption) throw new HttpError(400, 'That doesn’t look like a link')

  let page = { url: start?.toString() ?? '', meta: {} as Record<string, string> }
  const [read, insta] = await Promise.all([
    start ? readPage(start).catch((e) => (console.error('read failed', e), page)) : page,
    start ? instagramCaption(start.toString()) : '',
  ])
  page = read

  const facts = [
    page.url && `Link: ${page.url}`,
    mapsHint(page.url) || (start && mapsHint(start.toString())),
    insta,
    ...Object.entries(page.meta).map(([k, v]) => `${k}: ${v}`),
    caption && `Text shared with the link: ${caption.slice(0, 600)}`,
  ]
    .filter(Boolean)
    .join('\n')

  const raw = await quick([
    {
      role: 'system',
      content:
        'You turn a shared link (Instagram reel/post, Google Maps place, Zomato/Swiggy/District page, blog, tweet…) into one saved spot for a weekend-plans app in India. ' +
        'Use only the facts given; never invent a place. Reply with JSON only: ' +
        '{"title": the specific place/venue/event name (short, no city, no emojis; "" if no specific place is named), ' +
        `"category": one of ${CATS.join(', ')} (cafe = coffee/bakery/dessert/casual café; food = restaurant/street food/bar; place = landmark/museum/neighbourhood/shop; nature = park/lake/trek/beach; activity = event/workshop/game/show), ` +
        '"location": area and city if known (e.g. "Indiranagar, Bengaluru"), else "", ' +
        '"note": up to 90 chars on why it was saved (dish, vibe, tip from the caption), else ""}. ' +
        'If the post lists several places, pick the main one.',
    },
    { role: 'user', content: facts || 'No details could be read.' },
  ])
  const o = parseJson(clean(raw))
  const title = str(o.title, 80)
  if (!title) throw new HttpError(422, 'Couldn’t find a place in that link — add it by hand')
  return {
    title,
    category: CATS.includes(String(o.category)) ? String(o.category) : 'other',
    location: str(o.location, 120) ?? '',
    note: str(o.note, 120) ?? '',
  }
}

/** Only signed-in users — the gateway alone would also accept the public anon key. */
async function signedIn(req: Request) {
  const auth = req.headers.get('Authorization') ?? ''
  if (!auth.startsWith('Bearer ')) return false
  const res = await fetch(`${Deno.env.get('SUPABASE_URL')}/auth/v1/user`, {
    headers: { Authorization: auth, apikey: Deno.env.get('SUPABASE_ANON_KEY') ?? '' },
  })
  if (!res.ok) return false
  const user = await res.json().catch(() => null)
  return Boolean(user?.id)
}

Deno.serve(async (req) => {
  if (req.method === 'OPTIONS') return new Response('ok', { headers: cors })
  if (req.method !== 'POST') return json({ error: 'Method not allowed' }, 405)
  try {
    if (!(await signedIn(req))) return json({ error: 'Please sign in again' }, 401)
    const body = await req.json()
    if (body?.action === 'link') return json({ spot: await fromLink(clip(body.text, 2000)) })
    const s = body?.spot ?? {}
    const spot: Spot = { title: clip(s.title, 80), category: clip(s.category, 30), location: clip(s.location, 120), note: clip(s.note, 240) }
    if (!spot.title) return json({ error: 'Missing spot' }, 400)
    const kind = clip(body.kind, 20)
    if (body.action === 'info') return json({ info: await info(spot, kind) })
    if (body.action === 'chat') return json({ reply: await chat(spot, kind, body.info, body.messages ?? []) })
    return json({ error: 'Unknown action' }, 400)
  } catch (e) {
    const status = e instanceof HttpError ? e.status : 500
    console.error(e)
    return json({ error: e instanceof Error ? e.message : 'Something went wrong' }, status >= 400 && status < 600 ? status : 500)
  }
})
