# Release Readiness — VSCodroid

## Checklist
- [x] Unique `applicationId`: `com.aistudio.vscodroid.kxrqvn`
- [x] Synced launcher label & `metadata.json`: `VSCodroid`
- [x] Custom adaptive launcher icon (PNG mipmaps + 66dp foreground + `#0D1117` background)
- [x] Bundled local Google Fonts (`Inter` + `JetBrains Mono`)
- [x] Edge-to-edge layout + `adjustResize` + `WindowInsets.safeDrawing`
- [x] Zero broad storage permissions (SAF `OpenDocumentTree` & `CreateDocument` for import/export)
- [x] Unused dependencies commented out to minimize APK size
- [x] Signing configs preserved untouched for CI/upload credentials
- [x] Unit & Robolectric test suite verified
- [ ] Physical Android 10–15 device testing checklist (4 GB & 8 GB ARM64 phone + tablet) — required prior to Play Store rollout
- [ ] Release keystore env vars (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) — supplied by publisher in CI
