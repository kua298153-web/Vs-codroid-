# Performance Report — VSCodroid

## Key Engineering Optimizations Implemented
- **Bounded Dataset Scanning**: `DatasetEngine.DEFAULT_MAX_ROWS = 250` prevents out-of-memory crashes when opening large CSV/TSV/JSON/JSONL files on mobile devices.
- **Capped Network Fetches**: `ColabIntegration.fetchPublicGitHubNotebook` enforces a **2 MB maximum** response limit; `ApiTester` caps response previews at **128 KB**.
- **Background I/O Dispatchers**: Toolchain probing, LSP binary discovery, notebook cell execution, GitHub notebook downloads, OkHttp API requests, and ZIP exports all execute off the main thread (`Dispatchers.IO`).
- **Compose Recomposition Control**: Heavy parsing (`NotebookEngine.parse`, `DatasetEngine.parseAuto`, `SyntaxHighlighter`, `LanguageIntelligence.suggestCompletions`, `DiffEngine.diff`) is wrapped in `remember(...)` keyed strictly on source/cursor inputs.
- **Bounded Output & History Buffers**: Terminal session history capped at 100 entries, terminal lines at 500, undo/redo stacks at 60 snapshots, and notebook base64 inline image previews capped at 4 MB string length.
- **APK Size Optimization**: Unused heavy dependencies (Firebase, Room, Retrofit, Moshi, KSP logging interceptor) remain commented out in `app/build.gradle.kts`.

## Runtime Verification Limits
- Startup timing, frame drop profiling (Perfetto/Macrobenchmark), battery drain, and low-RAM (4 GB) physical-device scrolling benchmarks cannot be executed inside this headless cloud build container. Re-measure on physical Android hardware before store launch.
