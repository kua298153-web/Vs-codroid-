# Implementation Roadmap — VSCodroid

| Phase | Scope | Status |
|---|---|---|
| Phase 0 | Environment inspection, metadata, fonts (`Inter` + `JetBrains Mono`), adaptive launcher icon, hero asset | COMPLETED |
| Phase 1 | Core IDE reliability: real workspace storage, multi-project switcher, undo/redo, auto-save, settings persistence | COMPLETED |
| Phase 2 | Editor & workbench: activity bar/rail, sidebar, multi-tab + split editors, syntax highlighting (15+ langs), diagnostics, outline, diff viewer, formatter, command palette, quick open | COMPLETED |
| Phase 3 | Dev environment: multi-session terminal (workspace builtins + Android `/system/bin/sh`), pure-Kotlin Git engine (`.vscodroid_git`), `tasks.json` runner, sandboxed HTML/Markdown preview | COMPLETED |
| Phase 4 | Extensions: live Open VSX HTTPS search via OkHttp + offline compatibility matrix + install/enable/disable registry | COMPLETED |
| Phase 5 | Android-native UX: edge-to-edge, `adjustResize`, 48dp extra keys row, SAF folder import, hardware keyboard shortcuts, phone/tablet responsive layout, 6 IDE themes | COMPLETED |
| Phase 6 | Advanced IDE: debug launch trace runner (`launch.json`), unit test explorer, multi-root projects, AI assistant UI via `AiRepository` interface | COMPLETED (AI uses placeholder because Firebase declined) |
| Phase 7 | Performance & stability: capped buffers, lazy highlighting, unit tests for core engines | COMPLETED |
| Phase 8 | Security audit, performance report, release checklist, final build verification | COMPLETED |
| Future | Upstream Code-OSS ARM64 tarball hybrid mode, native `libpty.so`/tmux/git/ssh packs, Firebase AI Logic activation | DOCUMENTED |
