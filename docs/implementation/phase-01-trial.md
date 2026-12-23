# Phase 01 · Android feasibility trial

| Period | Status | Commit range or PR | Planning versions |
| --- | --- | --- | --- |
| 2026-12-23 to 2026-12-24 | Done | `9909b58` to `c3599a9` (+ `DEC-015`) | Plan 0.2, Blueprint 0.9, Guidelines 0.3, Roadmap 0.2, PRD/Security/Design 0.8 |

## 1. Goal and scope

Compare native Android Kotlin (reference baseline) and Tauri 2 (second candidate) using identical offline fixtures and isolated SSH loopback checks under [DEC-014](../decisions/DEC-014-exclude-flutter.md) and [CR-001](../change-requests/CR-001-exclude-flutter-from-shortlist.md). Flutter and Dart are permanently excluded; local `trials/flutter/` artifacts stay untouched and ignored by Git.

This phase is feasibility only. Phase 01 concluded with the product owner selecting Native Android Kotlin in [DEC-015](../decisions/DEC-015-mobile-stack.md); all 60 requirement rows in the [matrix](../traceability.md) remain `PLANNED` pending Phase 02 onward.

- **In scope:** Shared `routing-1` fixture and oracle, Node SSH loopback harness, Kotlin offline trial and USB loopback lab APK, Tauri browser preview and standalone Rust receiver unit tests, and negative/refusal checks covering `SEC-002`, `SEC-003`, `SEC-004`, `SEC-005`, `SEC-008`, and `SEC-020`.
- **Excluded:** Flutter and Dart trials, physical-phone release claims, live VPS/provider credentials, paid services, and production stack selection.

## 2. What was built

| Component | File path | Observed behavior | Requirement | Evidence |
| --- | --- | --- | --- | --- |
| Shared routing fixture | `tests/fixtures/switch_during_paste.json` | Defines duplicate `Build` labels (`A1`, `B1`), agent `A2`, drafts, paste preview, alert, rotate, cancel, and expected receiver journal | Feasibility (`FR-012` to `FR-015` model) | Verified by Node, Kotlin, and Tauri suites |
| Routing model, oracle, and regression tests | `tests/routing/*.mjs` | Rejects wrong destination, duplicate effect, lost action, unrequested effect, stale paste tickets, stale approvals, and post-disconnect setup | Feasibility (`SEC-004`, `SEC-008`, `SEC-020` model) | `node --test` (24 cases in routing) |
| SSH loopback harness | `tests/ssh/hosts.mjs`, `tests/ssh/loopback.test.mjs` | Runs two isolated loopback SSH fixtures, verifies host pins, swaps channels negatively, catches partial writes, and streams 1 MiB across 100 switches | Feasibility (`FR-006`, `FR-015`, `SEC-002`, `SEC-004`) | `node --test` (4 SSH cases) |
| Kotlin offline trial and JVM tests | `trials/kotlin/core/`, `android/`, `test/`, `trial.ps1` | Replays `routing-1`, tests 7 changed identity fields, lock/unlock invalidation, 100 switches, 10 commands during outage, and builds a zero-permission debug APK | Feasibility (`FR-006`, `FR-012` to `FR-016`) | `trial.ps1 -Task test` and `-Task apk` |
| Kotlin USB loopback lab APK | `trials/kotlin/loopback/` | Pins two loopback ECDSA host keys, isolates transcripts, and blocks commands after uncertain send until review | Feasibility (`FR-006`, `FR-015`, `SEC-002`) | `trial.ps1 -Task lab` + USB `adb -d reverse` run |
| Kotlin real-VPS SSH trial APK | `trials/kotlin/vps/` (`-Task vps`) | Pre-auth host-key probe (`PreferredAuthentications=none`), explicit `SHA256:...` fingerprint verification, strict pinned key matching, `bcprov-jdk18on-1.84` Ed25519/X25519 support, in-memory credentials wiped on background/disconnect, `FLAG_SECURE`, and sanitized error codes | Feasibility (`FR-006`, `FR-007`, `FR-008`, `SEC-002`) | `trial.ps1 -Task vps` + owner real-VPS Ed25519 test |
| Tauri web trial and preview | `trials/tauri/web/`, `preview.mjs`, `trial.test.mjs`, `browser-check.cjs` | Replays `routing-1`, enforces route dimensions, lock revocation, and generates offline `trials/tauri/preview/index.html` | Feasibility (`FR-012` to `FR-015`, `SEC-004`, `SEC-008`) | `node --test` (8 Tauri cases) + `preview.mjs` |
| Standalone Rust receiver | `trials/tauri/src-tauri/src/receiver.rs` | Enforces single decision before expiry, disconnect/lock revocation, setup preview binding, and overflow/wrong-controller refusal | Feasibility (`SEC-004`, `SEC-008`, `SEC-020`) | `receiver-tests.exe` (4 Rust tests) |

