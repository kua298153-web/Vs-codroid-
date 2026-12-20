# Implementation Roadmap — VSCodroid Workstation

## Completed in Current Transformation
- **Phase A**: Full codebase audit, competitor/Colab repository research, license verification.
- **Phase B**: Modular Native-First architecture (`PRODUCT_ARCHITECTURE.md`).
- **Phase C**: `TextFieldValue` editor with live `Ln/Col`, auto-close/indent, inline completions, Go-to-Line (`Ctrl+G`), LF/CRLF, diff, preview.
- **Phase D**: Multi-session terminal (`cp`, `mv`, `which`, `runtimes`, cancel, Up/Down history, secret redaction) + live `ToolchainManager` probe.
- **Phase E**: Local snapshot Git upgrade (`restoreFile`, `mergeBranch` with conflict markers, explicit UI labeling).
- **Phase F**: `LspClient` JSON-RPC 2.0 `Content-Length` framing + external language-server probe table (distinguished from heuristic suggestions).
- **Phase G**: Native lossless `nbformat` v4.5+ `NotebookEngine` + touch-friendly `NotebookWorkbench` UI.
- **Phase H**: Dedicated `Notebooks & Colab` workspace sidebar, validated GitHub→Colab URL builder, external browser launch, HTTPS public `.ipynb` importer.
- **Phase J**: Bounded `DatasetEngine` + `DatasetViewer` (CSV/TSV/JSON/JSONL sort/filter/profiling, `requirements.txt` & `pyproject.toml` parser, ML starter notebook).
- **Phase K/L**: Developer toolkit expansion (`DevUtilities`: Regex, Base64, URL, SHA-256, YAML check), Open VSX honest matrix, explicit AI context-consent toggle (OFF by default).

## Future Device/External Phases (Requires Physical Device or External Toolchains)
- **Phase E2**: Optional Termux/native `git` binary bridge with Android Keystore SSH/HTTPS credential manager.
- **Phase F2**: Interactive stdin/stdout LSP session lifecycle attached to Termux-installed `pyright-langserver` / `jdtls` / `rust-analyzer`.
- **Phase D2**: True JNI PTY (`libvterm`/forkpty) session host for full-screen TUIs (`vim`, `htop`, ANSI cursor control).
- **Phase I**: Optional user-configured external Colab CLI/MCP companion bridge over verified Termux/SSH.
- **Phase K2**: Real DAP (Debug Adapter Protocol) debugger integration when native debuggee runtimes exist.
- **Phase N2**: Physical Android phone/tablet QA checklist execution, signed AAB release generation, and Play Store listing assets.
