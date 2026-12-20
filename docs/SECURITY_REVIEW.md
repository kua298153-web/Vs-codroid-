# Security Review — VSCodroid

## Controls Verified in Code
- **Path Traversal & Zip Slip (`SecurityGuards.kt`)**: Canonical path containment on all workspace file/terminal operations; Zip Slip validation rejects absolute paths, null bytes, and `..` traversal.
- **Google Colab & OAuth Safety (`ColabIntegration.kt`)**: All Colab sign-in/cloud sessions launch in the user's **external browser** via `Intent.ACTION_VIEW`. Zero embedded WebView Google login, zero undocumented endpoints, zero hardcoded OAuth secrets.
- **Validated Public GitHub Notebook Fetch (`ColabIntegration.kt`)**: Strict `owner`/`repo`/`branch`/`path` regex validation, `.ipynb` extension requirement, HTTPS-only OkHttp fetch, **2 MB cap**, and JSON `nbformat` validation before writing to workspace.
- **Notebook Output Isolation (`NotebookWorkbench.kt`)**: Raw HTML and SVG outputs are preserved losslessly in `.ipynb` JSON but **never executed** inside an unsafe WebView; inline PNG/JPEG base64 previews are size-capped.
- **Secret Redaction (`SecurityGuards.kt`, `TerminalEngine.kt`, `NotebookEngine.kt`, `ApiTester.kt`)**: Redacts `Bearer`, `sk-`, `ghp_`, and `AIza` tokens from shell output, API response headers, and local Python output.
- **AI Privacy Consent (`IdeModels.kt`, `IdeViewModel.kt`, `SidebarPanel.kt`)**: `aiIncludeContext` defaults to `false`. Active file contents are never passed into AI prompts unless the user explicitly toggles consent ON. Firebase AI Logic setup remains declined with zero embedded API keys.
- **Sandboxed Preview (`PreviewPane.kt`)**: `allowFileAccess=false`, `allowContentAccess=false`, `MIXED_CONTENT_NEVER_ALLOW`, JS off by default, zero `@JavascriptInterface`.
- **Android Least Privilege & minSdk Compatibility**: Zero broad media/storage permissions (SAF only). `DevUtilities` uses `android.util.Base64` for full `minSdk = 24` compatibility.
