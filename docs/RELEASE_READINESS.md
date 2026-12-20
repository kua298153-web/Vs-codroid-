# Release Readiness — VSCodroid

## Verified in Cloud Build Environment
- **Debug Compilation (`compile_applet`)**: PASSED
- **Unit & Robolectric Test Suite (`./gradlew :app:testDebugUnitTest`)**: **PASSED (23/23 tests, 0 failures, 0 errors, 0 skipped)**
  - `VSCodroidEnginesTest`: 15/15 passed
  - `VSCodroidWorkstationTest`: 6/6 passed
  - `ExampleRobolectricTest`: 1/1 passed
  - `ExampleUnitTest`: 1/1 passed
- **App Identity & Signing**: Preserved (`com.aistudio.vscodroid.kxrqvn`, `VSCodroid`, existing `signingConfigs` untouched, `metadata.json` `majorCapabilities` preserved).
- **Play Policy Hygiene**: SAF-only file access (`OpenDocumentTree`, `CreateDocument`), zero broad storage permissions, external browser Colab auth.

## Remaining Items Requiring Physical Device / External Environment
- Physical Android phone/tablet QA (soft-keyboard resizing, external keyboard shortcuts, foldables, dark/light contrast, large-file/notebook scroll smoothness).
- Live network verification of public GitHub `.ipynb` fetching and Open VSX API calls on a real device.
- Native CLI toolchain execution (`python3`, `git` remote SSH/HTTPS, LSP binaries, Termux `google-colab-cli-android`) only if installed externally on device.
- Production keystore signing & store submission (not executed in this environment).
