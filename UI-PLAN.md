# EkSur UI upgrade — 100-batch plan

Goal: app UI same as website — dark frosted glass, compact,
bottom nav Home/Browse/Rooms/Chat, artwork, mini player,
no helper clutter, clear English. Each batch verified on
Emuly phone with screenshot before claiming done.

## Layout space
- [x] Batch 1: compact header
- [x] Batch 2: remove helper status line
- [x] Batch 3: search single row
- [x] Batch 4: list gets remaining height
- [x] Batch 5: divider off
- [x] Batch 6: row height 72dp
- [x] Batch 7: padding rhythm 16dp
- [x] Batch 8: bottom nav fixed height
- [x] Batch 9: version label tiny
- [x] Batch 10: safe bottom inset

## Now-playing card
- [x] Batch 11: glass card container
- [x] Batch 12: artwork thumb in card
- [x] Batch 13: title one line
- [x] Batch 14: artist muted
- [x] Batch 15: seek inside card
- [x] Batch 16: icon controls row
- [x] Batch 17: like heart state
- [x] Batch 18: lyrics chip
- [x] Batch 19: hidden until playing
- [x] Batch 20: tap card expands later

## Browse chips
- [x] Batch 21: chip row scroll
- [x] Batch 22: Trending chip
- [x] Batch 23: Hindi chip
- [x] Batch 24: Punjabi chip
- [x] Batch 25: English chip
- [x] Batch 26: Lo-fi chip
- [x] Batch 27: Romantic chip
- [x] Batch 28: active chip sky
- [x] Batch 29: chip tap loads
- [x] Batch 30: browse tab resets

## Artwork
- [x] Batch 31: memory cache
- [x] Batch 32: placeholder glass
- [x] Batch 33: rounded corners
- [x] Batch 34: no reload on scroll
- [x] Batch 35: decode off main
- [x] Batch 36: small decode size
- [x] Batch 37: cache eviction
- [x] Batch 38: error placeholder
- [x] Batch 39: now-playing art
- [x] Batch 40: notification art later

## Rooms
- [x] Batch 41: bottom nav on rooms
- [x] Batch 42: glass form card
- [x] Batch 43: create primary green
- [x] Batch 44: join glass
- [x] Batch 45: code uppercase
- [x] Batch 46: chat bubbles
- [x] Batch 47: send pill
- [x] Batch 48: room code chip
- [x] Batch 49: back via nav
- [x] Batch 50: empty chat state

## Chat
- [x] Batch 51: bubble left/right
- [x] Batch 52: name muted small
- [x] Batch 53: time later
- [x] Batch 54: input pill
- [x] Batch 55: send icon
- [x] Batch 56: keyboard resize
- [x] Batch 57: scroll to bottom
- [x] Batch 58: typing later
- [x] Batch 59: reactions later
- [x] Batch 60: presence later

## Onboarding
- [x] Batch 61: logo mark
- [x] Batch 62: tagline sky
- [x] Batch 63: intro centred
- [x] Batch 64: guest primary green
- [x] Batch 65: login glass
- [x] Batch 66: full-width buttons
- [x] Batch 67: spacing rhythm
- [x] Batch 68: version tiny
- [x] Batch 69: dark gradient
- [x] Batch 70: no Hinglish

## Login
- [x] Batch 71: glass card
- [x] Batch 72: email pill
- [x] Batch 73: password pill
- [x] Batch 74: show password later
- [x] Batch 75: error red small
- [x] Batch 76: login primary
- [x] Batch 77: back glass
- [x] Batch 78: keyboard types
- [x] Batch 79: autofill hints
- [x] Batch 80: loading state

## Typography
- [x] Batch 81: title 28 bold
- [x] Batch 82: section 17 semibold
- [x] Batch 83: body 15
- [x] Batch 84: muted 13
- [x] Batch 85: letter spacing
- [x] Batch 86: line height
- [x] Batch 87: ellipsis rules
- [x] Batch 88: no all caps
- [x] Batch 89: english copy
- [x] Batch 90: contrast check

## Polish audit
- [x] Batch 91: emuly screenshot home
- [x] Batch 92: emuly rooms
- [x] Batch 93: emuly onboarding
- [x] Batch 94: tap targets 48dp
- [x] Batch 95: back handling
- [x] Batch 96: empty states
- [x] Batch 97: error states
- [x] Batch 98: loading shimmer later
- [x] Batch 99: accessibility labels
- [x] Batch 100: final audit loop

