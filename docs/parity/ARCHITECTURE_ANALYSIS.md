# Architecture Analysis — VSCodroid Android IDE

## 1. Upstream Reference Architecture (`rmyndharis/VSCodroid` + `microsoft/vscode`)
The upstream `rmyndharis/VSCodroid` repository runs a native Android shell (`SplashActivity`, `MainActivity`, `NodeService`) hosting an ARM64 build of **Code - OSS** (Node.js server + Monaco workbench) inside an Android `WebView`, communicating via HTTP/WebSocket on `127.0.0.1` and a `@JavascriptInterface` bridge for SAF storage, clipboard, and soft-keyboard extra keys.

## 2. Current Project Architecture (`com.aistudio.vscodroid.kxrqvn`)
Because this AI Studio build container compiles a single Gradle/Kotlin/Compose project without cloning external multi-repo server tarballs or compiling Node.js/ARM64 C toolchains, VSCodroid is implemented here with a clean **MVVM + Repository** architecture in Jetpack Compose:

- **App Entry (`MainActivity.kt`)**: Edge-to-edge activity (`adjustResize`) hosting `VSCodroidApp`, registering Android Storage Access Framework (`OpenDocumentTree`) for importing external project folders.
- **State Layer (`viewmodel/IdeViewModel.kt`)**: Centralized `StateFlow<IdeUiState>` managing open tabs, split editor group, undo/redo stacks, terminal sessions, Git staging/commits/branches, task runs, debug trace state, extension compatibility registry, AI assistant conversation, and persisted IDE settings.
- **Persistence & Engines (`data/`)**:
  - `WorkspaceRepository.kt`: Real file I/O inside `filesDir/workspaces/<project>`, multi-root project switcher, template generator, recursive search, SAF import.
  - `SyntaxHighlighter.kt`: Tokenizing syntax highlighter supporting 15+ languages with theme-aware color palettes.
  - `DiagnosticsEngine.kt`: Real-time static analyzer (bracket balance, JSON syntax parser, TODO/FIXME markers, trailing whitespace, long-line hints).
  - `SymbolExtractor.kt`: Outline extractor for classes, functions, structs, headings, and JSON keys.
  - `CodeFormatter.kt`: JSON pretty-printer, brace-based auto-indenter, and whitespace cleanup.
  - `DiffEngine.kt`: Line-by-line LCS diff generator for Git staging and HEAD comparisons.
  - `GitRepository.kt`: Pure-Kotlin local repository engine storing commits, index, branches, stashes, and snapshots inside `.vscodroid_git/` so Git workflows work offline without needing an external native binary.
  - `TerminalEngine.kt`: Multi-session command shell supporting built-in workspace commands (`ls`, `cat`, `mkdir`, `touch`, `rm`, `cp`, `mv`, `grep`, `find`, `wc`, `head`, `tail`, `pwd`, `cd`, `echo`, `env`, `export`, `git`, `history`, `clear`, `help`, `tasks`, `uname`, `date`, `whoami`, `df`) plus guarded execution via Android's `/system/bin/sh` (`ProcessBuilder` with timeout and output caps).
  - `TaskRunner.kt`: Parses `.vscode/tasks.json` and `.vscode/launch.json` and runs real file/diagnostic/shell checks and simulated step-trace inspection.
  - `ExtensionRepository.kt`: Queries the real **Open VSX** REST API (`https://open-vsx.org/api/-/search`) over HTTPS via OkHttp, with an offline curated compatibility catalog classifying Web vs Node vs Native vs Restricted extensions.
  - `SettingsStore.kt`: Persists theme, font size, tab size, word wrap, minimap, line numbers, auto-save, recent projects, and terminal env vars via `SharedPreferences`.
  - `AiRepository.kt`: Clean repository interface with `PlaceholderAiRepository` active because Firebase setup was declined (zero API keys, zero direct Gemini REST calls, explicit in-app Firebase notice).
- **UI Layer (`ui/`)**: Adaptive Material 3 workbench with `ActivityBar` / `NavigationRail`, `SidebarPanel`, `EditorPane`, `DiffView`, `PreviewPane` (sandboxed WebView), `BottomPanel` (Terminal/Problems/Output/Debug Console/Tests), `ExtraKeyRow`, `StatusBar`, and `CommandPaletteSheet`.

## 3. Preserved / Feasible Next Steps for Full Code-OSS Hybrid Mode
To later bridge into the upstream `rmyndharis/VSCodroid` ARM64 server tarball:
1. Package ARM64 `libnode.so`, `bash`, `git`, `ripgrep`, `openssh`, and `libpty.so` in Play Asset Delivery / on-demand packs.
2. Add `NodeService` foreground service binding exclusively to `127.0.0.1` with a per-session random bearer token.
3. Host the Code - OSS workbench in a hardened WebView while retaining the native Kotlin `ExtraKeyRow`, SAF folder bridge, and Settings screen.
