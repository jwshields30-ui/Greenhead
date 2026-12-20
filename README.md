# Greenhead

A waterfowl hunting companion for Android. Built with Kotlin and Jetpack Compose.

## Features (v0.2)

- **Hunt forecast**: a 1-10 score for each morning and evening over the next 7 days at each saved spot, from cold fronts, temperature swings, pressure, wind speed and direction, cloud cover, precipitation, freezes, and how hard the spot is hunted. Tap a score to see why.
- **Spots and landing hole**: save blinds, layout fields, pits and boats on a map (long-press to add). Set which way the blind faces, and Greenhead uses the live wind to rate the setup and draw the suggested landing hole.
- **Hunt tracker**: hunt timer, countdown to the end of legal shooting light, and Seen / Worked / Bagged counters against the daily limit you enter. An ongoing lock-screen notification shows the same info with +1 buttons.
- **Mark the fall**: aim the phone at a downed bird, set the rough distance, and mark it. Then follow the arrow and yardage back to each bird, nearest first.
- **Game bag**: birds by season, a life list of species, a band wall with a link to reportband.gov, and a shareable season summary.
- **AI bird ID**: take or pick a photo and Claude names the species, sex, and age, lists the field marks it used and look-alikes, and reads a leg band number when it's legible. One tap logs the bird to your game bag. Needs your own Anthropic API key (Bird ID tab, Add key), stored only on the phone.
- **Species ID guide**: field notes for all 34 ducks, geese, and coots in the app (size, drake, hen, in flight, voice, habitat, look-alikes), with freely licensed reference photos from Wikimedia Commons and a credit on each one.
- **Regulations basics**: HIP, Duck Stamp, nontoxic shot, shooting hours, plugs and baiting, and band reporting, with links to official U.S. Fish & Wildlife Service pages.
- **Works offline**: everything is stored on the phone, and the last forecast for each spot is kept for when there's no signal.

Weather data comes from [Open-Meteo](https://open-meteo.com) (free, no key). Maps use OpenStreetMap through osmdroid (no key).

Legal light uses the federal framework default (30 minutes before sunrise to sunset). States can be stricter, and the app says so wherever it shows these times.

## Project layout

- `core/`: plain Kotlin with no Android code (forecast scoring, sun times, wind and spread advice, geo math, species list). Unit tested.
- `app/`: the Android app (Compose UI, Room database, sensors, notifications).

## Run it

1. Install [Android Studio](https://developer.android.com/studio) (latest stable).
2. Open this folder. Let Gradle sync.
3. Plug in your phone with USB debugging on, or start an emulator, and press Run.

Command line:

```
./gradlew :core:test                 # logic tests
./gradlew :app:testDebugUnitTest     # walks every screen and saves screenshots to app/build/outputs/roborazzi
./gradlew :app:assembleDebug         # builds app/build/outputs/apk/debug/app-debug.apk
```

## Before publishing to Google Play

- Create an upload key and a release signing config.
- Write a privacy policy (the app uses location and stores data only on the device).
- Check the name "Greenhead" with a trademark search before launch.
- Move the Claude API call behind your own server so the app doesn't need each user's API key.
