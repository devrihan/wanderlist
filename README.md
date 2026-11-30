# Wanderlist 🗺️

A tiny, good-looking todo list for places you want to go — cafés, food spots, outdoors, activities.
Every week (Friday 6 PM by default) you get a notification with 1–3 picks from your list:
*"Weekend is coming ✨ How about Blue Tokai, a sunrise trek & pottery?"*

## Features
- Add spots with a category, location and notes
- Swipe right → "Been there", swipe left → delete (with undo)
- **This weekend** tab: your picks, shuffle them, or swap a single one; tap Directions to open Maps
- Weekly nudge: pick the day, time and number of ideas; preview + test notification
- Smooth Framer Motion animations, haptics, works offline, data stays on your phone

## Install
Grab `Wanderlist.apk` from the [latest release](../../releases/latest) and open it on your Android phone
(allow "Install unknown apps" for your browser/files app when asked).

## Develop
```bash
npm install
npm run dev            # web preview
npm run build && npx cap sync android   # then open android/ in Android Studio
```

## Releasing
Push a tag and GitHub Actions builds a signed APK and attaches it to a release:
```bash
git tag v1.0.1 && git push origin v1.0.1
```
Signing uses repo secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

Stack: React 19 · Vite · Tailwind CSS 4 · Framer Motion · Capacitor 8 (Local Notifications, Preferences, Haptics).
