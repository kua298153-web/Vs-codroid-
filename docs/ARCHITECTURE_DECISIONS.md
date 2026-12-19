# Architecture Decision Record (ADR-001) — VSCodroid Engine Strategy

## Status
Accepted — **Option A+ / Modular Native Android IDE**

## Context
The transformation mission evaluated three possible architectures:
1. **Option A — Improved Native Kotlin/Compose IDE**: Retain the native Android app, upgrade editor, language intelligence, terminal, Git, toolchains, developer tools, and adaptive Material 3 UX.
2. **Option B — Full Hybrid Code-OSS / Node.js Server**: Embed a compiled ARM64 Code-OSS server + Node.js runtime and host Monaco Workbench in a `WebView`.
3. **Option C — Modular Hybrid (Native Shell + WebView Sub-Components)**: Native Android UI shell with sandboxed `WebView` components for preview/rich views and optional external/on-demand ARM64 runtimes.

## Decision Matrix

| Criterion | Option A (Native Compose) | Option B (Full Code-OSS Server) | Option C (Selected: Native + Hardened WebView + Runtime Probe) |
|---|---|---|---|
| **Buildability in current environment** | High (clean single-APK Gradle build) | Blocked (cannot bundle/build ARM64 Node.js + Code-OSS server tarball here) | High (builds and tests cleanly today) |
| **Startup time & 4 GB RAM footprint** | Excellent (<150 MB PSS typical) | Heavy (350–800 MB+ RAM with Node + Chromium WebView) | Excellent |
| **Offline reliability** | 100% local zero-daemon | Requires localhost HTTP/WebSocket daemon | 100% local zero-daemon |
| **Touch & phone ergonomics** | Native Compose touch targets & IME | Desktop UI shrunk onto phone unless heavily patched | Best native phone + tablet layout |
| **Security surface** | Minimal (no localhost server, no exposed JS bridge) | Larger (local HTTP server, token auth, arbitrary Node extension code) | Minimal (WebView strictly sandboxed, zero JS bridge) |
| **Full VS Code extension execution** | Not natively supported | Supported for pure-JS/compatible extensions | Open VSX discovery + honest compatibility matrix |

## Decision
Adopt **Option C (Modular Native-First Architecture)**:
- Keep **Kotlin + Jetpack Compose + Material 3** as the core IDE shell, editor, terminal UI, Git UI, API tester, JSON tools, and settings.
- Use **hardened sandboxed Android `WebView`** strictly for Markdown/HTML live preview (`allowFileAccess = false`, no JS bridge).
- Probe real **native device runtimes** (`ToolchainManager`) instead of faking toolchains or embedding unlicensed/unbuildable multi-hundred-MB binaries.
- Keep `AiRepository` provider-independent so Firebase AI Logic can be plugged in cleanly if the user later enables Firebase.

## Honest Trade-off
Full upstream Code-OSS Node.js extension host execution (`tsserver`, `eslint` worker, `pyright`) cannot run inside this pure Kotlin APK without an external ARM64 Node.js + Code-OSS server bundle. This is documented transparently across the UI and docs rather than masked with fake status badges.
