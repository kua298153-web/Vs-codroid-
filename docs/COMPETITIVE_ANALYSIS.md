# Competitive Analysis — Android Development Environments (2026)

| Capability | Acode | AndroidIDE | Spck Editor | Termux | VSCodroid (This App) |
|---|---|---|---|---|---|
| **Core Model** | Web/Code editor + optional Alpine proot terminal | Heavy native Android/Gradle IDE | Frontend HTML/CSS/JS editor + Git | Full Linux CLI (no GUI) | Modular native Kotlin/Compose IDE |
| **Startup & RAM Footprint** | Moderate | Very High (6–8 GB+ recommended) | Low–Moderate | Very Low | Low (zero idle daemons) |
| **Multi-Tab & Split Editor** | Yes | Yes | Tabs | Multiplexer (tmux) | Yes (Split on tablets + Go-to-Line) |
| **Syntax Highlighting** | 100+ langs (Ace/CodeMirror) | Java/Kotlin/XML strong | Web langs strong | CLI editors (vim/nano) | 15+ langs (nativeCompose SpanStyle) |
| **Smart Editing (pairs, indent, snippets, autocomplete)** | Yes | Yes (Java/XML) | Yes (Web) | Depends on editor | Yes (auto-pairs, indent, inline completions, snippets) |
| **Real Terminal** | Alpine proot | Gradle shell | None | Full Linux PTY (`pkg`) | Built-ins + guarded `/system/bin/sh` (stdout/stderr/exit code/cancel) |
| **Git Workflow** | CLI / plugins | CLI | Strong GUI Git | CLI (`git`) | Offline pure-Kotlin Git (`.vscodroid_git`) + merge conflict markers + stash/diff |
| **Built-in API / JSON Tools** | Via plugins | Limited | Limited | Via `curl`/`jq` | Native OkHttp REST API Tester + JSON Toolkit |
| **Live HTML/Markdown Preview** | Yes | Layout preview | Strong | None | Sandboxed WebView (JS off by default) |
| **SAF & ZIP Project Export** | Yes | Project folders | ZIP/Git | Storage symlinks | SAF `OpenDocumentTree` import + real `.zip` export |
| **Extensions Registry** | 250+ Acode plugins | Limited | None | `pkg` ecosystem | Live Open VSX HTTPS search + honest Android compat ratings |
| **Native Compiler Toolchains** | Via Alpine `apk` | Bundled JDK/Gradle | None | Full `pkg` toolchains | Honest device probe (`ToolchainManager`) — no fake installs |

## VSCodroid Differentiation Strategy
1. **Zero-bloat native reliability**: Opens immediately on 4 GB phones without spinning up Node.js or proot containers.
2. **Integrated Dev Workbench**: Combines editor + diagnostics + Git + terminal + REST API tester + JSON tools + Markdown/HTML preview + ZIP backup in one cohesive Material 3 workspace.
3. **Radical Honesty**: Clearly separates real working tools from capabilities requiring native ARM64 runtimes, native Git/SSH, or Firebase AI Logic.
