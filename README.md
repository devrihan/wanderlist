# Wanderlist 🗺️

A tiny, good-looking todo list for places you want to go — cafés, food spots, outdoors, activities.
Every week (Friday 6 PM by default) you get a notification with 1–3 picks from your list:
*"Weekend is coming ✨ How about Blue Tokai, a sunrise trek & pottery?"*

## Features
- Add spots with a category, location and notes
- Swipe right → "Been there", swipe left → delete (with undo)
- **This weekend** tab: your picks, shuffle them, or swap a single one; tap Directions to open Maps
- **Plan a trip**: from, to, dates, people and an optional budget (travel & hotel entered separately, buffer kept aside when tight); get a day-by-day plan with meals, cafés and sights, real addresses, costs and distances. Save plans, re-plan or delete them — buddies see and edit them too
- **Discover Bengaluru**: ~150 top spots grouped into cafés, eateries, food to try (and where), bars, attractions, museums, parks, bike rides, markets and things to do; tap for the guide, directions and chat, + to add to your list, Refresh to pull in new and trending places
- Weekly nudge: pick the day, time and number of ideas; preview + test notification
- Native Kotlin/Compose app: smooth spring animations, haptics, works offline with a local cache

## Install
Grab `Wanderlist.apk` from the [latest release](../../releases/latest) and open it on your Android phone
(allow "Install unknown apps" for your browser/files app when asked).

## Develop
Native Android app in Kotlin + Jetpack Compose, in `android/`. Open that folder in Android Studio, or:
```bash
cd android
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # renders screenshots of the main screens to app/build/shots
```
Config comes from env vars `VITE_SUPABASE_URL`, `VITE_SUPABASE_ANON_KEY`, `VITE_GOOGLE_WEB_CLIENT_ID`,
or from `.env.local` in the repo root.

## Releasing
Push a tag and GitHub Actions builds a signed APK and attaches it to a release:
```bash
git tag v1.0.1 && git push origin v1.0.1
```
Signing uses repo secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

Stack: Kotlin 2.2 · Jetpack Compose · supabase-kt (auth, Postgres, realtime) · Credential Manager (Google sign-in) · osmdroid (OpenStreetMap) · Coil · AlarmManager notifications.
