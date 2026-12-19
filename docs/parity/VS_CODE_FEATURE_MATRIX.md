# VS Code Feature-Parity Matrix — VSCodroid (Android)

> **Environment Note:** This project is built inside the AI Studio Android Build environment as a standalone Kotlin + Jetpack Compose Android IDE (`com.aistudio.vscodroid.kxrqvn`). Reference upstream baselines are `rmyndharis/VSCodroid` and `microsoft/vscode` (Code - OSS).

## Status Legend
- `IMPLEMENTED_AND_TESTED` — Implemented in app source with unit test coverage.
- `IMPLEMENTED` — Implemented and functional in app source.
- `PARTIALLY_IMPLEMENTED` — Core workflow implemented; advanced runtime requires external native toolchain.
- `ANDROID_ADAPTATION_REQUIRED` — Requires SAF, NDK, or Android-specific runtime adaptation.
- `PROPRIETARY_OR_LICENSE_RESTRICTED` — Proprietary Microsoft service/marketplace API.
- `NOT_FEASIBLE_WITH_CURRENT_ARCHITECTURE` — Cannot run natively inside sandboxed Android APK without external ARM64 server tarball / root / container.

| Feature | Subsystem | Upstream Source Area | App Implementation | Status | Notes |
|---|---|---|---|---|---|
| Activity Bar / Adaptive Nav Rail | Workbench | `src/vs/workbench/browser/parts/activitybar` | `ui/components/ActivityBar.kt` | IMPLEMENTED | Switches to NavigationRail on tablets/landscape |
| Primary Side Bar (Explorer/Search/Git/Debug/Extensions/AI) | Workbench | `src/vs/workbench/browser/parts/sidebar` | `ui/screens/SidebarPanel.kt` | IMPLEMENTED | Collapsible drawer on phones, docked pane on tablets |
| Multi-Tab Editor & Split Editor Groups | Workbench | `src/vs/workbench/browser/parts/editor` | `ui/components/EditorPane.kt` | IMPLEMENTED | Open, pin, dirty dot, close, split vertical/horizontal |
| Breadcrumbs & Symbol Outline | Workbench | `src/vs/workbench/contrib/outline` | `data/SymbolExtractor.kt` | IMPLEMENTED_AND_TESTED | Parses classes, functions, structs, headings, JSON keys |
| Problems Panel (Live Diagnostics) | Workbench | `src/vs/workbench/contrib/markers` | `data/DiagnosticsEngine.kt` | IMPLEMENTED_AND_TESTED | Bracket balance, JSON validation, TODO/FIXME, trailing space |
| Output, Debug Console & Test Explorer | Workbench | `src/vs/workbench/contrib/output` | `ui/components/BottomPanel.kt` | IMPLEMENTED | Real logs from task runner, Git, diagnostics, and tests |
| Command Palette (`Ctrl+Shift+P`) & Quick Open (`Ctrl+P`) | Workbench | `src/vs/workbench/contrib/quickaccess` | `ui/components/CommandPaletteSheet.kt` | IMPLEMENTED | Fuzzy-filtered commands and workspace files |
| Status Bar | Workbench | `src/vs/workbench/browser/parts/statusbar` | `ui/components/StatusBar.kt` | IMPLEMENTED | Branch, diagnostics counts, cursor Ln/Col, encoding, language, theme |
| Syntax Highlighting (15+ languages) | Editor | `src/vs/editor/common/languages` | `data/SyntaxHighlighter.kt` | IMPLEMENTED_AND_TESTED | Kotlin, Java, Python, JS/TS, HTML, CSS, JSON, YAML, XML, MD, SQL, SH, C/C++, Go, Rust |
| Real Undo/Redo Stack | Editor | `src/vs/editor/common/model` | `viewmodel/IdeViewModel.kt` | IMPLEMENTED_AND_TESTED | Per-file undo/redo history stacks |
| Find & Replace + Multi-File Search | Editor | `src/vs/workbench/contrib/search` | `data/WorkspaceRepository.kt` | IMPLEMENTED_AND_TESTED | Case-sensitive & regex-capable search across workspace |
| Unified Diff Viewer | Editor | `src/vs/editor/browser/widget/diffEditor` | `data/DiffEngine.kt` + `ui/components/DiffView.kt` | IMPLEMENTED_AND_TESTED | Line-level LCS diff against HEAD / staged snapshots |
| Code Formatting & Quick Fixes | Editor | `src/vs/editor/contrib/format` | `data/CodeFormatter.kt` | IMPLEMENTED_AND_TESTED | JSON pretty-print, brace indentation, trailing whitespace trim |
| Code Folding / Word Wrap / Line Numbers / Minimap toggle | Editor | `src/vs/editor/browser/view` | `ui/components/EditorPane.kt` | IMPLEMENTED | Persisted in settings store |
| Integrated Terminal (Real Android Shell + Workspace Builtins) | Terminal | `src/vs/workbench/contrib/terminal` | `data/TerminalEngine.kt` | IMPLEMENTED_AND_TESTED | Multi-tab sessions, history, env vars, `ProcessBuilder("/system/bin/sh")`, workspace cmds |
| Real PTY (`xterm-256color` + tmux) | Terminal | `src/vs/platform/terminal/node` | Documented ARM64 native requirement | ANDROID_ADAPTATION_REQUIRED | Full PTY requires bundled native `libpty.so`/tmux binary via AAB pack |
| Git Local Snapshot Engine (init/status/add/commit/branch/stash/diff/log) | Source Control | `extensions/git` | `data/GitRepository.kt` | IMPLEMENTED_AND_TESTED | Persisted in `.vscodroid_git` inside workspace; no external binary required |
| Git Remote Push/Pull/Clone/SSH | Source Control | `extensions/git` | Requires native `git` + OpenSSH | ANDROID_ADAPTATION_REQUIRED | Native ARM64 `git`/`ssh` binaries not bundled in template APK |
| Build Tasks (`tasks.json`) & Launch Configs (`launch.json`) | Build/Debug | `src/vs/workbench/contrib/tasks` | `data/TaskRunner.kt` | IMPLEMENTED | Executes workspace commands, validation checks, and step trace runner |
| Live HTML & Markdown Preview | Preview | `extensions/markdown-language-features` | `ui/components/PreviewPane.kt` | IMPLEMENTED | Sandboxed Android WebView (file access disabled, localhost/in-memory HTML) |
| Open VSX Extension Browser & Compatibility Matrix | Extensions | `src/vs/workbench/contrib/extensions` | `data/ExtensionRepository.kt` | IMPLEMENTED | Live Open VSX HTTPS search via OkHttp + offline compatibility catalog |
| Native VSIX Execution / Node Extension Host | Extensions | `src/vs/workbench/services/extensions` | Documented upstream Node runtime | NOT_FEASIBLE_WITH_CURRENT_ARCHITECTURE | Requires embedded Node.js v24 + Code-OSS server tarball |
| Microsoft Marketplace API | Extensions | N/A | N/A | PROPRIETARY_OR_LICENSE_RESTRICTED | Must use Open VSX; Microsoft Marketplace restricted to official VS Code |
| Storage Access Framework (Folder Import/Export) | Android | N/A | `MainActivity.kt` (`OpenDocumentTree`) | IMPLEMENTED | Persistent URI permissions for user-selected directories |
| Extra Keyboard Row (`Ctrl`, `Alt`, `Shift`, `Tab`, `Esc`, Arrows, Brackets) | Android | N/A | `ui/components/ExtraKeyRow.kt` | IMPLEMENTED | Tactile 48dp touch targets above soft keyboard |
| Themes (Dark+, Light+, High Contrast, Tokyo Night, Nord, One Dark) | Appearance | `src/vs/workbench/services/themes` | `ui/theme/IdeThemes.kt` | IMPLEMENTED | Instant switch persisted across launches |
| AI Coding Assistant | AI | `src/vs/workbench/contrib/chat` | `data/AiRepository.kt` | PARTIALLY_IMPLEMENTED | Routed via `AiRepository` interface with labeled placeholder (Firebase declined) |
| Local Language Servers (Pylance/clangd/tsserver) | Languages | `src/vs/editor/common/languages` | Local AST/regex analysis | ANDROID_ADAPTATION_REQUIRED | Full LSP daemons require ARM64 runtime toolchains |
| Full Code-OSS Node Server / Monaco WebView | Core | `src/vs/server` | Native Compose IDE engine | NOT_FEASIBLE_WITH_CURRENT_ARCHITECTURE | This build environment compiles the standalone Kotlin/Compose project |