## 3. Deviations

| Plan | Actual behavior | Reason | CR or DEC |
| --- | --- | --- | --- |
| Three-candidate Phase 01 shortlist (Kotlin, Tauri, Flutter) | Narrowed to Kotlin reference and Tauri 2 comparison; `trials/flutter/` kept local and ignored | Product owner absolute exclusion of Flutter and Dart | [DEC-014](../decisions/DEC-014-exclude-flutter.md), [CR-001](../change-requests/CR-001-exclude-flutter-from-shortlist.md) |
| Gradle-based Kotlin Android build | `trials/kotlin/trial.ps1` invokes Studio's bundled JBR, `kotlinc`, `D8`, `AAPT2`, `zipalign`, and `apksigner` directly | Keeps offline Phase 01 builds zero-dependency without network fetches | Reversible trial deviation; re-evaluate for Phase 02 |
| Full Tauri 2 Android shell and WebView recreation test | Web JS model and standalone Rust `receiver.rs` tested; native Tauri Android APK not built | Rust/Cargo/Tauri Android toolchain and NDK/CMake not configured locally | Pending toolchain review in Phase 01 next steps |

## 4. Reproduction

1. Run from the repository root in Windows PowerShell with Node.js `v24.22.1`, Android Studio bundled JBR `25.0.4` / Kotlin `2.4.0-release-281`, Android SDK platform 36, and Build Tools `37.0.0`.
2. Ensure `tests/ssh/node_modules/.mythen-known-hosts` exists before running `-Task lab` (generated by `node tests/ssh/hosts.mjs` during SSH lab setup).
3. No personal accounts, external networks, or paid providers are required.

```powershell
node --test tests/routing/replay.test.mjs tests/routing/workload.test.mjs tests/routing/authority.test.mjs tests/ssh/loopback.test.mjs trials/tauri/trial.test.mjs
node trials/tauri/preview.mjs
& ./trials/tauri/preview/receiver-tests.exe
powershell -NoProfile -ExecutionPolicy Bypass -File ./trials/kotlin/trial.ps1 -Task test
powershell -NoProfile -ExecutionPolicy Bypass -File ./trials/kotlin/trial.ps1 -Task apk
powershell -NoProfile -ExecutionPolicy Bypass -File ./trials/kotlin/trial.ps1 -Task lab
```

Note: PowerShell `ExecutionPolicy Bypass` is needed on workstations where local `.ps1` execution is restricted.

## 5. Verification evidence

