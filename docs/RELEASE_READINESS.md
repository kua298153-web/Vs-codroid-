# VSCodroid — Release Readiness Report

## Current Readiness: Beta / Engineering Preview (Option B Hybrid Native IDE)

### Passing Gates (Verified in Build Container)
- Debug APK compiles and builds cleanly (`:app:assembleDebug` **BUILD SUCCESSFUL** with Eclipse JGit `5.13.3` + OkHttp WebSocket + Compose M3).
- Android Lint passes (`:app:lintDebug`: **0 errors**, 58 warnings; API 24 compatibility enforced via `ProcessCompat.kt`).
- **43/43 JVM & Robolectric unit/integration tests pass** (`0` failed, `0` errors, `0` skipped), including 11 workflow engine tests covering real execution, exit codes, cancellation, timeouts, secret redaction, dependency ordering & cycle detection, malformed `tasks.json`, problem matchers, honest test-runner reporting, real Python `unittest` execution, framed DAP handshakes, and `TerminalEngine` shell execution via `ProcessExecutor`.
- GitHub Actions workflow hardened for clean `ubuntu-latest` runners (JDK 21, SDK `platforms;android-37.0` + `build-tools;37.0.0`, accepted licenses, cached & SHA-512 verified Robolectric artifact from `https://repo.maven.apache.org/maven2`, temporary CI `debug.keystore` via `keytool`).
- Security hygiene preserved: SAF-only storage (no broad media/storage permissions), hardened WebView preview, HTTPS enforcement for runtime downloads/Git clone/remote Jupyter, SHA-256 verification, Zip Slip/absolute path rejection, canonical `cwd` containment and no shell interpolation for `"process"` tasks, secret redaction, zero hardcoded API keys.
- Signing config, `applicationId` (`com.aistudio.vscodroid.kxrqvn`), `namespace` (`com.example`), `minSdk 24`, and `targetSdk 37` preserved.

### Remaining Work Before Production Release
1. **NDK / Native PTY Module:** Add Android NDK + CMake to compile a `forkpty()`/`openpty()` JNI backend behind `PtyBackend` for full terminal emulation (job control, curses apps, true `SIGINT`).
2. **Signed First-Party ARM64 Runtimes:** Package audited Python/tooling binaries via `jniLibs` (`nativeLibraryDir`) or publish signed HTTPS manifests with SHA-256 digests to satisfy API 29+ W^X restrictions.
3. **Physical Device QA:** Run manual validation on Android 10–15+ phones and tablets for SAF import/export, remote Jupyter WebSocket reconnect, Eclipse JGit HTTPS push/pull against a real remote, Colab external browser handoff, TalkBack accessibility, and keyboard shortcuts.
4. **Release Build Verification:** Enable/verify ProGuard/R8 rules for Eclipse JGit & OkHttp and sign release AAB with CI keystore secrets.
