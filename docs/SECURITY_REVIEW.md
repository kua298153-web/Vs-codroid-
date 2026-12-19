# Security Review — VSCodroid

## Controls Verified in Code
1. **Workspace Path Traversal & Symlink Guard (`SecurityGuards.kt`, `WorkspaceRepository.kt`)**: All file reads/writes/deletes/renames canonicalize paths and verify strict containment inside the active workspace root.
2. **Zip Slip Protection (`SecurityGuards.kt`)**: Archive extraction validates every ZIP entry's canonical destination stays inside the target directory before writing bytes.
3. **Terminal Command Safety (`TerminalEngine.kt`)**:
   - Workspace built-ins validate canonical boundaries before mutating files.
   - `/system/bin/sh` runs with bounded execution timeout (10s), explicit user cancellation (`destroyForcibly()`), separate stdout/stderr buffers (32 KB cap), and secret redaction for common token patterns (`Bearer ...`, `sk-...`, `ghp_...`).
4. **WebView Isolation (`PreviewPane.kt`)**: `allowFileAccess = false`, `allowContentAccess = false`, `allowFileAccessFromFileURLs = false`, `allowUniversalAccessFromFileURLs = false`, `MIXED_CONTENT_NEVER_ALLOW`, JS off by default, zero `@JavascriptInterface` objects.
5. **Secrets & Credentials**: Zero API keys, tokens, or signing passwords in source or Gradle files. Firebase setup was declined; no direct Gemini REST client exists.
6. **Network Least Privilege**: Only `INTERNET` and `ACCESS_NETWORK_STATE` declared; no public localhost server exposed. All Open VSX requests use HTTPS with timeouts.
7. **API Tester Safety (`ApiTester.kt`)**: Rejects non-HTTP/HTTPS schemes (`file://`, `content://`, `javascript://`), enforces 10s timeout, and caps response body reads at 128 KB.
