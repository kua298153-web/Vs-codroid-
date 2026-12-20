# Competitor & Technology Research — VSCodroid

| Platform / Tool | Core Strength | Key Limitation on Android | VSCodroid Positioning |
|---|---|---|---|
| **Termux** | Full Android-native Linux userland (`pkg`/`apt`, `clang`, `python3`, `node`, `git`, SSH) | Text-only UI; no native IDE file tree, notebook UI, or graphical debugger | VSCodroid provides the GUI workbench and probes available device binaries without claiming to replace Termux |
| **Acode** | Mature extensible GUI code editor for web/scripting with plugins and themes | Not built for native Gradle/APK builds or lossless Jupyter notebooks | VSCodroid adds native `.ipynb` editing, Colab GitHub URL workflow, bounded CSV/JSONL profiling, and built-in dev toolkit |
| **CodeAssist / AndroidIDE** | On-device Kotlin/Java/XML/Compose Gradle builds and APK signing | Heavy RAM/storage requirements; focused narrowly on Android apps | VSCodroid stays lightweight, multi-language, and data-science ready (notebooks, datasets, Colab) |
| **Spck Editor** | Fast mobile web editing with Git and live preview | Primarily web-focused; limited data-science/notebook workflows | VSCodroid pairs web preview with multi-language diagnostics, local snapshot Git merge/restore, and Colab/Jupyter |
| **LSP & Tree-sitter** | Industry-standard incremental parsing & semantic language intelligence | Require native/external server binaries (`pyright`, `jdtls`, `rust-analyzer`) or NDK bindings | VSCodroid implements real JSON-RPC 2.0 LSP framing + server probing and transparently labels heuristic fallbacks |
| **Code-OSS / Monaco / Theia** | Full desktop VS Code compatibility & extension host | Heavy Node.js/WebView RAM footprint, fragile background process killing on Android | Avoided as a forced monolithic WebView bundle; Open VSX compatibility is rated honestly per extension |
