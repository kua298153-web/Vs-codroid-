# Project Progress Tracker — VSCodroid

| Task ID | Feature | Status | Files | Verification |
|---|---|---|---|---|
| T-01 | App identity, custom launcher icon, bundled Google Fonts (`Inter`, `JetBrains Mono`) | VERIFIED | `strings.xml`, `metadata.json`, `ic_launcher_*`, `res/font/*` | Asset generation exit code 0 |
| T-02 | Parity, architecture, compatibility, security, performance, release docs | VERIFIED | `docs/**`, `README.md` | Written and updated |
| T-03 | Theme system (6 IDE themes + M3 tokens) & Typography | VERIFIED | `ui/theme/*` | Compiled cleanly (`compile_applet`) |
| T-04 | Workspace file engine + SAF folder import + search | VERIFIED | `data/WorkspaceRepository.kt` | Path traversal & workspace tests passed |
| T-05 | Syntax highlighter (15+ langs), diagnostics, outline, formatter, LCS diff | VERIFIED | `data/SyntaxHighlighter.kt`, `DiagnosticsEngine.kt`, `SymbolExtractor.kt`, `CodeFormatter.kt`, `DiffEngine.kt` | Robolectric engine unit tests passed |
| T-06 | Pure-Kotlin Git repository engine (`.vscodroid_git`) | VERIFIED | `data/GitRepository.kt` | Init/stage/commit/branch/stash/pop passed |
| T-07 | Multi-session terminal (workspace builtins + `/system/bin/sh`) | VERIFIED | `data/TerminalEngine.kt` | Built-in command tests passed |
| T-08 | Task runner (`tasks.json`), launch debugger (`launch.json`), test runner | VERIFIED | `data/TaskRunner.kt` | Compiled cleanly |
| T-09 | Open VSX registry API + offline compatibility matrix | VERIFIED | `data/ExtensionRepository.kt` | Compiled cleanly |
| T-10 | AI Assistant interface + labeled placeholder (Firebase declined) | VERIFIED | `data/AiRepository.kt` | Compiled cleanly (placeholder active) |
| T-11 | Adaptive Workbench UI, Split Editor, Extra Key Row, Command Palette, Sandboxed Preview | VERIFIED | `ui/screens/*`, `ui/components/*`, `MainActivity.kt` | Compiled cleanly (`compile_applet`) |
| T-12 | JVM/Robolectric Unit Tests & Gradle Build Verification | VERIFIED | `app/src/test/java/com/example/VSCodroidEnginesTest.kt` | `./gradlew :app:testDebugUnitTest` PASSED (12/12) |
