# Mythen working state

Updated 2026-12-27 · Personal Android v1.0.0-rc.1 integrated · Pending physical phone & real-VPS qualification

## 1. Resume here

The owner requested implementation against the [15-phase plan](../planning/ROADMAP.md) at `857666d` and coordinated work on each candidate. Start with [Phase 01](../planning/phases/01-trial.md) and the [phase index](../implementation/README.md). The shared fixture in `tests/fixtures/` is the contract. Candidate code stays in separate directories under `trials/`. Keep synthetic results, SSH integration, emulator observations and physical phone evidence separate.

Native Android Kotlin is selected for Phase 02 onward under [DEC-015](../decisions/DEC-015-mobile-stack.md). Flutter and Dart remain permanently excluded under [DEC-014](../decisions/DEC-014-exclude-flutter.md) and [CR-001](../change-requests/CR-001-exclude-flutter-from-shortlist.md), with `trials/flutter/` kept local and ignored. Test Android builds on the physical phone over USB (`adb -d`, no emulator). The owner prioritizes useful working features and tests of safety, authority and data integrity. Avoid assertions about incidental labels and formatting.

**Current revisions.** Apply plan 0.2, blueprint 0.9, guidelines 0.3, roadmap 0.2 and the revised Phase 01 plan with PRD, security and design 0.8. The historical approvals below describe the original review.

On 2026-12-23 the owner approved [discovery](DISCOVERY.md) at `1c2cc7d`, [the Gate 2 plan](PLAN.md) at `09fe9ae`, [PRD 0.8](../planning/PRD.md) at `e79d0f2` and [blueprint 0.8](../planning/BLUEPRINT.md) at `f3eac64`. The owner then approved [security 0.8](../planning/SECURITY.md), [design 0.8](../planning/DESIGN.md) and [engineering guidelines 0.2](../planning/GUIDELINES.md) at `5271fce`, followed by [AGENTS.md](../../AGENTS.md) at `ab5a192`. Read [the map](../README.md) and [the matrix](../traceability.md) before editing.

## 2. Owner decisions

- [DEC-001](../decisions/DEC-001-infrastructure.md) · [DEC-002](../decisions/DEC-002-rollout.md) · [DEC-003](../decisions/DEC-003-setup.md)
- [DEC-004](../decisions/DEC-004-sessions.md) · [DEC-005](../decisions/DEC-005-workspaces.md) · [DEC-006](../decisions/DEC-006-governance.md) · [DEC-007](../decisions/DEC-007-access.md)
- [DEC-008](../decisions/DEC-008-chat-history.md) · [DEC-009](../decisions/DEC-009-personal-retention.md) · [DEC-010](../decisions/DEC-010-cleanup-consent.md)
- [DEC-011](../decisions/DEC-011-selective-backup.md) · [DEC-012](../decisions/DEC-012-session-persistence.md) · [DEC-013](../decisions/DEC-013-notifications.md)
- [DEC-014](../decisions/DEC-014-exclude-flutter.md) · Kotlin reference and Tauri comparison only
- [DEC-015](../decisions/DEC-015-mobile-stack.md) · Select Native Android Kotlin for Phase 02 onward

## 3. Active assumptions and questions

- [ASSUMPTION] Use a grouped panel, device language, a one-minute background lock, Balanced where enforceable and Chat-only invitation defaults as examples pending review. The three session layouts and configurable autonomy are required.
- [ASSUMPTION] A separate VPS console is available for verifying identity and recovering from a lost phone. Test this before relying on it.
- [ASSUMPTION] A new Chat storage preference applies to future conversations. Existing conversations retain their original locations.
- [ASSUMPTION] Start with both personal limits off. Preview older conversations first and count their size once. Do not remove active work.
- [ASSUMPTION] Use a user-held encrypted file, a separate passphrase and a conflict preview for personal backups. Recheck these proposals during design review.
- [NEEDS VERIFICATION] Test the terminal multiplexer and each agent control channel independently before offering persistent mode on a specific host.
- [NEEDS VERIFICATION] Test Android permission denial, optional Telegram pairing, delivery with the app closed and deactivation using a user-authorized destination.
- [UNDECIDED] Select supported OS versions, production SSH library (`SSHJ` vs `JSch` + `bcprov`), Windows desktop stack and shared enforcement (mobile stack resolved in [DEC-015](../decisions/DEC-015-mobile-stack.md)). Confirm release markets, log retention, a monitored private reporting channel, responders and response targets before promising support.
- Publication expenses are deferred. No additional development spending is authorized.

