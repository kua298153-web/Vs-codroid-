# VSCodroid

A VS Code-class Android IDE built with **Kotlin**, **Jetpack Compose**, and **Material 3**.

## Key Capabilities
- **Adaptive Workbench**: Activity Bar (Navigation Rail on tablets), collapsible Sidebar, Multi-Tab & Split Editors, Breadcrumbs, Symbol Outline, Problems/Output/Debug/Test Bottom Panel, Command Palette (`Ctrl+Shift+P`), Quick Open (`Ctrl+P`), and Status Bar.
- **Code Editor Engine**: Syntax highlighting for 15+ languages, line numbers, undo/redo history, find & replace, multi-file search, code formatting, quick fixes, word wrap, minimap indicator, and unified LCS diff viewer.
- **Real Workspace Storage & SAF**: Persistent multi-project workspace storage inside app files plus Android Storage Access Framework (`OpenDocumentTree`) folder import.
- **Multi-Session Terminal**: Built-in workspace shell commands (`ls`, `cat`, `mkdir`, `touch`, `rm`, `cp`, `mv`, `grep`, `find`, `wc`, `head`, `tail`, `pwd`, `cd`, `echo`, `env`, `export`, `git`, `tasks`, `history`, `clear`, `help`) plus guarded `/system/bin/sh` execution.
- **Source Control (Git)**: Local repository engine persisted in `.vscodroid_git` supporting `init`, `status`, `add`, `commit`, `branch`, `checkout`, `stash`, `pop`, `diff`, and commit history.
- **Tasks, Debug & Testing**: Parses `.vscode/tasks.json` and `.vscode/launch.json` with task execution, breakpoint/step-trace debugger, and test suite runner.
- **Sandboxed Live Preview**: Safe Android `WebView` preview for Markdown and HTML files.
- **Open VSX Extensions**: Live HTTPS Open VSX search with an offline Android compatibility matrix (Web, Node, Native, Restricted).
- **Android Ergonomics**: Tactile `ExtraKeyRow` (`Ctrl`, `Alt`, `Shift`, `Tab`, `Esc`, arrows, brackets), hardware keyboard shortcuts, 6 IDE themes (Dark+, Light+, High Contrast, Tokyo Night, Nord, One Dark Pro), and bundled `Inter` + `JetBrains Mono` fonts.
- **AI Assistant**: Routed via `AiRepository` (currently using clearly labeled placeholder responses because Firebase setup was declined; connect Firebase AI Logic to enable live Gemini responses).

## Documentation
- [Feature-Parity Matrix](docs/parity/VS_CODE_FEATURE_MATRIX.md)
- [Architecture Analysis](docs/parity/ARCHITECTURE_ANALYSIS.md)
- [Android Compatibility](docs/parity/ANDROID_COMPATIBILITY.md)
- [Implementation Roadmap](docs/parity/IMPLEMENTATION_ROADMAP.md)
- [Known Limitations](docs/parity/KNOWN_LIMITATIONS.md)
- [Project Progress](docs/parity/PROJECT_PROGRESS.md)
- [Security Audit](docs/security/SECURITY_AUDIT.md)
- [Performance Report](docs/performance/PERFORMANCE_REPORT.md)
- [Release Checklist](docs/RELEASE_CHECKLIST.md)

## Attribution
Inspired by `microsoft/vscode` (Code - OSS, MIT) and `rmyndharis/VSCodroid`. This project is independent and not affiliated with or endorsed by Microsoft.
