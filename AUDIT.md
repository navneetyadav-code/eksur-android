# Blu3 Website + Code Audit — 29 Dec 2026

Live site audited in cloud browser (desktop; mobile layout unverified). Guest "AuditGuest" test rooms 7VDGKO and 26I4FL were created during audit; no chat sent, nobody invited, nothing deleted.

## What works
Guest entry fast, room auto-create, playback starts quickly, search fast/relevant, multi-select add-to-queue, share modal with QR, chat UI complete, custom 404, PWA manifest standalone. Backend tests: 26 pass / 0 fail.

## Major issues (website)
1. "Rooms" button actually means Leave Room; no host controls/room settings discoverable.
2. Join-by-code UI: six unlabeled bottom-clipped boxes, no instructions/submit/close, Escape doesn't close.
3. Up Next mixes queued songs + recommendations; no reorder/remove/added-by UI.
4. Duplicate player (left panel + bottom bar), inconsistent styling; shuffle/repeat only in bottom bar.
5. Like feedback laggy/confusing ("1songs", heart vanishes, Browse state inconsistent).
6. Blank/slow states: chat black void first, Browse artwork blank/slow, /browse nearly empty first paint.
7. Explicit/SEO playlist spam recommended to fresh guest, no explicit marking/filter.
8. Profile exposes internal guest email (...@together.local).
9. Landing Terms/Privacy links black-on-dark, unreadable.
10. No lyrics/sleep timer found in desktop UI; no PWA install prompt seen.

## Minor
Login placeholder-only, no signup/forgot/show-password; search modal no close X; members popover misplaced; Hinglish copy in English UI; green vs blue brand clash; manifest shortcut "Browse songs" points to rooms; /publiclogo.svg path suspect.

## Code audit
Frontend 96 TS/TSX files, 14,502 lines; room page 1,946, usePlayerEngine 911, useRoomSocket 624. Backend 25 files, 4,212 lines; ws/handler 866, playlists 808.
Perfect version uncommitted: frontend 31 modified + 20 untracked; server 11 modified + 4 untracked. GitHub forks are old (21 Dec).
76 `any`, 10 console.log, hardcoded blu3.in links, theme-color #000000 vs page/manifest #05060f (fix decided: #05060f everywhere).
Taste/profile partly localStorage; Next server routes (/api/search, /api-web/lyrics, dormant spotify) block static bundle until moved to blu3-server.

## EkSur decisions locked
Name EkSur, tagline "Ek sur, sab saath", package in.eksur.app, logo D 1+Note in Blu3 colours, tab/theme colour #05060f everywhere.
Pending Navneet decisions: private vs public repo, website rename or app-only, sideload distribution, spike-first.


## Decision 29 Dec 2026 — Queue removed, recommendations only
Navneet decided: no user-managed queue in EkSur. Up Next = recommendations/autoplay only. Search tap = play now (room-wide, host rules TBD); no add-to-queue, reorder, or queue management UI. This simplifies native player queue (pre-fetched recommendation list) and room sync.
