# EkSur

**Ek sur, sab saath.**

Native Android app for listening to music together in synced rooms, with personalised recommendations. Built from the Blu3 web app's engine (taste/recommendations, room sync, server API) with a fully native Android experience: background playback, lock-screen and notification controls, native navigation.

- Package: `in.eksur.app`
- Theme colour: `#05060f` (tab, status bar, splash, page — one colour everywhere)
- Up Next is recommendations only — no user-managed queue
- Share a song or playlist from YouTube/Spotify and it plays in EkSur

## Plan

Stage-wise build with a verification gate after every stage. See [ARCHITECTURE.md](ARCHITECTURE.md) for the full plan and [AUDIT.md](AUDIT.md) for the website + code audit it is based on.

- [x] Stage 0 — Freeze perfect web/server code (`web-v1-perfect`)
- [ ] Stage 1 — Native playback spike (background/lock-screen proof on a real phone)
- [ ] Stage 2 — Shared core extraction
- [ ] Stage 3 — Server mobile readiness (bearer auth, lyrics)
- [ ] Stage 4 — App shell (login, browse, real data)
- [ ] Stage 5 — Native player engine
- [ ] Stage 6 — Rooms + realtime
- [ ] Stage 7 — Parity polish
- [ ] Stage 8 — Signed release APK

APK builds run on GitHub Actions; every stage ends with an installable APK tested on a real device before the next stage starts.

## Related

- Web frontend: [navneetyadav-code/blu3](https://github.com/navneetyadav-code/blu3) (`navneet-perfect` branch)
- Server: [navneetyadav-code/blu3-server](https://github.com/navneetyadav-code/blu3-server) (`navneet-perfect` branch)
- Upstream: [bluwwi/blu3](https://github.com/bluwwi/blu3) — non-commercial, educational; EkSur is a personal project.

## Versioning rule

Every change that produces a new APK bumps both `versionCode` (+1) and `versionName` in `app/build.gradle.kts`, so the phone always shows which build is installed and updates install cleanly over the previous one.

## APK file naming rule

Every APK file is named `EkSur-<version>.apk` (app name followed by version number), e.g. `EkSur-0.1.3-spike.apk`.

## Modes

Two modes: **Solo (default)** — open the app and listen alone, recommendations in Up Next, no room forced. **Room (opt-in)** — create or join a room from the Rooms tab to listen together with sync and chat. Unlike the web app, there is no default/auto-created room.
