# Ultimate Product Audit — VSCodroid

## Audit Scope
Inspected the active Android Kotlin + Jetpack Compose + Material 3 repository under `app/src/main/java/com/example/`, build scripts, manifest, resources, tests, and prior docs.

## Honest Baseline Classification
| Subsystem | Implementation Type | Current Truthful Status |
|---|---|---|
| Code Editor (`EditorPane.kt`) | Native Compose `BasicTextField` + `TextFieldValue` | Real offline editing, syntax highlighting, live `Ln/Col`, auto-close, auto-indent, inline autocomplete, Go-to-Line, LF/CRLF, diff, preview. Not Monaco/Code-OSS. |
| Language Intelligence (`LanguageIntelligence.kt`, `DiagnosticsEngine.kt`, `LspClient.kt`) | Heuristic analyzer + JSON-RPC 2.0 LSP framing + binary probe | Real heuristic diagnostics/completions/outline/Go-to-Def + LSP framing codec ready; external LSP servers (`pyright`, `tsserver`, `clangd`, etc.) are probed and NOT bundled in the APK. |
| Terminal (`TerminalEngine.kt`) | Workspace built-ins + `/system/bin/sh` process runner | Real commands with stdout/stderr separation, exit codes, 10s timeout, cancel, history recall, secret redaction. Not a full interactive Termux/libvterm PTY. |
| Runtime Manager (`ToolchainManager.kt`) | Live device probe | Probes ABIs, API level, max heap, free storage, and 16 CLI binaries (`sh`, `git`, `python3`, `node`, etc.). Does NOT fabricate installed runtimes or download unverified binaries. |
| Git (`GitRepository.kt`) | Pure-Kotlin snapshot engine (`.vscodroid_git/`) | Real offline init, stage, unstage, commit, branch, checkout, merge with conflict markers, restore, stash/pop. Clearly labeled `LOCAL SNAPSHOT GIT` — does NOT support remote SSH/HTTPS push/pull. |
| Jupyter Notebooks (`NotebookEngine.kt`, `NotebookWorkbench.kt`) | Native Kotlin `nbformat` v4.5+ engine | Full lossless round-trip `.ipynb` editing, cell CRUD/move/duplicate, `.py`↔`.ipynb` conversion, safe outputs, Markdown preview, notebook-aware diff. Local execution runs ONLY if real `python3` is detected on device. |
| Google Colab (`ColabIntegration.kt`) | Browser-delegated workflow + HTTPS public GitHub fetcher | Validated GitHub→Colab URL builder, external browser launch (never WebView login), 2 MB-capped raw GitHub `.ipynb` import, capability matrix. No undocumented endpoints or fake cloud execution. |
| Data Science (`DatasetEngine.kt`, `DatasetViewer.kt`) | Bounded CSV/TSV/JSON/JSONL engine | Streaming/capped (250-row preview) sorting, filtering, column profiling (type, missing, distinct, min/max/mean), `requirements.txt` & `pyproject.toml` reader. |
| Developer Toolkit (`DevUtilities.kt`, `ApiTester.kt`, `DevToolsSheet.kt`) | Native OkHttp + pure-Kotlin utilities | Real HTTP API tester, JSON format/minify/validate, basic YAML check, Regex tester with groups, Base64/URL encode-decode, SHA-256 hash, snippets, SAF `.zip` backup. |
| Extensions (`ExtensionRepository.kt`) | Open VSX REST API + offline catalog | Real catalog search with honest compatibility ratings (`Web / Pure JS`, `Needs Adaptation`, `Requires Node.js`, `Native Binary Req.`, `Proprietary / Restricted`). Does NOT execute Node.js VS Code extensions. |
| AI Assistant (`AiRepository.kt`) | Provider interface + placeholder + offline static helpers | Firebase AI Logic setup was explicitly **declined**. Displays prominent notice, enforces OFF-by-default active-file context consent, and provides deterministic offline helpers (`Explain`, `Review`, `Draft Tests`, `Diff Summary`). |
| Preview (`PreviewPane.kt`) | Hardened Android `WebView` | `allowFileAccess=false`, `allowContentAccess=false`, `MIXED_CONTENT_NEVER_ALLOW`, JS off by default, zero `@JavascriptInterface`. |
