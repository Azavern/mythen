# Phase 04 · Mobile terminal and session selection

| Period | Status | Commit range or PR | Planning versions |
| --- | --- | --- | --- |
| 2026-12-24 | Partial | `ebedc17` (+ working tree) | Plan 0.2, Blueprint 0.9, Guidelines 0.3, Roadmap 0.2, PRD/Security/Design 0.8 |

## 1. Goal and scope

Implement Phase 04 delivery targets (`FR-011`, `FR-012`, `FR-013`) across `UI-05` and `UI-06`, enforcing controls `SEC-004` and `SEC-007`, and validating the shared `tests/fixtures/switch_during_paste.json` fixture across all three layouts.

Excluded from Phase 04: supervised agent control channels (Phase 05), persistent remote multiplexer reattachment (`tmux`/`screen`, Phase 06), live Chat/history (Phase 07), and remote task stop operations whose identity cannot be established.

## 2. What was built

| Component | File path | Observed behavior | Requirement | Evidence |
| --- | --- | --- | --- | --- |
| PTY channel contract & JSch shell | `core/src/main/kotlin/com/mythen/core/ssh/Ssh.kt`, `JschTransport.kt` | Added `TerminalChannel` and `SshConnection.openTerminal(cols, rows)` using JSch `ChannelShell` (`xterm-256color`, bounded `20..500` x `5..200`); closing a channel disconnects only that shell, preserving the parent SSH session | `FR-011`, `FR-012`, `SEC-004` | `TerminalContractTest` (default `UNSUPPORTED` check); live shell pending phone check |
| `SessionLayout` persistence | `core/src/main/kotlin/com/mythen/core/Models.kt`, `SetupAndConsent.kt` | Added `SessionLayout` (`GROUPED_PANEL`, `QUICK_TABS`, `PERSISTENT_LIST`), backward-compatible `PersistedAppState.sessionLayout`, and `MythenController.setSessionLayout` without mutating drafts or pending consent | `FR-013` | `TerminalContractTest` |
| Core terminal engine & `SEC-007` sanitizer | `core/src/main/kotlin/com/mythen/core/terminal/Terminal.kt` | Immutable `TerminalSessionIdentity`, `SpecialKey` + `encodeCtrlChar`, OSC 52/8 + CSI/DCS/APC/C0 output sanitizer with counters, `BoundedTerminalBuffer` (`131_720` bytes / `1_500` lines), input backpressure (`inputPaused`), coalesced resize, frozen-paste protection, read-only disconnected state, and thread-safe `TerminalWorkspaceManager` | `FR-011`, `FR-012`, `FR-013`, `SEC-004`, `SEC-007` | `TerminalContractTest` (8/8) |
| Android terminal controller | `apps/android/src/main/kotlin/com/mythen/android/terminal/AndroidTerminalController.kt`, `ssh/AndroidSshController.kt` | Per-session daemon open/reader/writer threads, streaming UTF-8 `CharsetDecoder` across read boundaries, throttled ~18 Hz UI output emission, lock gating, clipboard read into preview-only flow, `onProfileDisconnected` hook, and isolated per-session teardown | `FR-011`, `FR-012`, `SEC-004`, `SEC-005` | `assembleDebug`, `lintDebug` (pending live phone test) |
| Bilingual `UI-05` & `UI-06` screens | `apps/android/src/main/kotlin/com/mythen/android/ui/TerminalLabels.kt`, `TerminalScreens.kt`, `Screens.kt`, `SshScreens.kt`, `MainActivity.kt` | `SessionSwitcherSection` (`GROUPED_PANEL`, `QUICK_TABS`, `PERSISTENT_LIST` with host/IP privacy eye toggles and non-focus-stealing alert badges), `TerminalScreen` (dark selectable monospace viewport, resize measurement, status/truncation/sanitization/backpressure/read-only banners, paste preview & frozen-paste warning card, special-key bar with toggleable `Ctrl`, IME composer, explicit disconnect dialog), and `Open terminal` button on connected SSH profiles | `FR-011`, `FR-012`, `FR-013`, `UI-05`, `UI-06`, `SEC-004`, `SEC-007` | `assembleDebug`, `lintDebug` (pending live phone test) |

## 3. Deviations

| Plan | Actual behavior | Reason | CR or DEC |
| --- | --- | --- | --- |
| Temporary PTY lifetime only in Phase 04 | All terminals carry explicit `Temporary` badge and disconnect-risk confirmation dialog | Persistent multiplexer reattachment is scheduled for Phase 06 | Phase 04 plan |

## 4. Reproduction

```powershell
$env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
.\gradlew.bat :core:test --offline --no-daemon
.\gradlew.bat :apps:android:assembleDebug :apps:android:lintDebug --offline --no-daemon
adb -d install -r apps/android/build/outputs/apk/debug/android-debug.apk
adb -d shell am start -W -n com.mythen.app/com.mythen.android.MainActivity
```

## 5. Verification evidence

