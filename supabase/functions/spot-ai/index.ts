// Wanderlist spot assistant: a thin, authenticated proxy to Groq.
// The Groq key lives only in this function's secrets (GROQ_API_KEY), never in the app.
//
//   POST { action: 'info', spot, kind }            → { info }
//   POST { action: 'chat', spot, kind, info, messages } → { reply }
//   POST { action: 'link', text }                  → { spot: { title, category, location, note } }
//   POST { action: 'geo', places: [{ q, area }] }  → { results: [{ lat, lng, approx } | null] }
//   POST { action: 'plan', day, start, transport, from?, spots, distances? } → { plan }
//   POST { action: 'trip', to, from?, dates, people, budget?, travel?, hotel?, style? } → { trip }
//   POST { action: 'discover', city, group?, have } → { spots: [{ name, spot?, group, category, area, about, tag?, km? }] }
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

  // The app waits up to 140 s and the gateway cuts off at 150 s: stop retrying well before.
  const started = Date.now()
  const left = () => 110_000 - (Date.now() - started)

  const attempt = async (model: string, search: boolean, msgs = messages) => {
    if (left() < 15_000) throw new HttpError(429, 'Out of time')
    const res = await fetch(GROQ_URL, {
      signal: AbortSignal.timeout(Math.min(70_000, left())),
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
  const timedOut = last instanceof DOMException && (last.name === 'TimeoutError' || last.name === 'AbortError')
  if (timedOut || (last instanceof HttpError && (last.status === 429 || last.status === 413)))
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
  "hours": "short opening hours, e.g. 8 AM–11 PM (mention closed days, e.g. 'Closed Mon')",
  "openDays": [0, 1, 2, 3, 4, 5, 6],
  "priceLevel": 2,
  "rating": "e.g. 4.4 on Google",
  "bestTime": "short",
  "highlights": [{"name": "…", "note": "under 10 words", "price": "₹…"}],
  "tips": ["2-3 short practical tips"],
  "links": {"district": "https://…", "swiggy": "https://…", "eazydiner": "https://…", "bookmyshow": "https://…", "official": "https://…"}
}
If no location is given, assume the best-known place with this name in India. Do at most 2 searches.
openDays = the weekdays it is open, 0 = Sunday … 6 = Saturday (omit if unsure). priceLevel = 1 cheap, 2 moderate, 3 pricey, 4 splurge (for India).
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

function days(v: unknown) {
  if (!Array.isArray(v)) return undefined
  const out = [...new Set(v.map(Number).filter((d) => Number.isInteger(d) && d >= 0 && d <= 6))].sort()
  return out.length ? out : undefined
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
    openDays: days(o.openDays),
    priceLevel: [1, 2, 3, 4].includes(Number(o.priceLevel)) ? Number(o.priceLevel) : undefined,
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

// ── map positions ──────────────────────────────────────────────────────────

// OpenStreetMap's Nominatim: about one request a second, with an app name in the User-Agent.
const NOMINATIM = 'https://nominatim.openstreetmap.org/search'
const PHOTON = 'https://photon.komoot.io/api/'
const GEO_UA = 'Wanderlist/1.0 (weekend plans app; spot-ai function)'
let lastNominatim = 0

// Many spots share an area ("Indiranagar, Bengaluru"); remember lookups while this instance lives.
const geoCache = new Map<string, { lat: number; lng: number } | null>()

async function nominatim(q: string) {
  const k = q.toLowerCase()
  if (geoCache.has(k)) return geoCache.get(k)!
  const hit = await nominatimFetch(q)
  if (geoCache.size > 500) geoCache.clear()
  geoCache.set(k, hit)
  return hit
}

async function nominatimFetch(q: string) {
  const wait = lastNominatim + 1100 - Date.now()
  if (wait > 0) await sleep(wait)
  lastNominatim = Date.now()
  const url = `${NOMINATIM}?format=jsonv2&limit=1&q=${encodeURIComponent(q)}`
  const res = await fetch(url, { headers: { 'User-Agent': GEO_UA, 'Accept-Language': 'en' }, signal: AbortSignal.timeout(8000) })
  if (!res.ok) throw new HttpError(502, `Map lookup failed (${res.status})`)
  const [hit] = (await res.json()) as { lat: string; lon: string }[]
  return hit ? { lat: Number(hit.lat), lng: Number(hit.lon) } : null
}

/** Photon (also OpenStreetMap data) is more forgiving with venue names. */
async function photon(q: string, near?: { lat: number; lng: number }) {
  const bias = near ? `&lat=${near.lat}&lon=${near.lng}` : ''
  const res = await fetch(`${PHOTON}?limit=1&lang=en&q=${encodeURIComponent(q)}${bias}`, {
    headers: { 'User-Agent': GEO_UA },
    signal: AbortSignal.timeout(8000),
  })
  if (!res.ok) return null
  const body = (await res.json().catch(() => null)) as { features?: { geometry?: { coordinates?: number[] } }[] } | null
  const c = body?.features?.[0]?.geometry?.coordinates
  return c && c.length === 2 ? { lat: c[1], lng: c[0] } : null
}

const within = (a: { lat: number; lng: number }, b: { lat: number; lng: number }, km: number) =>
  Math.abs(a.lat - b.lat) < km / 111 && Math.abs(a.lng - b.lng) < km / (111 * Math.cos((a.lat * Math.PI) / 180))

/** Exact place if we can find it near its area, else the area itself (approx). */
async function locate(q: string, area: string) {
  const areaHit = area ? await nominatim(area).catch(() => null) : null
  const exact = (await nominatim(q).catch(() => null)) ?? (await photon(q, areaHit ?? undefined).catch(() => null))
  // A same-named place in another city is worse than the right area.
  if (exact && (!areaHit || within(exact, areaHit, 40))) return { ...exact, approx: false }
  if (areaHit) return { ...areaHit, approx: true }
  return null
}

async function geo(places: unknown) {
  const list = (Array.isArray(places) ? places : []).slice(0, 4).map((p) => ({
    q: clip((p as Record<string, unknown>)?.q, 200),
    area: clip((p as Record<string, unknown>)?.area, 160),
  }))
  const results = []
  for (const p of list) results.push(p.q ? await locate(p.q, p.area) : null)
  return results
}

// ── day planner ────────────────────────────────────────────────────────────

/** One answer from the model without web search (plans use facts we already have). */
async function plain(messages: Msg[], maxTokens: number) {
  const key = Deno.env.get('GROQ_API_KEY')
  if (!key) throw new HttpError(500, 'Assistant is not configured')
  for (const model of [MODEL, FALLBACK_MODEL]) {
    const res = await fetch(GROQ_URL, {
      method: 'POST',
      headers: { Authorization: `Bearer ${key}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({
        model,
        messages,
        temperature: 0.4,
        max_completion_tokens: maxTokens,
        reasoning_effort: 'low',
        response_format: { type: 'json_object' },
      }),
    })
    const body = await res.json().catch(() => ({}))
    if (res.ok) return String(body.choices?.[0]?.message?.content ?? '')
    console.error(model, 'plain failed:', body?.error?.message ?? res.status)
  }
  throw new HttpError(429, 'The assistant is busy right now — try again in a minute')
}

const TRANSPORT: Record<string, string> = {
  cab: 'cab or auto-rickshaw',
  transit: 'metro, bus and walking',
  own: 'their own car or scooter',
}

async function plan(body: Record<string, unknown>) {
  const spots = (Array.isArray(body.spots) ? body.spots : []).slice(0, 8).map((x) => {
    const o = x as Record<string, unknown>
    return {
      id: clip(o.id, 40),
      title: clip(o.title, 80),
      category: clip(o.category, 30),
      where: clip(o.where, 160),
      hours: clip(o.hours, 80) || undefined,
      closedToday: o.closedToday === true || undefined,
      bestTime: clip(o.bestTime, 80) || undefined,
      price: clip(o.price, 60) || undefined,
    }
  })
  if (spots.length < 1 || spots.some((s) => !s.id || !s.title)) throw new HttpError(400, 'Pick at least one spot')
  const ids = new Set(spots.map((s) => s.id))
  const from = body.from as { label?: string } | undefined
  const dist = Object.entries((body.distances ?? {}) as Record<string, unknown>)
    .filter(([, v]) => typeof v === 'number' && Number.isFinite(v))
    .slice(0, 80)
    .map(([k, v]) => `${clip(k, 90)}: ${(v as number).toFixed(1)} km`)
    .join('\n')

  const prompt = `Plan one relaxed day out in India on ${clip(body.day, 20)}, starting at ${clip(body.start, 12)}, getting around by ${TRANSPORT[String(body.transport)] ?? TRANSPORT.cab}.
${from?.label ? `They start from ${clip(from.label, 60)} ("start").` : 'Start at the first stop.'}

Spots they want to visit (JSON):
${JSON.stringify(spots)}
${dist ? `\nStraight-line distances (roads are ~1.3x longer; city traffic ~20 km/h by cab):\n${dist}` : ''}

Rules:
- Order stops to minimise travel and respect opening hours and best times (cafés/food around meal times, sunsets late, treks early).
- If a spot is closed that day, too far to fit, or there are too many for one day, put it in "skipped" with a short reason.
- times like "11:00 AM"; stay like "1 h 30 min"; travel = time + mode from the previous stop (or from the start) like "15 min by cab".
- note: one short, specific suggestion for that stop (what to order/see/do), under 18 words.
- Use only the ids given. Every id must appear exactly once, in stops or skipped.

Reply with ONLY JSON:
{"title": "catchy 3-6 word name for the day", "summary": "one sentence", "stops": [{"id": "...", "time": "...", "stay": "...", "travel": "...", "note": "..."}], "skipped": [{"id": "...", "reason": "..."}], "tips": ["1-3 short practical tips for the day"]}`

  const raw = await plain(
    [
      { role: 'system', content: 'You are a sharp local day-trip planner. You answer with valid JSON only.' },
      { role: 'user', content: prompt },
    ],
    2500,
  )
  const o = parseJson(clean(raw))
  const seen = new Set<string>()
  const take = (id: unknown) => {
    const k = String(id ?? '')
    if (!ids.has(k) || seen.has(k)) return null
    seen.add(k)
    return k
  }
  const stops = (Array.isArray(o.stops) ? o.stops : [])
    .map((x) => x as Record<string, unknown>)
    .map((x) => ({ id: take(x.id), time: str(x.time, 20) ?? '', stay: str(x.stay, 24) ?? '', travel: str(x.travel, 40), note: str(x.note, 160) ?? '' }))
    .filter((x): x is typeof x & { id: string } => !!x.id)
  const skipped = (Array.isArray(o.skipped) ? o.skipped : [])
    .map((x) => x as Record<string, unknown>)
    .map((x) => ({ id: take(x.id), reason: str(x.reason, 120) ?? 'Didn’t fit the day' }))
    .filter((x): x is typeof x & { id: string } => !!x.id)
  // Anything the model dropped still shows up, so nothing silently disappears.
  for (const s of spots) if (!seen.has(s.id)) skipped.push({ id: s.id, reason: 'Didn’t fit the day' })
  if (!stops.length) throw new HttpError(502, 'Couldn’t make a plan from those spots — try again')
  return {
    title: str(o.title, 60) ?? 'Your day out',
    summary: str(o.summary, 220) ?? '',
    stops,
    skipped,
    tips: (Array.isArray(o.tips) ? o.tips : []).map((t) => str(t, 140)).filter(Boolean).slice(0, 3),
  }
}

// ── trip planner ───────────────────────────────────────────────────────────

/** Kinds of stop, and the budget bucket each one counts towards. Travel there and the hotel are the user's own numbers. */
const STOP_KINDS: Record<string, string> = {
  food: 'food',
  cafe: 'food',
  sight: 'fun',
  activity: 'fun',
  shopping: 'fun',
  local: 'local', // cab/auto/bus between stops
}

const num = (v: unknown) => {
  const n = typeof v === 'number' ? v : Number(String(v ?? '').replace(/[^\d.]/g, ''))
  return Number.isFinite(n) && n >= 0 ? n : 0
}

/**
 * Money kept aside for emergencies — only when the budget is tight
 * (under ~₹1,500 per person per day for the plan itself).
 */
function bufferFor(left: number, people: number, days: number) {
  if (left <= 0 || left / people / days >= 1500) return 0
  const b = left < 3000 ? 500 : 1000
  return Math.min(b, Math.floor((left * 0.25) / 100) * 100)
}

const words = (s: string) =>
  s
    .toLowerCase()
    .normalize('NFKD')
    .replace(/[^a-z0-9 ]/g, ' ')
    .split(/\s+/)
    .filter((w) => w.length > 2 && !['the', 'and', 'cafe', 'restaurant', 'hotel', 'temple', 'road'].includes(w))

/** A place by name near the destination, from OpenStreetMap, only if the name really matches. */
async function findPlace(name: string, near: { lat: number; lng: number }) {
  const res = await fetch(`${PHOTON}?limit=5&lang=en&q=${encodeURIComponent(name)}&lat=${near.lat}&lon=${near.lng}`, {
    headers: { 'User-Agent': GEO_UA },
    signal: AbortSignal.timeout(6000),
  })
  if (!res.ok) return null
  const body = (await res.json().catch(() => null)) as {
    features?: { geometry?: { coordinates?: number[] }; properties?: { name?: string } }[]
  } | null
  const want = words(name)
  for (const f of body?.features ?? []) {
    const c = f.geometry?.coordinates
    if (!c || c.length !== 2) continue
    const p = { lat: c[1], lng: c[0] }
    if (!within(p, near, 30)) continue
    const got = words(f.properties?.name ?? '')
    if (want.length && !want.some((w) => got.includes(w))) continue
    return p
  }
  return null
}

/** Runs [fn] over [list], a few at a time. */
async function pool<T, R>(list: T[], n: number, fn: (t: T) => Promise<R>) {
  const out: R[] = new Array(list.length)
  let i = 0
  await Promise.all(
    Array.from({ length: Math.min(n, list.length) }, async () => {
      while (i < list.length) {
        const k = i++
        out[k] = await fn(list[k])
      }
    }),
  )
  return out
}

const kmBetween = (a: { lat: number; lng: number }, b: { lat: number; lng: number }) => {
  const rad = (d: number) => (d * Math.PI) / 180
  const dLat = rad(b.lat - a.lat)
  const dLng = rad(b.lng - a.lng)
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(rad(a.lat)) * Math.cos(rad(b.lat)) * Math.sin(dLng / 2) ** 2
  return 6371 * 2 * Math.asin(Math.sqrt(h))
}

async function trip(body: Record<string, unknown>) {
  const to = clip(body.to, 80).trim()
  const from = clip(body.from, 80).trim()
  if (!to) throw new HttpError(400, 'Where are you going?')
  const dates = (Array.isArray(body.dates) ? body.dates : []).map((d) => clip(d, 30)).filter(Boolean).slice(0, 7)
  if (!dates.length) throw new HttpError(400, 'Pick your dates')
  const people = Math.min(20, Math.max(1, Math.round(num(body.people)) || 1))
  const budget = Math.round(num(body.budget))
  const travel = Math.round(num(body.travel))
  const hotel = Math.round(num(body.hotel))
  const style = clip(body.style, 100)

  const left = budget ? budget - travel - hotel : 0
  if (budget && left <= 0) throw new HttpError(400, 'Travel and hotel use up the whole budget — raise it or lower those')
  const buffer = budget ? bufferFor(left, people, dates.length) : 0
  const planBudget = budget ? left - buffer : 0

  const who = `${people} ${people === 1 ? 'person' : 'people'}`
  const budgetLine = planBudget
    ? `Spending money for the plan: ₹${planBudget} in total for all ${who} over ${dates.length} day${dates.length > 1 ? 's' : ''} (about ₹${Math.round(planBudget / people / dates.length)} per person per day). It covers food, cafés, tickets, activities and local cabs/autos. The sum of all stop costs MUST stay within it (aim for 85–100%). A tight amount means street food, local eateries, free sights and buses/walking; a generous one means well-known restaurants and cabs.`
    : `No budget given: plan comfortable mid-range spending and estimate it.`

  const prompt = `Plan ${dates.length} day${dates.length > 1 ? 's' : ''} out in ${to} for ${who}${from ? ` coming from ${from}` : ''}.
Days: ${dates.join(', ')}.
Travel to ${to} and back, and the hotel, are already sorted — do NOT include them, no travel or hotel stops.
${budgetLine}
${style ? `They'd like: ${style}.` : ''}

Rules:
- Only real, well-known, currently operating places in and around ${to}, with the name exactly as it appears on Google Maps. Never invent places.
- address = the place's real street address: street/road, area, city and PIN code if you know it (e.g. "Sayyaji Rao Rd, Agrahara, Mysuru 570001").
- Each day is a timeline from morning to night: breakfast, sights, lunch, a café, more sights or an activity, dinner.
- Group stops that are close to each other on the same day and order them so they don't backtrack.
- cost = ₹ for the WHOLE group of ${people} at that stop (tickets × people, meal for ${people}, cab fare). 0 if free. Add a "local" stop only for a long cab/bus hop worth paying for.
- km = road distance from the previous stop (0 for the first stop of a day). go = how they get there, e.g. "10 min auto" or "walk 5 min".
- time like "8:30 AM"; stay like "1 h 30 min". note: one specific tip (what to order/see/do), under 16 words.
- kind: one of food, cafe, sight, activity, shopping, local.

Reply with ONLY JSON:
{"title": "catchy 3-6 word name", "summary": "one sentence", "days": [{"theme": "2-4 words", "stops": [{"time": "...", "name": "...", "kind": "...", "address": "...", "cost": 0, "km": 0, "go": "...", "stay": "...", "note": "..."}]}], "tips": ["2-3 short practical tips"]}`

  const [raw, center] = await Promise.all([
    plain(
      [
        { role: 'system', content: 'You are an expert Indian travel planner who knows real places, their addresses, prices in ₹ and distances. You answer with valid JSON only.' },
        { role: 'user', content: prompt },
      ],
      Math.min(8000, 2000 + 900 * dates.length),
    ),
    nominatim(to).catch(() => null),
  ])
  const o = parseJson(clean(raw))

  const days = (Array.isArray(o.days) ? o.days : []).slice(0, dates.length).map((d, n) => {
    const day = (d ?? {}) as Record<string, unknown>
    const stops = (Array.isArray(day.stops) ? day.stops : [])
      .slice(0, 12)
      .map((x) => x as Record<string, unknown>)
      .filter((x) => Object.hasOwn(STOP_KINDS, String(x.kind)) || !['travel', 'stay', 'hotel'].includes(String(x.kind)))
      .map((x) => ({
        time: str(x.time, 20) ?? '',
        name: str(x.name, 80) ?? '',
        kind: Object.hasOwn(STOP_KINDS, String(x.kind)) ? String(x.kind) : 'sight',
        address: str(x.address, 140) ?? str(x.area, 140) ?? '',
        cost: Math.round(num(x.cost)),
        km: Math.round(num(x.km) * 10) / 10,
        go: str(x.go, 40),
        stay: str(x.stay, 24),
        note: str(x.note, 160) ?? '',
        lat: undefined as number | undefined,
        lng: undefined as number | undefined,
      }))
      .filter((x) => x.name)
    return { date: dates[n], theme: str(day.theme, 40) ?? '', stops }
  })
  if (!days.some((d) => d.stops.length)) throw new HttpError(502, 'Couldn’t make a plan for that trip — try again')

  // Check each place on the map near the destination; real positions also give real distances.
  if (center) {
    const all = days.flatMap((d) => d.stops).filter((s) => s.kind !== 'local')
    const hits = await pool(all, 4, (s) => findPlace(s.name, center).catch(() => null))
    all.forEach((s, k) => {
      const p = hits[k]
      if (p) Object.assign(s, { lat: Math.round(p.lat * 1e6) / 1e6, lng: Math.round(p.lng * 1e6) / 1e6 })
    })
    for (const d of days)
      for (let k = 1; k < d.stops.length; k++) {
        const a = d.stops[k - 1]
        const b = d.stops[k]
        if (a.lat !== undefined && a.lng !== undefined && b.lat !== undefined && b.lng !== undefined)
          b.km = Math.round(kmBetween({ lat: a.lat, lng: a.lng }, { lat: b.lat, lng: b.lng }) * 1.3 * 10) / 10
      }
  }

  // Totals come from the stops themselves, so the numbers on screen always add up.
  const split: Record<string, number> = { food: 0, fun: 0, local: 0 }
  let km = 0
  for (const d of days)
    for (const s of d.stops) {
      split[STOP_KINDS[s.kind]] += s.cost
      km += s.km
    }
  const spent = Object.values(split).reduce((a, b) => a + b, 0)
  return {
    title: str(o.title, 60) ?? `${to} trip`,
    summary: str(o.summary, 220) ?? '',
    people,
    budget: budget || null,
    travel,
    hotel,
    buffer,
    planBudget: planBudget || null,
    estimate: budget ? null : Math.ceil((spent + travel + hotel) / 100) * 100,
    spent,
    split,
    km: Math.round(km),
    days,
    tips: (Array.isArray(o.tips) ? o.tips : []).map((t) => str(t, 140)).filter(Boolean).slice(0, 3),
  }
}

// ── discover: what's new and trending in a city ────────────────────────────

const DISCOVER_GROUPS: Record<string, { what: string; category: string }> = {
  cafes: { what: 'cafés, coffee roasters, bakeries and dessert places', category: 'cafe' },
  eateries: { what: 'restaurants and eateries', category: 'food' },
  dishes: { what: 'must-try local dishes and the specific place to eat each one', category: 'food' },
  bars: { what: 'breweries, pubs and cocktail bars', category: 'food' },
  attractions: { what: 'sights, landmarks and attractions', category: 'place' },
  museums: { what: 'museums, art galleries and exhibitions', category: 'place' },
  outdoors: { what: 'parks, lakes and green spaces', category: 'nature' },
  rides: { what: 'bike-ride / road-trip destinations within about 60 km of the city', category: 'nature' },
  markets: { what: 'markets, flea markets and unique shops', category: 'place' },
  experiences: { what: 'experiences, events, workshops and things to do', category: 'activity' },
}

async function discover(body: Record<string, unknown>) {
  const city = clip(body.city, 40) || 'Bengaluru'
  const key = String(body.group ?? '')
  const g = DISCOVER_GROUPS[key]
  const have = (Array.isArray(body.have) ? body.have : []).slice(0, 80).map((h) => clip(h, 60)).filter(Boolean)
  const month = new Date().toLocaleString('en-IN', { month: 'long', year: 'numeric', timeZone: 'Asia/Kolkata' })
  const scope = g
    ? g.what
    : 'any kind of spot: new cafés, restaurants, bars, attractions, exhibitions, markets or experiences'
  const prompt = `It is ${month}. Search the web for what is NEW or TRENDING in ${city} right now: ${scope}.
Prefer places that opened or became popular in the last ~6 months, as covered by recent city guides and food/culture sites (e.g. Curly Tales, Nodmag, Outlook Traveller Eats, LBB, Time Out, Homegrown, District, Swiggy Dineout) or buzzing on Instagram.
Only real places that are open now. Skip these, the user already has them: ${have.join('; ') || 'none'}.

Reply with ONLY a JSON object, no prose:
{"spots": [{
  "name": "${key === 'dishes' ? 'the dish' : 'the place name, short, no city'}",
  ${key === 'dishes' ? '"spot": "the place to eat it",' : ''}
  "group": "${g ? key : `one of ${Object.keys(DISCOVER_GROUPS).join(', ')}`}",
  "category": "one of ${CATS.join(', ')}",
  "area": "neighbourhood${key === 'rides' ? ' / town' : ''}",
  "about": "one lively sentence on why it's worth going, under 140 characters",
  "tag": "2-4 words: signature dish, vibe or what it's known for"${key === 'rides' ? ',\n  "km": road km from central ' + city : ''}
}]}
Return up to 8 spots. Do at most 2 searches. Never invent a place.`

  const raw = await groq(
    [
      { role: 'system', content: 'You are a well-connected local city guide. You always answer with valid JSON when asked.' },
      { role: 'user', content: prompt },
    ],
    { json: true, maxTokens: 3000 },
  )
  const o = parseJson(clean(raw))
  const seen = new Set(have.map((h) => h.toLowerCase()))
  const spots = (Array.isArray(o.spots) ? o.spots : [])
    .map((x) => x as Record<string, unknown>)
    .map((x) => {
      const group = g ? key : DISCOVER_GROUPS[String(x.group)] ? String(x.group) : 'experiences'
      const cat = CATS.includes(String(x.category)) ? String(x.category) : DISCOVER_GROUPS[group].category
      const km = Number(x.km)
      return {
        name: str(x.name, 70),
        spot: group === 'dishes' ? str(x.spot, 70) : undefined,
        group,
        category: cat,
        area: str(x.area, 80) ?? city,
        about: str(x.about, 200) ?? '',
        tag: str(x.tag, 40),
        km: group === 'rides' && Number.isFinite(km) && km > 0 && km < 200 ? Math.round(km) : undefined,
      }
    })
    .filter((x) => {
      if (!x.name || seen.has(x.name.toLowerCase())) return false
      seen.add(x.name.toLowerCase())
      return true
    })
    .slice(0, 8)
  return spots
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
    if (body?.action === 'geo') return json({ results: await geo(body.places) })
    if (body?.action === 'plan') return json({ plan: await plan(body) })
    if (body?.action === 'trip') return json({ trip: await trip(body) })
    if (body?.action === 'discover') return json({ spots: await discover(body) })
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