| Check | Command | Observed result | Date | Status | Coverage and limits |
| --- | --- | --- | --- | --- | --- |
| Docs structure and reverse links | `node docs/_meta/check-docs.mjs --phases` and `--reverse` | Exit 0 (`58` Markdown files before fragments; `61` with fragments, `597` local links, `14` decisions, `15` phases, `60` requirements) | 2026-12-24 | `[VERIFIED: node docs/_meta/check-docs.mjs, 2026-12-24]` | Structure and link checks only; no runtime proof |
| Shared routing, SSH loopback, and Tauri JS tests | `node --test tests/routing/*.test.mjs tests/ssh/loopback.test.mjs trials/tauri/trial.test.mjs` | Exit 0: 36 tests, 36 passed, 0 failed (`1246.35 ms`, Node `v24.22.1`) | 2026-12-24 | `[VERIFIED: node --test, 2026-12-24]` | Synthetic routing and local Node SSH loopback only |
| Tauri offline preview generator | `node trials/tauri/preview.mjs` | Exit 0: generated `trials/tauri/preview/index.html` (`routing-1`) | 2026-12-24 | `[VERIFIED: node trials/tauri/preview.mjs, 2026-12-24]` | Browser rendering not re-run in this check |
| Standalone Rust receiver tests | `& ./trials/tauri/preview/receiver-tests.exe` | Exit 0: 4 passed, 0 failed (`0.00 s`) | 2026-12-24 | `[VERIFIED: receiver-tests.exe, 2026-12-24]` | Prebuilt standalone binary; no Tauri IPC or WebView |
| Kotlin JVM fixture and regression suite | `powershell -NoProfile -ExecutionPolicy Bypass -File ./trials/kotlin/trial.ps1 -Task test` | Exit 0: 13/13 `PASS` lines (Kotlin `2.4.0-release-281`, OpenJDK `25.0.4`); JBR warned on deprecated `sun.misc.Unsafe::invokeCleaner` | 2026-12-24 | `[VERIFIED: trial.ps1 -Task test, 2026-12-24]` | Deterministic JVM simulation only |
| Kotlin offline debug APK | `powershell -NoProfile -ExecutionPolicy Bypass -File ./trials/kotlin/trial.ps1 -Task apk` | Exit 0: `local.mythen.trial.kotlinapp` verified v2/v3, 1 signer, zero permissions; JBR warned on restricted `System::loadLibrary` | 2026-12-24 | `[VERIFIED: trial.ps1 -Task apk, 2026-12-24]` | Build, signing, and alignment |
| Kotlin USB loopback lab APK | `powershell -NoProfile -ExecutionPolicy Bypass -File ./trials/kotlin/trial.ps1 -Task lab` | Exit 0: `local.mythen.trial.loopback` verified v2/v3, 1 signer, `android.permission.INTERNET` only | 2026-12-24 | `[VERIFIED: trial.ps1 -Task lab, 2026-12-24]` | Build, pin embedding, and signing |
| Physical phone: offline Kotlin APK | `adb -d install -r`, `am start -W`, `uiautomator`, `input tap`, `dumpsys meminfo`, `logcat` | Physical Android 12 (API 31, `arm64-v8a`) phone over USB (no emulator): cold launch `977 ms`, `TOTAL PSS: 91322 KB` (`RSS: 171248 KB`); `Replay fixture` -> `PASS · routing-1`; `Test Keystore` -> `PASS · Android Keystore`; `EN`/`ID` toggle preserved `B1` and `draft-b1`; `Simulate A2 alert` kept `B1` selected; `Review paste` -> `Cancel` preserved `B1` and `draft-b1`; zero app errors in `logcat` | 2026-12-24 | `[VERIFIED: adb -d physical phone, 2026-12-24]` | Covers app install, launch, fixture replay, OS Keystore EC sign/verify/delete, locale toggle, and paste cancel; no TalkBack/200% text/p95/endurance yet |
| Physical phone: USB loopback SSH lab | `node tests/ssh/hosts.mjs`, `adb -d reverse` (`24681`, `24682`), `adb -d install -r`, `am start -W`, `uiautomator`, `input tap/text`, teardown | Physical Android 12 (API 31, `arm64-v8a`) phone over USB (no emulator): cold launch `667 ms`, `TOTAL PSS: 87522 KB` (`RSS: 176964 KB`); `A1 · Build` pinned `alpha@127.0.0.1:24681`, `pwd` -> `/lab/project-a`; `B1 · Build` pinned `bravo@127.0.0.1:24682`, `pwd` -> `/lab/project-b`; switching back to `A1` retained `A1` transcript only; zero app errors in `logcat`; reverses and fixture stopped cleanly | 2026-12-24 | `[VERIFIED: adb -d reverse USB SSH lab, 2026-12-24]` | Two isolated loopback SSH fixtures only; no real VPS, key auth, or uncertain-send network drop test yet |
| Physical phone: real-VPS SSH trial (Ed25519) | `powershell -NoProfile -ExecutionPolicy Bypass -File ./trials/kotlin/trial.ps1 -Task vps`, `adb -d install -r`, `am start -W`, owner interactive VPS check | After adding local `bcprov-jdk18on-1.84.jar` (hash-verified) and configuring `com.jcraft.jsch.bc.*` (see [LRN-001](../learnings/LRN-001-jsch-android-ed25519-bcprov.md) and [LRN-002](../learnings/LRN-002-ssh-key-import-ux.md)): APK `2.71 MB` (`classes.dex` `7.58 MB`), v2/v3 verified, 1 signer, `INTERNET` only, cold launch `2544 ms`, zero `logcat` errors. Owner confirmed host-key check and Ed25519 key login to a real VPS succeeded using a temporary test key (local key files deleted immediately after; no host/IP/user/key recorded). | 2026-12-24 | `[VERIFIED: real-VPS owner check on physical Android 12 USB phone, 2026-12-24]` | Single user-authorized VPS with unencrypted temporary Ed25519 key; passphrase-protected key, password auth, host-key change refusal on real VPS, and live PTY remain `[UNTESTED]` |
| Remaining physical-phone NFR checks | TalkBack, 200% text scaling, tap-to-frame p95 (200 ms target), battery, 30-min endurance, process death | Not executed in this session | 2026-12-24 | `[UNTESTED]` | Required before Phase 01 exit and stack selection |
| Tauri 2 Android shell and WebView recreation | Android APK build, Rust/WebView bridge isolation, lifecycle tests | Toolchain not installed/configured locally | 2026-12-24 | `[UNTESTED]` | Blocks equal Android comparison with Kotlin |
| Live VPS and provider integrations | Real Ubuntu/Debian hosts, CLI logins, API chat replies, Telegram alerts | Outside Phase 01 scope | 2026-12-24 | `[UNTESTED]` | Separate consent required per AGENTS.md |

