# Project Progress Tracker — VSCodroid

| Task ID | Feature | Status | Files | Verification |
|---|---|---|---|---|
| T-01 | App identity, custom launcher icon, bundled Google Fonts (`Inter`, `JetBrains Mono`) | VERIFIED | `strings.xml`, `metadata.json`, `ic_launcher_*`, `res/font/*` | Asset generation exit code 0 |
| T-02 | Parity, architecture, compatibility, security, performance, release docs | VERIFIED | `docs/**`, `README.md` | Written and updated |
| T-03 | Theme system (6 IDE themes + M3 tokens) & Typography | VERIFIED | `ui/theme/*` | Compiled cleanly (`compile_applet`) |
| T-04 | Workspace file engine + SAF folder import + search + ZIP export | VERIFIED | `data/WorkspaceRepository.kt`, `data/WorkspaceExporter.kt`, `data/SecurityGuards.kt` | Path traversal & Zip Slip tests passed |
| T-05 | Syntax highlighter (15+ langs), diagnostics, outline, formatter, LCS diff, editor intelligence | VERIFIED | `data/SyntaxHighlighter.kt`, `DiagnosticsEngine.kt`, `SymbolExtractor.kt`, `CodeFormatter.kt`, `DiffEngine.kt`, `LanguageIntelligence.kt`, `ui/components/EditorPane.kt` | Robolectric engine unit tests passed |
| T-06 | Pure-Kotlin local snapshot Git engine (`.vscodroid_git`) with merge & restore | VERIFIED | `data/GitRepository.kt`, `ui/screens/SidebarPanel.kt` | Init/stage/commit/branch/stash/pop/restore/merge tests passed |
| T-07 | Multi-session terminal (`cp`, `mv`, `which`, `runtimes`, cancel, history, redaction) | VERIFIED | `data/TerminalEngine.kt`, `data/ToolchainManager.kt`, `ui/components/BottomPanel.kt` | Built-in, toolchain probe, and shell tests passed |
| T-08 | Developer Tools suite (OkHttp API Tester, JSON tools, snippets, runtimes) & Go-to-Line | VERIFIED | `data/ApiTester.kt`, `ui/components/DevToolsSheet.kt`, `ui/components/TopCommandBar.kt`, `ui/components/StatusBar.kt` | Compiled cleanly (`compile_applet`) |
| T-09 | Task runner (`tasks.json`), launch debugger (`launch.json`), test runner | VERIFIED | `data/TaskRunner.kt` | Compiled cleanly |
| T-10 | Open VSX registry API + offline compatibility matrix | VERIFIED | `data/ExtensionRepository.kt` | Compiled cleanly |
| T-11 | AI Assistant interface + offline static helpers + labeled placeholder (Firebase declined) | VERIFIED | `data/AiRepository.kt`, `data/LanguageIntelligence.kt`, `ui/screens/SidebarPanel.kt` | Local helper tests passed; placeholder notice preserved |
| T-12 | JVM/Robolectric Unit Tests & Gradle Build Verification | VERIFIED | `app/src/test/java/com/example/VSCodroidEnginesTest.kt` | `compile_applet` succeeded; `./gradlew :app:testDebugUnitTest` PASSED (17/17: 15 engine + 1 Robolectric + 1 unit) |
