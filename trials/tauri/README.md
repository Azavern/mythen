# Mythen · Tauri 2 feasibility trial

Run these checks from the repository root in PowerShell. The [Phase 01 trial](../../docs/planning/phases/01-trial.md) uses the shared [routing-1 fixture](../../tests/fixtures/switch_during_paste.json). Use synthetic text only. All effects stay in memory. No shell, SSH connection, provider or filesystem operation runs from the trial UI.

## Browser preview

With Node.js 24, run the tests and generate the offline page.

```powershell
node --test --test-isolation=none trials/tauri/trial.test.mjs
node trials/tauri/preview.mjs
```

Open `trials/tauri/preview/index.html` locally. It runs the JavaScript receiver. Regenerate after changing the web files or fixture.

1. Send a marker to B1. Start a draft, preview a paste, trigger an A2 alert, rotate the viewport and cancel. Check that the draft stays on B1. The receiver log should contain only the marker's B1 entry.
2. Review A2 and deny once. Open A1 and preview setup. Try cancel, disconnect or a 60-second timeout before approving a fresh preview. Only confirmed steps should reach the log.
3. Test an identity mismatch while disconnected, then verify the original identity. Lock during a request and unlock. No decision should be sent. Switch between English and Indonesian to repeat.

Optional browser check with an existing local Playwright installation and Microsoft Edge available to Node. The test launches a temporary headless profile and loads the generated page offline.

```powershell
node trials/tauri/browser-check.cjs
```

## Standalone Rust receiver

Use an x64 MSVC developer shell with `rustc`, a linker and Windows SDK libraries on the process paths. No Cargo dependencies are required for this check. The preview command above creates the ignored output directory.

```powershell
rustc --edition=2021 --test trials/tauri/src-tauri/src/receiver.rs -o trials/tauri/preview/receiver-tests.exe
./trials/tauri/preview/receiver-tests.exe
```

The Rust unit tests use synthetic routes. A native build would embed the shared JSON and route actions through the Rust receiver. The PNG and ICO files render the trial's own inline M mark at 64 × 64.

## Limits

The trial uses a text echo, two terminals, one agent and one fixed simulated setup action. It models a host mismatch by changing the host generation. Lock and verification are simulations. Each session supports one pending action. Reloading the browser preview resets its journal and drafts.

Native Cargo dependencies, Tauri IPC, WebView recreation, Android builds, real host trust, device lock, keyboard input, TalkBack and device latency remain untested. The native shell needs a separately reviewed Tauri 2 toolchain and Android prerequisites. Keep local tools and generated outputs in ignored directories.
