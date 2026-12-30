# EkSur release engineering (Stage 8)

## Research notes (2026-12-30)
- Android requires every APK to be signed. Debug builds use a shared
  debug key; a release build must use our own key so updates install
  over the old version and Android trusts it is the same app.
- Losing the signing key means users cannot update in place; they
  would have to uninstall first. The key is therefore custody-critical.
- Play Store (not planned yet) would need an AAB and Play App Signing;
  sideload distribution uses a signed APK directly.
- Target API: Play requires target API 36+ from 2026-08-31. EkSur
  currently targets 35, fine for sideload; raise before any Play move.
- R8 minification shrinks the APK but can break reflection-based code;
  EkSur has none, but it is enabled only with a full phone retest.

## Signing setup
- Keystore: PKCS12, alias `eksur`, generated 2026-12-30.
- Stored only as GitHub Actions secrets (base64 keystore + passwords),
  never committed to the repo (.gitignore blocks *.jks/*.keystore).
- CI decodes the keystore at build time and signs `assembleRelease`.
- Local backup copy must be kept by Navneet offline; if the GitHub
  secrets are lost and no backup exists, in-place updates end.

## Release checklist
1. Bump versionCode (+1) and versionName on every change.
2. CI: unit tests pass, then signed release APK builds.
3. APK name: `EkSur-<version>.apk`, direct download link to Navneet.
4. Phone gate: fresh install, login/guest, play, background, room.
5. Keep the previous APK as rollback.
