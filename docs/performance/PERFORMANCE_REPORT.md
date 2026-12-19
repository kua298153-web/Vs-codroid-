# Performance Report — VSCodroid Android IDE

## Architectural Performance Budgets
- **Cold Start Target**: Fast Kotlin/Compose initialization without blocking server boot or eagerly reading all project files.
- **Undo/Redo Memory Cap**: Maximum 60 snapshots per open editor buffer to avoid OOM on 4 GB RAM devices.
- **Terminal Output Cap**: Maximum 500 buffered lines per terminal session and 32 KB per `/system/bin/sh` invocation.
- **Diagnostics & Symbol Extraction**: Debounced / invoked on save or active edit refresh so typing remains responsive; regex checks capped on very large lines.
- **APK Size Optimization**: Unused template dependencies (Firebase BoM, Room, Retrofit, Moshi, Logging Interceptor) are commented out in `app/build.gradle.kts`.
- **UI Recomposition Discipline**: Derived counts and `remember` blocks around syntax highlighting and filtered search/command lists.

## Environment Measurements Notice
Because no physical Android device or ADB profiler is available in this cloud build environment, runtime FPS, cold-start milliseconds, and PSS heap measurements have not yet been captured on hardware. Run Android Studio Profiler or `adb shell am start -W` on target 4 GB / 8 GB ARM64 devices to collect hardware benchmarks.
