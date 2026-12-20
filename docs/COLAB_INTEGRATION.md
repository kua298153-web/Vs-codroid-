# Google Colab & Jupyter Integration Analysis

## Repositories Audited (via Web Research & License Check)
| Repository | License | Platform Requirements | Android / VSCodroid Decision |
|---|---|---|---|
| `googlecolab/colab-vscode` | Google Colab Terms of Service + Privacy Policy | Requires desktop VS Code & Jupyter VS Code extension APIs | **Do not embed directly.** Incompatible with native Compose workbench without full Code-OSS host. |
| `googlecolab/google-colab-cli` | Apache-2.0 | Targets desktop macOS/Linux (Windows unsupported); requires Google account browser auth | **External/Termux-only.** Not embedded in APK. |
| `googlecolab/colab-mcp` | Apache-2.0 | Python + `uv` MCP server for external AI clients (Claude Code, Cursor, etc.) | **External companion only.** Not natively bundled on Android. |
| `googlecolab/colabtools` | Apache-2.0 (Python library) | Runs inside Colab cloud kernel runtime | Referenced for notebook templates & GitHub workflow examples only. |
| `jupyter/nbformat` (v4.5+) | BSD-3-Clause | JSON Schema spec (`nbformat`, `nbformat_minor`, `cells`, `id` regex `^[a-zA-Z0-9_-]{1,64}$`, `metadata`, `attachments`, `outputs`) | **Implemented natively** in `NotebookEngine.kt` with lossless round-trip preservation. |
| `phiiggfdg/google-colab-cli-android` | Community fork | Patches incompatible C/C++ deps with pure Python for Termux (`pip install . --break-system-packages`) | **Not bundled.** Requires independent security audit before optional Termux user installation. |

## Security & Account Policy Compliance
- Google authentication **never** uses an embedded `WebView`. All Colab launches use `Intent.ACTION_VIEW` to delegate to the user's external browser.
- No undocumented Colab endpoints, no hardcoded OAuth client secrets, no password storage, and no promise of free GPU/TPU compute quotas.
- Raw GitHub `.ipynb` imports enforce HTTPS, owner/repo/path validation (no `..`), JSON `nbformat` validation, and a **2 MB download cap**.

## Capability Matrix
| Capability | Mode | Verified Status |
|---|---|---|
| Native `.ipynb` creation, editing, cell CRUD, reordering, duplication | **NATIVE** | Implemented & Robolectric-tested |
| Lossless `nbformat` v4.5+ round-trip (metadata, attachments, outputs, unknown keys) | **NATIVE** | Implemented & Robolectric-tested |
| `.py` (`# %%`) ↔ `.ipynb` conversion & notebook-aware diffing | **NATIVE** | Implemented & Robolectric-tested |
| Validated GitHub → Colab URL launcher | **BROWSER** | Implemented & Robolectric-tested |
| Public GitHub `.ipynb` HTTPS import | **NATIVE** | Implemented (network requires live device) |
| Local Python 3 cell execution | **PROBED** | Runs only when real `python3` binary exists on device |
| Automated Colab CLI / MCP remote execution | **EXTERNAL** | Blocked inside standalone APK; requires audited Linux/Termux environment + Google OAuth |