## 4. Evidence and next action

The working repository is [Azavern/mythen](https://github.com/Azavern/mythen). PRD 0.8 covers 43 personal Android features, 10 quality targets and seven later features. There is no application build, release or license file yet.

**Gate 3 handoff.** In response to the [consistency audit](audits/2026-12-23-consistency.md) at `4ee7401`, the owner directed engineering to plan every phase now and raise only consequential decisions. The [provider](../research/providers.md) and [platform](../research/platforms.md) notes distinguish example defaults and menu paths from requirements. This authorization covers planning through release readiness. Implementation, live access, spending and publication have separate boundaries.

**Delivery plan.** The matrix links each requirement to one proposed plan. Phase 01 is an investigation. Phases 02 to 11 target 43 personal features and ten quality requirements. Phases 12 and 13 cover five collaboration requirements. Phases 14 and 15 cover Windows and Android local Chat in an open order. Use the [release and maintenance plan](../planning/RELEASE.md) at each milestone.

**Agent guide walkthroughs at approval.** These are document checks only. The table shows primary references. Use the matrix for dependent screens, components and controls.

| Example | Expected handling |
| --- | --- |
| FR-013 · Quick tabs | SESSION, UI-06, SEC-004. Keep focus and drafts isolated. An in-scope implementation needs an added fragment and phase evidence |
| FR-007 · Host identity mismatch | LINK, UI-03, SEC-002. Stop before authentication. A future defect correction needs a zero-credential regression test and coordinated security fragment |
| FR-049 · Proposed approval from Telegram | NOTIFY, UI-11, SEC-012. Preserve the prohibition. Route any proposed change through owner and security review before revising the baseline |

## 5. Planning checks on 23 December 2026

- [VERIFIED: `node docs/_meta/check-docs.mjs --phases`] All 15 plan files, prerequisites, 60 unique delivery targets and matrix links agree. The roadmap diagram matches the 17 dependencies in the table. The 60 pre-existing rows match revision `4ee7401` after excluding the new Plan column. All statuses remain PLANNED with no actual phase assigned.
- [VERIFIED: `node docs/_meta/check-docs.mjs --reverse`] All 60 scenarios and 68 PRD section references resolve. All 538 assignments to 12 components, 16 screens and 21 controls remain intact.
- The first run of the extended checker failed because a per-row variable masked the plan lookup. Renamed the lookup and reran the checks. All 22 in-memory negative cases were rejected, including circular or missing prerequisites, duplicate targets, stale references and an unsupported VERIFIED claim.
- [UNTESTED] Application builds, actual SSH endpoints, phone behavior, current provider compatibility and live delivery remain unverified. The tool inventory in Phase 01 is limited to local discovery. The implementation plan does not commit to dates, spending or a public release.

## 6. Phase 01 checks on 24 December 2026

See [phase-01-trial.md](../implementation/phase-01-trial.md) for full reproduction steps, deviations, security checks, and known debt.

- [VERIFIED: `node --test tests/routing/*.test.mjs tests/ssh/loopback.test.mjs trials/tauri/trial.test.mjs`, 2026-12-24] 36/36 passed (Node `v24.22.1`, `1246.35 ms`), covering shared routing, authority regressions, local SSH loopback, and Tauri JS simulation.
- [VERIFIED: `node trials/tauri/preview.mjs` and `receiver-tests.exe`, 2026-12-24] Offline preview generated (`routing-1`); 4/4 standalone Rust receiver tests passed.
- [VERIFIED: `trials/kotlin/trial.ps1 -Task test`, `-Task apk`, and `-Task lab`, 2026-12-24] 13/13 JVM test assertions passed; offline debug APK (`local.mythen.trial.kotlinapp`, zero permissions) and USB loopback lab APK (`local.mythen.trial.loopback`, `INTERNET` only) built, aligned, and verified v2/v3 (Kotlin `2.4.0-release-281`, OpenJDK `25.0.4`).
- [VERIFIED: `adb -d` physical Android 12 (API 31, `arm64-v8a`) phone over USB, 2026-12-24] Owner directed physical-phone USB ADB testing only (no emulator). Offline Kotlin APK: cold launch `977 ms`, `TOTAL PSS: 91322 KB`, `PASS · routing-1`, `PASS · Android Keystore`, `EN`/`ID` toggle preserved `B1` and `draft-b1`, `Simulate A2 alert` and `Review paste` -> `Cancel` kept `B1` selected, zero `logcat` errors. USB loopback SSH lab (`adb -d reverse`): cold launch `667 ms`, `TOTAL PSS: 87522 KB`, `A1` (`alpha`, `/lab/project-a`) and `B1` (`bravo`, `/lab/project-b`) connected with pinned keys and isolated transcripts, zero `logcat` errors, reverse forwards and fixture torn down.
- [VERIFIED: real-VPS owner check on physical Android 12 USB phone, 2026-12-24] Temporary `trials/kotlin/vps/` (`local.mythen.trial.vps`) succeeded on a real VPS using a temporary Ed25519 key after bundling local `bcprov-jdk18on-1.84.jar` for JSch `0.2.16` (recorded in [LRN-001](../learnings/LRN-001-jsch-android-ed25519-bcprov.md)). Local temporary key files were deleted after confirmation; zero host/credential details recorded.
- `.gitignore` now ignores both `/trials/flutter/` and `/bridge/`.
- [UNTESTED] Remaining physical-phone NFR checks (TalkBack, 200% text scaling, p95 latency, battery, endurance, process death), passphrase/password/mismatch checks on a real VPS, and live provider routes carry forward into Phase 02 through Phase 11.

## 7. Phase 02 checks on 24 December 2026

See [phase-02-foundation.md](../implementation/phase-02-foundation.md). Matrix rows `FR-001`, `FR-002`, `FR-003`, `FR-009`, `FR-023`, `FR-027`, and `NFR-009` are now `VERIFIED` (the other 53 rows remain `PLANNED`).

- [VERIFIED: `.\gradlew.bat :core:test --offline --no-daemon`, 2026-12-24] 21/21 JUnit 4 tests passed (0 failures, 0 errors, 0 skipped).
- [VERIFIED: `.\gradlew.bat :apps:android:assembleDebug :apps:android:lintDebug --offline --no-daemon`, 2026-12-24] `android-debug.apk` built (`compileSdk = 37`, `minSdk = 26`, `targetSdk = 36`), lint passed, zero `INTERNET` permission (`aapt2 dump permissions`).
- [VERIFIED: `adb -d` physical Android 12 (API 31, `arm64-v8a`) phone over USB, 2026-12-24] Install `Success`, cold launch `4342 ms`, `TOTAL PSS: 140789 KB`, zero `logcat` errors; `UI-10` lock screen rendered in Indonesian (`Mythen terkunci`, `Buka kunci Mythen`, `Mode offline: tanpa izin jaringan`).
- [VERIFIED: owner physical-phone walkthrough, 2026-12-24] Interactive walkthrough (`UI-10` unlock, `UI-01` practice/skip, `UI-06` draft, `UI-04` decline/approve/disconnect/unknown, `UI-12` EN/ID toggle and replay preserving draft) completed on the physical Android 12 USB phone. Dedicated TalkBack and 200% font-scale audit remains open for Phase 11 (`NFR-006`, `NFR-007`).

## 8. Phase 03 checks on 24 December 2026

See [phase-03-ssh.md](../implementation/phase-03-ssh.md). `agy` took over Phase 03 after Codex hit its weekly limit. Matrix rows `FR-005`, `FR-006`, `FR-007`, `FR-008`, and `NFR-004` are now `IMPLEMENTED` (7 `VERIFIED`, 5 `IMPLEMENTED`, 48 `PLANNED`).

- [VERIFIED: `.\gradlew.bat :core:test --offline --no-daemon`, 2026-12-24] 37/37 JUnit 4 tests passed (21 Phase 02 + 16 Phase 03 SSH contract, security, and isolation tests).
- [VERIFIED: `.\gradlew.bat :apps:android:assembleDebug :apps:android:lintDebug --offline --no-daemon`, 2026-12-24] `android-debug.apk` (`0.3.0-dev`), zero warnings in `compileDebugKotlin`, lint passed, adaptive WebP app icon (`96.77%` smaller than source PNG) verified in `aapt2 dump badging`, `INTERNET` permission declared.
- [VERIFIED: `adb -d` physical Android 12 (API 31, `arm64-v8a`) phone over USB, 2026-12-24] Install `Success`, cold launch `3346 ms`, zero `logcat` errors.
- [VERIFIED: owner real-VPS physical-phone check, 2026-12-24] Owner verified the new app icon, polished UI, global and per-item host/IP eye toggles, 3-step `Verify server identity` (`sudo` toggle and neutral placeholder), and live SSH connection to a real VPS (no host/IP/credentials recorded).
- [UNTESTED] Isolated two-host 60s outage test and Ubuntu LTS / Debian Stable image matrix remain open before promoting `FR-005` through `FR-008` and `NFR-004` from `IMPLEMENTED` to `VERIFIED`.

## 9. Phase 04 checks on 24 December 2026

See [phase-04-terminal.md](../implementation/phase-04-terminal.md). Phase 03 was committed and pushed at `ebedc17`. Matrix rows `FR-011`, `FR-012`, and `FR-013` are now `IMPLEMENTED` (7 `VERIFIED`, 8 `IMPLEMENTED`, 45 `PLANNED`).

- [VERIFIED: `.\gradlew.bat :core:test --offline --no-daemon`, 2026-12-24] 49/49 JUnit 4 tests passed (including `switch_during_paste.json` across all 3 `SessionLayout` modes, >512 KiB flood isolation, `SEC-007` sanitization, ANSI `clear` / `clearBuffer`, special keys, resize coalescing, backpressure, layout persistence, and `savedKeyUri` round-trip/legacy JSON).
- [VERIFIED: `.\gradlew.bat :apps:android:assembleDebug :apps:android:lintDebug --offline --no-daemon`, 2026-12-24] `BUILD SUCCESSFUL`; `lintDebug` passed with zero errors; `check-docs.mjs --phases` and `--reverse` passed.
- [VERIFIED: `adb -d` physical Android 12 (API 31, `arm64-v8a`) phone over USB, 2026-12-24] Install `Success`, cold launch `4048 ms`, zero `logcat` errors; lock screen screenshot inspected crisp (`FLAG_SECURE` relaxed only in debuggable builds; release builds remain protected under `SEC-005`).
- [VERIFIED: owner real-VPS physical-phone check, 2026-12-24] Owner verified the 6-step Phase 04 walkthrough plus all 5 follow-up UX improvements (`clear` + Clear shortcut, `+ New terminal` numbering, `Disconnect & remove` / `Remove session`, saved SAF key location, ready-to-paste `authorized_keys` command) and the redesigned 4-option `Try another way` sign-in UI. No host/IP/credentials/output recorded.
- [UNTESTED] Shell-only account, 200% font scale, TalkBack, and two-host 10-command outage isolation remain open before promoting `FR-011`, `FR-012`, and `FR-013` from `IMPLEMENTED` to `VERIFIED`.

## 10. Phase 05 checks on 24 December 2026

See [phase-05-agents.md](../implementation/phase-05-agents.md). Collapsible active sessions and `Review server check` info popup were pushed at `c2cdedd` (after `b466f0a`). Matrix rows `FR-016`, `FR-017`, `FR-019`, and `FR-026` are now `IMPLEMENTED` (7 `VERIFIED`, 12 `IMPLEMENTED`, 41 `PLANNED`).

- [VERIFIED: `.\gradlew.bat :core:test --offline --no-daemon`, 2026-12-24] 63/63 JUnit 4 tests passed (including 14 new `AgentSupervisionTest` tests).
- [VERIFIED: `.\gradlew.bat :apps:android:assembleDebug :apps:android:lintDebug --offline --no-daemon`, 2026-12-24] `BUILD SUCCESSFUL in 3m 35s`; `lintDebug` passed with zero errors; `check-docs.mjs --phases` and `--reverse` passed.
- [VERIFIED: `adb -d` physical Android 12 (API 31, `arm64-v8a`) phone over USB, 2026-12-24] Install `Success`, cold launch `3485 ms`, zero `logcat` errors.
- [VERIFIED: owner physical-phone check, 2026-12-24] Owner completed interactive review of collapsible active sessions, `Review server check` info popup, `UI-09` AI CLI guides (info popup and `FR-026` cancel preview), and labeled `[SIMULATED]` `UI-07` supervision screen.
- [UNTESTED] Live authorized Codex/Claude Code/Antigravity daemons remain open before promoting `FR-016`, `FR-017`, `FR-019`, and `FR-026` from `IMPLEMENTED` to `VERIFIED`.

## 11. Personal Android v1.0.0-rc.1 integration checks on 27 December 2026

See [phase-11-personal.md](../implementation/phase-11-personal.md) and phase records 06 through 10. Continued from Codex's `codex/personal-integration` tree (based on `fba8bc8`). Added `FR-041` automatic cleanup execution/revocation, compensating multi-store restore rollback (`FR-044`), `QualificationAuditTest` (`NFR-005`, `NFR-008`), and EN/ID + accessibility (`48.dp` targets, `liveRegion`, `imePadding`, scrollability) hardening.

- [VERIFIED: `.\gradlew.bat :core:test --rerun-tasks --offline --no-daemon`, 2026-12-27] 129/129 JUnit 4 tests passed (0 failures, 0 errors, 0 skipped), including 1,000-switch identical-label bounded scrollback soak test (`QualificationAuditTest`).
- [VERIFIED: `node --test tests/routing/*.test.mjs tests/ssh/loopback.test.mjs`, 2026-12-27] 28/28 passed.
- [VERIFIED: `.\gradlew.bat :apps:android:assembleDebug :apps:android:assembleRelease :apps:android:lintDebug :apps:android:lintRelease --offline --no-daemon`, 2026-12-27] `BUILD SUCCESSFUL in 2m 48s` (100/100 tasks executed; UI clarity polish, root-tab server switcher & offline CTAs, P2 ID localization, floating rounded bottom navbar with gradient fade included); R8 release APK (`4610535` bytes, SHA-256 `0e447fe501ad1ee1b6bbf806fbf44268e28f2ac3905f02e201c4eb484fef31a3`) and debug APK (`23372629` bytes, SHA-256 `74f11cf8c7edf2c3515d63770de6ea6286afcfc6db2511c3d1f684954121f6bc`) produced; `aapt2 dump permissions` shows `INTERNET` and `POST_NOTIFICATIONS` only.
- [VERIFIED: `adb -d` physical Android USB phone, 2026-12-27] In-place upgrade from `0.3.0-dev` (`versionCode=2`) to `1.0.0-rc.1` (`versionCode=100`) preserved saved data, cold launch `Status: ok` (`TOTAL PSS: 168988 KB`, zero Mythen crashes), `am kill` process-death recovery passed (`ZERO_CRASHES`), `font_scale 2.0 -> 1.0` passed with zero crashes, `FLAG_SECURE` blocked `screencap`, and owner confirmed overall end-to-end flows passed before final UI clarity polish.
- [UNTESTED] Warmed `NFR-003` tap-to-frame p95, dedicated TalkBack audio walkthrough, 30-minute endurance (`NFR-010`), live closed-app Telegram delivery, and signed release APK install remain open.