## 6. Security checks

- **Verified offline/loopback negative cases:** `SEC-002` (SSH host-pin mismatch refused before auth; 7 changed identity fields rejected in Kotlin), `SEC-003` (zero permissions on offline Kotlin APK; `INTERNET` only on loopback lab APK), `SEC-004` (duplicate `Build` labels and swapped SSH channels rejected; paste tickets invalidated by cancel, switch, and replacement preview), `SEC-005` (lock revokes pending approval authority across Node, Kotlin, and Rust models), `SEC-008` (single decision per action, duplicate/stale/expired/wrong-controller IDs rejected), and `SEC-020` (disconnect and expiry invalidate pending setup previews without stale effects).
- **Residual risks:** Lock is simulated in both trials; no PTY or ANSI escape parser exists yet; JSch `0.2.16` lab client uses `PreferredAuthentications=none` for local fixture testing only; Tauri WebView bridge isolation on Android remains untested.

## 7. Known issues and debt

| Description | Impact | Proposed action |
| --- | --- | --- |
| Physical Android phone measurements (NFR-001 through NFR-010) remain `[UNTESTED]` | Blocks Phase 01 exit and stack decision | Execute Kotlin APK and loopback lab walkthroughs on target Android device or emulator |
| Tauri 2 Android toolchain (Rust targets, NDK/CMake) missing from local environment | Cannot compare Tauri Android WebView behavior against Kotlin yet | Confirm whether to provision Tauri Android toolchain or narrow to Kotlin via owner decision |
| JBR 25 emits warnings for `Unsafe::invokeCleaner` (`kotlinc`) and `System::loadLibrary` (`apksigner`) | Non-blocking now; future JDK may block restricted native access | Revisit JDK version and `--enable-native-access` when adopting Gradle in Phase 02 |
| `trials/tauri/browser-check.cjs` was not re-run in this session | Headless Edge rendering checks remain unconfirmed for current run | Re-run when Playwright and Edge are available locally |
| Manual private-key paste caused `Invalid private key format` when `BEGIN`/`END` lines were omitted ([LRN-002](../learnings/LRN-002-ssh-key-import-ux.md)) | High onboarding friction on mobile | Prefer in-app keygen, file-picker import, and local `BEGIN`/`END` validation in Phase 03 (`FR-008`, `UI-03`) |

## 8. Configuration, schema and API changes

- `.gitignore`: ignores `/trials/flutter/` (owner-excluded experiment) and `/bridge/` (local agent coordination mailbox; never committed).
- `docs/_meta/check-docs.mjs`: validates YAML frontmatter and short summary rules for `docs/changelog/unreleased/*.md` fragments (`added|changed|deprecated|removed|fixed|security`).
- `tests/fixtures/switch_during_paste.json`: `routing-1` (`version: 1`) shared contract consumed by Node, Kotlin, and Tauri trials.

## 9. Changelog entries

- [added-kotlin-session-trial.md](../changelog/unreleased/added-kotlin-session-trial.md)
- [added-loopback-terminal.md](../changelog/unreleased/added-loopback-terminal.md)
- [added-tauri-session-trial.md](../changelog/unreleased/added-tauri-session-trial.md)

## 10. Next steps

1. Phase 01 is closed by [DEC-015](../decisions/DEC-015-mobile-stack.md) (Native Android Kotlin selected). Keep `/bridge/` and `/trials/flutter/` ignored in Git and disposable `trials/` code separate from production modules.
2. Start [Phase 02](../planning/phases/02-foundation.md): scaffold `apps/android/` with clean Gradle/Kotlin build commands, establish APP/STORE/SETUP boundaries, UI-10 lock, UI-01/UI-12 bilingual practice/skip/replay, and UI-04 consent preview.
3. Carry forward remaining physical-phone NFR checks (over USB ADB, no emulator: TalkBack, 200% text scaling, tap-to-frame p95 latency, battery, 30-min endurance, process death) into Phase 02 through Phase 11, and apply [LRN-001](../learnings/LRN-001-jsch-android-ed25519-bcprov.md) and [LRN-002](../learnings/LRN-002-ssh-key-import-ux.md) in Phase 03.
