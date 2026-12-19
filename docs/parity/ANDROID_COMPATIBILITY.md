# Android Compatibility Report — VSCodroid

| Area | Status / Behavior | Design Mitigation |
|---|---|---|
| **Android API Levels** | `minSdk = 24`, `targetSdk = 37`, `compileSdk = 37` | Standard AndroidX/Compose APIs with no deprecated broad storage permissions |
| **Executable Restrictions (W^X)** | Android 10+ (API 29+) forbids executing binaries downloaded into writable `filesDir` | Only uses Android-provided `/system/bin/sh` with timeouts and pure-Kotlin workspace/Git/syntax engines; native toolchains (Node/Python/Git/clang) must ship inside `jniLibs` / Play Asset Packs with proper SELinux context |
| **ARM64 Packaging** | Target ABI `arm64-v8a` | Pure Kotlin/Compose runs on all ABIs (`arm64-v8a`, `x86_64`, etc.) |
| **Storage Access Framework** | Shared storage cannot be accessed as a raw POSIX path | Uses `ActivityResultContracts.OpenDocumentTree` with `takePersistableUriPermission` and zero broad storage permissions |
| **Soft Keyboard & Extra Keys** | Mobile keyboards omit `Ctrl`, `Alt`, `Esc`, `Tab`, and brackets | `windowSoftInputMode="adjustResize"` plus tactile 48dp `ExtraKeyRow` above IME |
| **External Bluetooth Keyboards** | Hardware shortcuts (`Ctrl+P`, `Ctrl+S`, `Ctrl+Shift+P`, `Ctrl+B`, `Ctrl+J`) | Mapped in Compose `onPreviewKeyEvent` inside the IDE shell |
| **Responsive Layouts** | Compact phones, large phones, foldables, tablets, landscape | `BoxWithConstraints` switches between compact drawer/bottom panel and tablet split NavigationRail + docked Sidebar |
| **WebView Security (Preview)** | Local HTML/Markdown preview | `allowFileAccess = false`, `allowContentAccess = false`, `javaScriptEnabled = false` by default (optional toggle for HTML preview), `mixedContentMode = NEVER_ALLOW` |
| **Memory & Battery** | 4 GB and 8 GB devices | Lazy file loading, capped undo stack (60 states/file), capped terminal output buffer (500 lines/session), zero background daemons when idle |
| **Background Lifecycle** | Android kills idle background processes | Auto-saves dirty buffers and persists settings/workspace state on `onStop` |
| **Network Permissions** | Optional Open VSX API lookup | Only declares normal permissions `INTERNET` and `ACCESS_NETWORK_STATE`; works completely offline otherwise |
| **Accessibility / TalkBack** | Screen readers and touch targets | 48dp minimum interactive sizes, semantic `contentDescription` on all icons, `testTag` on primary controls, `sp` font scaling |