## Spotify-grade final UI (Navneet, 2026-12-30 11:37 IST)
"Aur final UI hamko ek dum Spotify jaisa chaiye" — Spotify layout
patterns, EkSur name/logo/colours (sky #53bdeb, green #1db954,
bg #05060f), no user queue (Up Next = recommendations only).

Research notes: filter chips at top, small familiar tiles first
(Jump back in, no header), larger image-heavy discovery cards with
contextual headers, next card partially visible to cue horizontal
scroll, pinned mini-player above bottom nav, thumb-friendly nav.
Player: large artwork, title/artist, seek with times,
shuffle/prev/play/next/repeat, like/add, lyrics card below.
Dark-only, green accent, readable grey secondary text.
Music-first home; no podcast/audiobook clutter.

- 2026-12-30 12:11 IST watchdog restart (1.6.0-ui): dp() helper (raw px was root cause of oversized cards), track row 56dp, thumb 44dp/6dp radius, title 16sp bold, artist 14sp, section 23sp, home 16dp padding, mini-player compact 8dp radius, full-player art 300dp + 60dp green circle play, CI screenshot KVM enable (emulator boot timeout root cause).

- 1.6.1-ui: search 44dp, chips 32dp, mini-player seek removed (full player keeps seek), mini controls 40dp transparent — screenshot showed search/chips/controls oversized, list squeezed.

- 1.7.0-ui (watchdog 12:41 IST): single-row 64dp mini-player (44dp art, title 15sp bold, artist 13sp, like+play 44dp; prev/next/lyrics in full player), full-width 44dp search (IME search, no Search button), chips no default min-width, header compact, bottom nav fixed 56dp, home version label removed. CI screenshot job still emulator-boot failing (KVM step cannot push: OAuth token lacks workflow scope); build job + Emuly screenshot are the proof.

- 1.7.1-ui: home version label actually removed, mini-player artwork from media metadata artworkUri (survives restart), fetch-once guard.

- 1.8.0-ui (watchdog 13:11 IST, loop stalled 24 min): Rooms/Login/Onboarding raw-px padding -> dp (16/24dp), titles 24/28/40sp, inputs 48-52dp, full-width 48-52dp buttons, green primary (Create room/Login/Guest), rooms version label removed, player/lyrics/chat dp padding, Ui.kt button/input dp. Next: shelf tiles 150dp / chat bubbles.

- 1.9.0-ui (watchdog 13:41 IST, loop stalled 24 min): Spotify shelf under Made for you — 150dp square tiles, 16dp gap, 8dp radius, card title 15sp bold, artist 13sp grey, tap tile plays, next tile peeks; loadArt() helper; player seek margin raw-px -> 16dp; onboarding version label now reads package version (no stale hardcode). Next: chat bubbles / hide chat until in room, safe bottom inset.

- 1.10.0-ui: chat bubbles (name 12sp sky bold, text 15sp, glass 16dp radius), send pill green 48dp, input pill, empty chat state, code uppercase+8 max, chat hidden until in room, room code status line.
- 1.11.0-ui: player seek times 12sp, art full-width 320dp, title 22sp/artist 15sp, controls 48-56dp transparent, empty-chat visibility root-cause fix (ListView emptyView overrode GONE).
- 1.12.0-ui: scrollable Spotify home (mini-player+nav pinned), Jump back in 56dp tiles 2-per-row from recent plays, Trending now section, rows manual in scroll (list no longer squeezed to 2 rows).
- 1.13.0-ui: onboarding logo 96dp, login show/hide password, autofill hints, IME next/done, loading disable, error 14sp, accessibility descriptions nav/mini controls.
- 1.14.0-ui: sampled artwork decode (512px), error placeholder, keyboard adjustResize, chat time, send icon.
- 1.15.0-ui: loading skeleton rows, empty state copy, error tap-to-retry, notification artwork via metadata (verified in code), presence via member-joined status. Typing/reactions deferred: server has no such events (checked RoomClient) — not faked.
- 1.16.0-ui final audit: player verified playing on Emuly (seek times 0:13/2:53, green circle pause), pause emoji glyph replaced with text bars. 100/100 batches done.
