# EkSur (Blu3) Native Android APK — Architecture & Stage-wise Plan

Date: 29 Dec 2026
Status: PLAN — no code changed yet. Each stage ends with a verification gate; next stage starts only when the gate passes on a real phone.

## 1. Goal

A real native Android app (APK/AAB) for Blu3 that:
- Looks and behaves like the current perfect web app (Browse, Rooms, Chat, Library, Liked, lyrics, taste feed)
- Keeps playing in background / lock screen / app swiped from recents (while playing) — the one thing PWA cannot do
- Shows a proper Spotify-style media notification with queue controls
- Reuses existing code maximally; no duplicate UI logic that drifts from web

Non-goals for v1: iOS, Play Store launch, offline downloads, Android Auto. All are designed-for but built later.

## 2. Current system audit (verified 29 Dec 2026)

| Layer | Reality today |
|---|---|
| Frontend | Next.js 16 + React 19, live at blu3.navneetyadav.duckdns.org (Oracle). 66 client components/hooks. PWA manifest + service worker + MediaSession already live. |
| Backend | blu3-server: Hono + better-auth (cookie sessions) + Drizzle/PostgreSQL + WebSocket rooms (ws) + Redis optional. Routes: /api/rooms, /api/playlists, /api/taste, /api/ws-ticket, /api/search, /api/suggest, /api/resolve, /api/resolve-link, /api/audio/:videoId |
| Player | usePlayerEngine.ts (911 lines): dual HTMLAudio elements, direct JioSaavn stream URL from /api/resolve, YouTube iframe fallback, RTT clock-sync + drift correction for room sync |
| Realtime | useRoomSocket.ts (624 lines): playback:play/pause/seek/sync, queue:*, chat:*, clock_sync |
| Git state | Current perfect version is UNCOMMITTED locally + Oracle only (frontend 31 files changed + 20 untracked; server 9 changed + 4 untracked). GitHub forks are the old 21 Dec version. Upstream bluwwi has no native app at all. |
| Server-only bits in frontend | Next API routes: /api/search (proxy), /api-web/lyrics, /api-web/spotify/* (dormant). These block a pure static bundle until moved to blu3-server. |

## 3. Options researched

| Option | UI parity | Background audio | Reuse | Verdict |
|---|---|---|---|---|
| TWA (web APK) | 100% | No — same as PWA | 100% | Rejected: no benefit over existing PWA |
| Capacitor remote-URL shell | 100% | Only with native plugin; WebView JS/socket freezes in background | 100% | Spike only: Capacitor docs say server.url is not for production; offline = blank; store risk |
| **Capacitor 9 bundled SPA + custom Kotlin Media3 plugin** | ~100% (same React components) | **Yes — Media3 MediaSessionService foreground service** | High: components, hooks, taste, recommendations | **RECOMMENDED** |
| React Native / Expo + track-player | Rewrite UI | Yes | Logic only | Rejected: UI rewrite, drift from web, third-party player dependency |
| Full native Kotlin + Compose | Rewrite UI | Yes, best | None | Rejected for v1: biggest cost, two UIs to maintain forever |

Key research facts (Dec 2026):
- Capacitor 9 is current (Node 24+, minSdk 26 / Android 8+, compile/target SDK 37). Play requires target API 36+ since 31 Aug 2026, so Capacitor 9 is safely ahead.
- Android WebView has NO Media Session API and background WebView JS/timers/WebSocket get throttled/frozen. Therefore the player and (for rooms) the socket must live in native code, not in the WebView. This is the single most important design constraint.
- Official Android path: ExoPlayer + MediaSession inside a MediaSessionService declared `foregroundServiceType="mediaPlayback"`, permissions FOREGROUND_SERVICE + FOREGROUND_SERVICE_MEDIA_PLAYBACK (Android 14+). Media3 auto-generates the media notification. Android 17 background-audio hardening makes this effectively mandatory.
- better-auth has an official bearer plugin: sign-in returns `set-auth-token` header; native app stores it in Android Keystore-backed storage and sends `Authorization: Bearer …`. Same session table as web cookies — one login system, no fork.
- Third-party Capacitor audio plugins exist (Capgo native-audio, playlist plugins on Media3 1.11), but for room-sync we need precise control (seek to server timeline, drift correction, queue handoff). Own thin Kotlin plugin = full control, no black box, reusable in future apps. Plugin APIs of third parties are used only as reference.

## 4. Target architecture

```
┌──────────────────────────── Android app (Capacitor 9) ───────────────────────────┐
│  WebView (bundled SPA, same React UI as web)                                      │
│    screens · browse · rooms UI · chat UI · lyrics · taste/recommendations (TS)    │
│         │  typed bridge contract v1 (commands down, events up)                    │
│  Native layer (Kotlin, own plugin "EkSurPlayer")                                   │
│    PlaybackService : MediaSessionService                                          │
│      ExoPlayer (single instance) · queue · audio focus · noisy handling           │
│      media notification + lock screen (Media3 generated)                          │
│    RoomSocket (OkHttp WebSocket) — native, survives background                    │
│    SecureTokenStore (Keystore) · App Links · share target                         │
└──────────────┬───────────────────────────────────┬───────────────────────────────┘
               │ HTTPS REST (Bearer)               │ WSS (ws-ticket, same as web)
        blu3-server (Hono, Oracle) — unchanged contracts, + bearer plugin, + lyrics route
               │
        PostgreSQL · JioSaavn resolve · YouTube fallback metadata
```

Design rules:
1. **Native owns playback truth.** ExoPlayer state is the source of truth; WebView UI renders state events. No second player in JS when running in app (web build keeps HTMLAudio engine behind the same interface).
2. **One player interface, two engines.** `PlayerEngine` TS interface → `WebAudioEngine` (existing code) and `NativeEngine` (bridge). UI/hooks never know which. This is the reusable core.
3. **Native owns the room socket in app.** JS socket freezes in background; native OkHttp socket keeps sync/chat alive and forwards events to UI when visible, applies playback commands directly when not.
4. **Server timeline is king.** Room sync keeps existing RTT clock-sync + drift correction, ported to a shared pure TS module for web and mirrored in Kotlin with identical math + shared test vectors.
5. **Contracts are versioned.** Bridge + REST + WS payloads carry `v:1`; zod schemas on server, generated TS types, Kotlin data classes from same JSON schema. No hand-drifted duplicates.
6. **No secrets in app.** Only public API base URL config; token in Keystore; signing keystore only in GitHub Actions secrets, never in repo.
7. **Reuse ≠ web behaviour (Navneet, 29 Dec 2026).** Reused: taste/recommendation engine, API/socket contracts, auth, sync math, data models, design colours. NOT reused: web navigation, duplicate players, hover/desktop patterns, page-reload flows, web quirks/bugs from the audit. EkSur must feel like a native Android app: bottom navigation, native gestures/back behaviour, native player + notification, background playback, app lifecycle handling.
8. **Config, not hardcode.** API base, package id, app name, feature flags from one config file per environment (dev/staging/prod).

## 5. Repository plan

New private repo `eksur-android` (app) + existing repos stay:
- `blu3` (web) — gains `packages/` shared code extraction in Stage 2 (types, api client, taste, recommendations, sync math)
- `blu3-server` — bearer plugin + lyrics route + contract tests
- `eksur-android` — Capacitor shell, bundled SPA build, Kotlin plugin, GitHub Actions CI (debug APK per push, signed release APK/AAB per tag)

First, before any of this: commit the current perfect web+server code to the forks (Stage 0). Building an app on uncommitted code is how versions get lost.


## 6. Stage-wise plan with verification gates

Rule for every stage: build → automated tests → install on Navneet's realme → manual checklist → only then next stage. If a gate fails, we debug that stage, not pile on the next.

### Stage 0 — Freeze the perfect version (foundation)
Work: commit current frontend + server changes on a named branch, tag `web-v1-perfect`, push. SCOPE CORRECTION (Navneet, 29 Dec 2026): we are making the app, NOT improving the website — no website fixes, no site redeploy in Stage 0; the freeze exists only as the app's reusable baseline. Tab colour #05060f applies to the app (and only later to web if he asks).
Gate: fresh clone builds (`bun install && bun run build`), live site 200, login + room + play verified. Rollback point exists.

### Stage 1 — Native playback spike (prove the hard part first)
Work: throwaway Capacitor 9 shell (remote URL allowed ONLY here) + minimal Kotlin Media3 service: play one hardcoded JioSaavn stream, pause/next from notification, lock screen controls.
Gate on real phone: screen lock 30 min continuous play; switch apps; swipe from recents while playing (must keep playing via foreground service); Bluetooth/headphone pause; incoming call duck/pause; battery screen shows sane usage. If this fails on realme (OEM killing), we learn it in days, not after building everything.

### Stage 2 — Shared core extraction (reusable code)
Work: extract from web into shared packages: API client (cookie mode web / bearer mode app), types + zod contracts, taste + recommendations (pure TS), sync math, PlayerEngine interface with WebAudioEngine adapter. Web app must behave identically after refactor.
Gate: web build + typecheck green, live deploy, full manual regression (browse, room sync two devices, chat, lyrics, liked). Unit tests for sync math + taste scoring added here.

### Stage 3 — Server mobile readiness
Work: enable better-auth bearer plugin (`requireSignature: true`), move lyrics route into blu3-server, CORS for app origin, ws-ticket works with bearer, rate limits unchanged, contract tests (REST + WS payload snapshots).
Gate: curl proof — sign-in returns set-auth-token; bearer call to /api/rooms works; cookie web login still works; ws-ticket + socket join with bearer works. No web regression.

### Stage 4 — Bundled SPA shell
Work: Vite SPA reusing shared components (routing: browse/room/login), absolute API base config, Capacitor 9 Android project, app icon/splash from existing Blu3 assets, package id `in.eksur.app`, minSdk 26, target SDK 37, debug signing, GitHub Actions debug APK artifact on every push.
Gate: APK installs on realme, opens to login, email/password + guest login work, browse/search/liked/playlists load real data. No player yet (or web engine) — this gate is UI+auth+data only.

### Stage 5 — Native player engine (the heart)
Work: Kotlin EkSurPlayer plugin — PlaybackService (MediaSessionService), single ExoPlayer, queue (setQueue/playAt/next/prev/seek), metadata + artwork, audio focus, becoming-noisy, sleep timer native, state events to JS (position throttled 2/s, track change, buffering, error with typed codes). NativeEngine TS adapter implements same PlayerEngine interface. YouTube-fallback tracks: resolve must return direct audio; if only YouTube, show honest in-app message + skip option (never silent stall).
Gate: solo listening full checklist — play/pause/seek/next/prev/shuffle/repeat, background 30 min, lock screen, notification queue, swipe-recents, call interruption, network drop/recover, gapless-ish next (preload), seek accuracy ±300ms. Compare against web behaviour list.

### Stage 6 — Rooms + realtime native
Work: native OkHttp WebSocket with ws-ticket, reconnect backoff + jitter, clock-sync port, drift correction (seek only if drift > 800ms, rate-nudge if 250–800ms — tune from web values), host/guest rules identical to web, chat events forwarded to UI, chat notification when background (POST_NOTIFICATIONS runtime permission), presence heartbeat native.
Gate: two-device sync test (app + web, app + app): join, queue add/reorder/remove, host pause/seek reflects <1s, drift stays <500ms over 10 min, background guest stays in sync, chat arrives in background with notification, reconnect after airplane mode.

### Stage 7 — Polish parity
Work: lyrics in app, taste sync, recommendations/autoplay (native queue refill callback to JS when foreground; pre-fetched radio queue when background), deep links (room invite link opens app — App Links with assetlinks.json), share room code, settings (audio quality auto/320, vibe mode), error/empty/offline states, accessibility (talkback labels, touch targets), performance pass (cold start, list scroll, image cache).
Gate: side-by-side parity checklist web vs app, every screen; cold start <2.5s on realme; no jank in browse scroll; invite link from WhatsApp opens correct room.

### Stage 8 — Release engineering
Work: release keystore (generated once, stored in password manager + GitHub secrets base64), signed APK (sideload/share) + AAB (future Play), versioning scheme, R8/minify + resource shrink, crash logging (self-hosted or logcat-export; no training-data SDKs), in-app update check against Oracle version file, privacy policy page update, README + architecture docs.
Gate: signed release APK installs over debug (same package, upgrade path), fresh install login+play, APK size reported, CI green end-to-end from tag, rollback APK kept.

### Later (designed-for, not v1)
Offline downloads (Media3 DownloadManager), Android Auto (MediaLibraryService), Play Store submission (target API already compliant; content policy review needed for JioSaavn source — personal distribution first), iOS (Capacitor shell reuse; AVFoundation player plugin), home-screen widget.

## 7. Verification & debugging system

- **Every stage**: automated (typecheck, unit, contract, lint) + device checklist with pass/fail recorded in stage notes. No "lagbhag ho gaya".
- **Structured logging**: one tag scheme (`BLU3/Player`, `BLU3/Socket`, `BLU3/Auth`) in logcat + JS console bridge; log level config; never log tokens/stream URLs full.
- **Debug screen** (hidden, long-press version): app version, bridge contract version, player state, socket state, last error code, clock offset, drift ms. Makes remote debugging with screenshots possible.
- **Error taxonomy**: typed codes (NET_*, AUTH_*, PLAYER_*, SOCKET_*, RESOLVE_*) shown in UI with retry, mapped in one table.
- **Test matrix**: realme (primary), one emulator API 26 (min), one emulator API 37 (target), web regression each server change.
- **CI**: GitHub Actions — web build, server tests, Android lint + unit + debug APK artifact; release workflow on tag only.

## 8. Risks & honest limits

1. JioSaavn unofficial API can break/block anytime — same as web today; resolve layer stays server-side so fixes deploy without app update.
2. YouTube-only tracks cannot play in native background player (iframe restriction). Mitigation: stronger JioSaavn matching server-side; honest skip UI.
3. OEM battery killers (realme/ColorOS) can still kill foreground service under aggressive settings — Stage 1 tests exactly this; in-app battery-optimization guidance if needed.
4. Autoplay recommendations currently run in host browser tab; in app, radio queue must be pre-fetched so background playback never starves.
5. Play Store policy risk due to music source licensing — v1 is personal/sideload distribution; Play decision separate.
6. Licence: upstream Blu3 is custom non-commercial educational licence — keep personal/non-commercial, credit upstream.

## 9. Decisions needed from Navneet before Stage 0/1

1. ~~Package id + app name~~ DECIDED 29 Dec 2026: **EkSur** — "Ek sur, sab saath", package `in.eksur.app`. Availability check: no current Play Store/GitHub music app by this name; an old Indian music service Eksur (2010 company, Jalandhar) wrapped up years ago and the company is struck off, so name is effectively free for personal use; formal trademark search still pending before any commercial/Play launch.
2. Commit perfect code to public forks, or new private repos? (recommend private for app; forks already public)
3. Distribution: sirf apne + doston ke phone (sideload APK) — confirm, Play baad me
4. Stage 1 spike first (recommended) vs seedha full build

## 10. Effort shape (relative, not a promise)

Stage 0: small. Stage 1 spike: small-medium. Stage 2–3: medium. Stage 4: medium. Stage 5–6: large (heart). Stage 7–8: medium. Total is a multi-session build with a gate after each stage — exactly so debugging stays stage-local.


## Decision 29 Dec 2026 — Queue removed, recommendations only
Navneet decided: no user-managed queue in EkSur. Up Next = recommendations/autoplay only. Search tap = play now (room-wide, host rules TBD); no add-to-queue, reorder, or queue management UI. This simplifies native player queue (pre-fetched recommendation list) and room sync.


## Feature 29 Dec 2026 — Share/import from YouTube & Spotify
Navneet: sharing any playlist or music video from YouTube/Spotify should play in EkSur. Android share target (ACTION_SEND) + paste-link: YouTube video/playlist, Spotify track/playlist/album links resolve via existing server resolve-link/import (Spotify embed scrape + YouTube playlist fetch already in blu3-server) to playable tracks; single song plays now, playlist becomes the session list feeding recommendations (no user queue). Verification: share from YouTube app and Spotify app on realme, link paste, broken/private link error state.
