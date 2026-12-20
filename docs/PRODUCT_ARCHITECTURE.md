# Product Architecture — VSCodroid

## Selected Strategy: Modular Native-First Workstation (Option C)
After comparing full Code-OSS/Node.js bundling, WebView-only wrappers, and native Kotlin/Compose architectures, VSCodroid uses a **modular native-first Kotlin + Jetpack Compose + Material 3 architecture** backed by isolated pure-Kotlin domain engines, a hardened `WebView` preview sandbox, and external browser delegation for Google Colab OAuth/cloud execution.

## Architectural Boundaries
- **Editor Layer (`ui/components/EditorPane.kt`)**: Dispatches automatically by file type to `CodeEditorSurface` (source code with `TextFieldValue`, syntax highlighting, smart indent, auto-close, inline completions), `NotebookWorkbench` (`.ipynb` cells & safe outputs), `DatasetViewer` (`.csv`/`.tsv`/`.jsonl` table & profiling), `DiffView` (LCS diff), or `PreviewPane` (sandboxed HTML/Markdown).
- **Notebook & Data Science Layer (`data/NotebookEngine.kt`, `data/DatasetEngine.kt`)**: Strict `nbformat` v4.5+ lossless JSON model preserving unknown top-level and cell fields, IDs, metadata, outputs, execution counts, and attachments. Bounded 250-row dataset scanning prevents OOM on large files.
- **Colab Integration Layer (`data/ColabIntegration.kt`)**: Strict URL validation, 2 MB-capped OkHttp raw GitHub `.ipynb` fetcher, and `Intent.ACTION_VIEW` external browser launcher. Zero embedded WebView Google sign-in.
- **Language & LSP Layer (`data/LanguageIntelligence.kt`, `data/DiagnosticsEngine.kt`, `data/LspClient.kt`)**: Clean separation between heuristic local tools and the JSON-RPC 2.0 `Content-Length` LSP framing codec + binary probe.
- **Terminal & Toolchain Layer (`data/TerminalEngine.kt`, `data/ToolchainManager.kt`)**: Safe workspace-contained built-ins + `/system/bin/sh` process runner with separate stdout/stderr threads, 10s timeout, cancel signal, and secret redaction.
- **Version Control Layer (`data/GitRepository.kt`)**: Clearly labeled pure-Kotlin snapshot store inside `.vscodroid_git/` supporting init, stage, commit, branch, checkout, merge with conflict markers, restore, and stash/pop.
- **AI Privacy Boundary (`data/AiRepository.kt`)**: Provider-independent interface with `aiIncludeContext` consent defaulting to `false`. Currently backed by `PlaceholderAiRepository` because Firebase setup was declined.
- **Security Layer (`data/SecurityGuards.kt`)**: Canonical path containment, Zip Slip validation, HTTP/HTTPS scheme verification, and secret redaction.
