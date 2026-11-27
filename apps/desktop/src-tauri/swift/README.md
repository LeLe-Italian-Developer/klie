# Swift bridge for Tauri → Swift conversion

`KlieBridge.swift` is the Swift port of `src/lib.rs` (Rust).

- Rust `run_cloud_inference` (TPM: `est_tokens = len/4`, history `LIMIT 20` + `4000` budget) → Swift `KlieBridge.handleRunInference` (same heuristic, UserDefaults `klie.tpmCounter:*`)
- Rust `get_model_status` / `download_ai_model` → Swift `handleModelStatus` (E2B choice, arm64-only)
- Frontend keeps `apps/desktop/dist` (React) loaded via `WKWebView` (`ContentView.swift`) — no Tauri `invoke` over FFI, pure Swift.

Build: `swift build -c release` inside `apps/klie-apple-silicon` or use `scripts/build-swift-dmg.sh`.
