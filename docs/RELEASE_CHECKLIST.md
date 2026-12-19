# Release Checklist — VSCodroid

- [x] Unique `applicationId`: `com.aistudio.vscodroid.kxrqvn`
- [x] Launcher `app_name` synced with `metadata.json`: `VSCodroid`
- [x] Custom adaptive launcher icon (PNG mipmaps + 66dp safe-zone foreground + `#0D1117` background)
- [x] Bundled local Google Fonts (`Inter` + `JetBrains Mono`) via `font-util`
- [x] Edge-to-edge enabled with `WindowInsets` safe handling and `adjustResize`
- [x] Minimum 48dp touch targets and accessibility `contentDescription` labels
- [x] Zero broad storage permissions; SAF `OpenDocumentTree` folder import
- [x] Sandboxed WebView preview (file access disabled, no exposed JS bridge)
- [x] Zero hardcoded secrets or API keys
- [x] Firebase setup declined respected (`AiRepository` placeholder + clear in-app notice)
- [x] Unit tests for syntax, diagnostics, diff, formatter, outline, Git, terminal, and path traversal
- [ ] Physical device verification on Android 10–15 (4 GB / 8 GB ARM64, phone & tablet) — pending hardware
- [ ] Release keystore signing via CI env vars (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`)