| Check | Command | Observed result | Date | Status | Coverage and limits |
| --- | --- | --- | --- | --- | --- |
| Core JVM unit tests (offline) | `.\gradlew.bat :core:test --offline --no-daemon` | `BUILD SUCCESSFUL`; 49/49 JUnit 4 tests passed (21 Phase 02 + 18 Phase 03 + 10 Phase 04 `TerminalContractTest`) | 2026-12-24 | `[VERIFIED: :core:test --offline, 2026-12-24]` | Unit/contract tests including `switch_during_paste.json`, >512 KiB flood, `SEC-007` sanitizer, ANSI `clear` / `clearBuffer`, special keys, backpressure, layout persistence, and `savedKeyUri` round-trip |
| Android debug build and lint (offline) | `.\gradlew.bat :apps:android:assembleDebug :apps:android:lintDebug --offline --no-daemon` | `BUILD SUCCESSFUL`; `assembleDebug` and `lintDebug` passed with zero errors (2 pre-existing minor safe-call warnings in `AndroidSshController.kt`) | 2026-12-24 | `[VERIFIED: assembleDebug + lintDebug --offline, 2026-12-24]` | Includes `TerminalScreen`, `SessionSwitcherSection`, Clear shortcut, `+ New terminal`, `Disconnect & remove`, and redesigned 4-option sign-in UI |
| Physical phone install & launch | `adb -d install -r`, `am start -W`, `logcat`, `screencap` | Physical Android 12 (API 31, `arm64-v8a`) phone over USB (no emulator): `Success`, cold launch `4048 ms`, zero `logcat` errors; lock screen screenshot verified crisp (debug-only `FLAG_SECURE` relaxation) | 2026-12-24 | `[VERIFIED: adb -d physical phone, 2026-12-24]` | Release builds retain `FLAG_SECURE` per `SEC-005` |
| Live VPS terminal & `UI-06` 3-layout check on physical Android 12 USB phone | Open 2 numbered terminals, special keys, `clear` + Clear shortcut, multiline paste preview/cancel/freeze-on-switch, 3 switcher layouts, `Disconnect & remove` / read-only removal, and 4-option sign-in | Owner completed all interactive checks on the physical Android 12 USB phone against a real VPS | 2026-12-24 | `[VERIFIED: owner real-VPS physical-phone check, 2026-12-24]` | Single VPS; zero host/IP/credentials/output recorded |
| Shell-only account, 200% font scale, TalkBack, and 10-command outage isolation | Physical-phone accessibility and two-host fault run | Not yet run | 2026-12-24 | `[UNTESTED]` | Required before promoting `FR-011`, `FR-012`, `FR-013` to `VERIFIED` |

## 6. Security checks

- `SEC-004`: Per-session `TerminalChannel`, reader thread, writer executor, bounded output buffer (`131_720` bytes / `1_500` lines), input queue limit (`16_384` bytes), throttled UI updates, and immutable `TerminalSessionIdentity` prevent cross-host flooding or misrouting.
- `SEC-007`: `sanitizeTerminalOutput` strips OSC 52 clipboard requests, OSC 8 link URIs (retaining inert text only), OSC/DCS/APC/PM/SOS, CSI escapes, and unsafe C0/DEL control bytes with cumulative counters and zero external side effects.
- `SEC-005`: No session output or clipboard text is logged; lock state blocks sending input, special keys, paste previews, and opening terminals.

## 7. Known issues and debt

| Description | Impact | Proposed action |
| --- | --- | --- |
| Live VPS PTY interactive checks, shell-only account check, and 200% text audit remain `[UNTESTED]` | Rows stay `IMPLEMENTED` | Execute interactive checks with owner before promoting to `VERIFIED` |
| Minor compiler warning on `TerminalContractTest.kt:389` for `Json { ... }` | Cleanliness only | Clean up if revisiting tests |
| Terminal uses inert plain-text scrollback rather than full VT100/xterm screen-buffer grid | Full-screen TUIs (`vim`, `htop`) render degraded until a dedicated VT renderer is evaluated | Evaluate VT renderer before Phase 05/06 agent CLI ergonomics |

## 8. Configuration, schema and API changes

- Added backward-compatible `sessionLayout: String = "GROUPED_PANEL"` to `PersistedAppState` (schema version `1`; legacy JSON without field defaults to `GROUPED_PANEL`).
- Added `TerminalChannel` interface and default `SshConnection.openTerminal` method in `:core`.

## 9. Changelog entries

- [added-phase-04-terminal-and-switcher.md](../changelog/unreleased/added-phase-04-terminal-and-switcher.md)
- [changed-terminal-and-signin-ergonomics.md](../changelog/unreleased/changed-terminal-and-signin-ergonomics.md)

## 10. Next steps

1. Run `:apps:android:assembleDebug :apps:android:lintDebug`, install on the physical Android 12 USB phone (`adb -d`), and confirm clean launch.
2. Owner tests live VPS terminal (`UI-05`), special keys, paste preview/freeze/cancel, and all three session layouts (`UI-06`).
3. Commit and push Phase 04 once approved, then prepare [Phase 05](../planning/phases/05-agents.md).
