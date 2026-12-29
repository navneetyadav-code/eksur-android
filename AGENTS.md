# EkSur engineering rules

Set by Navneet, 2026-12-30.

## Approach to every error or instruction
1. Do not attempt a fix or act on an instruction without context.
2. Collect context first: read the code, check memory/plan, search the web when the cause is not proven locally.
3. Find the major (root) cause and verify it before changing anything.
4. Fix that cause — not the symptom.
5. Then re-audit the whole app/website for errors, broken features, bad logic, and bad engineering.
6. Fix what the audit finds, re-run the audit, and loop until clean.

## Standing rules
- Every change bumps versionCode (+1) and versionName.
- APK file name: `EkSur-<version>.apk`, always delivered with a direct download link.
- Solo mode is the default; Room is opt-in. No default/auto-created room.
- No user-managed queue. Up Next is recommendations only.
- Reuse means logic/contracts/colours, never web behaviour.
- Verify before claiming: build, tests, CI, and phone proof where the change is visible.
