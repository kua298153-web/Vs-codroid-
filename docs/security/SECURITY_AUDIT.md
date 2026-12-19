# Security Audit — VSCodroid Android IDE

## 1. Permissions & Least Privilege
- Declared permissions in `AndroidManifest.xml`: `INTERNET`, `ACCESS_NETWORK_STATE` (install-time normal permissions only).
- Zero broad storage permissions (`READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `READ_MEDIA_*` are NOT requested). External folders use zero-permission Storage Access Framework (`OpenDocumentTree`).

## 2. Secrets & Credentials
- Zero hardcoded API keys, tokens, or signing passwords in Kotlin source or Gradle build scripts.
- Firebase setup was declined; no `google-services.json`, no Gemini REST endpoint, and no `BuildConfig.GEMINI_API_KEY` references exist.
- All AI calls go through `AiRepository` (`PlaceholderAiRepository`).

## 3. Filesystem Path Traversal Protection
- `WorkspaceRepository.resolveSafe(root, relativePath)` canonicalizes every target path and rejects any path escaping the active workspace root (`!target.canonicalPath.startsWith(root.canonicalPath)`).
- `GitRepository` stores metadata strictly inside `<workspace>/.vscodroid_git`.

## 4. Terminal Command Execution Guardrails
- `/system/bin/sh` execution runs with working directory set to the active workspace, capped execution timeout (8 seconds), and bounded stdout/stderr output (32 KB) to prevent OOM or hung UI threads.
- Workspace-level builtins (`rm`, `mv`, `cp`, `mkdir`, `touch`, `cat`) validate canonical workspace boundaries.

## 5. WebView Preview Hardening
- `PreviewPane` disables `allowFileAccess`, `allowContentAccess`, `allowFileAccessFromFileURLs`, `allowUniversalAccessFromFileURLs`, and sets `mixedContentMode = MIXED_CONTENT_NEVER_ALLOW`.
- JavaScript is disabled by default for Markdown and safe HTML previews (explicit user toggle required for interactive HTML).
- Zero `@JavascriptInterface` bridges are exposed to untrusted HTML content.

## 6. Network & External Requests
- `ExtensionRepository` connects exclusively over HTTPS to `https://open-vsx.org/api/-/search` with strict connect/read timeouts (6s / 8s) and sanitized query encoding.
- No public localhost HTTP server is opened by default.

## 7. Remaining Security Actions for Production Releases
- Keep release signing keystores outside source control (configured via environment variables).
- Run OWASP dependency checks when adding future native toolchains or Node.js modules.
