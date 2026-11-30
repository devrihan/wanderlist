import sharp from 'sharp'
const pin = (s = 1) => `<g transform="translate(512 512) scale(${s}) translate(-512 -512)">
  <path d="M512 250c-118 0-214 93-214 209 0 158 214 330 214 330s214-172 214-330c0-116-96-209-214-209z" fill="#FFF6EE"/>
  <circle cx="512" cy="455" r="82" fill="#FF6B3D"/>
  <circle cx="700" cy="300" r="34" fill="#FFD27A"/></g>`
const bg = `<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FF6B3D"/><stop offset=".55" stop-color="#FF8A7A"/><stop offset="1" stop-color="#B794FF"/></linearGradient></defs><rect width="1024" height="1024" fill="url(#g)"/>`
const svg = (body) => Buffer.from(`<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="0 0 1024 1024">${body}</svg>`)
await sharp(svg(bg + pin(1))).png().toFile('assets/icon-only.png')
await sharp(svg(bg)).png().toFile('assets/icon-background.png')
await sharp(svg(pin(0.72))).png().toFile('assets/icon-foreground.png')
await sharp(svg(`<rect x="112" y="112" width="800" height="800" rx="220" fill="#FF6B3D"/>` + pin(0.8))).png().toFile('assets/logo.png')
console.log('icons ok')
