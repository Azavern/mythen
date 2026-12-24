# Phase 05 · CLI setup and supervised agents

| Period | Status | Commit range or PR | Planning versions |
| --- | --- | --- | --- |
| 2026-12-24 | Partial | `c2cdedd` (+ working tree) | Plan 0.2, Blueprint 0.9, Guidelines 0.3, Roadmap 0.2, PRD/Security/Design 0.8 |

## 1. Goal and scope

Implement Phase 05 delivery targets (`FR-016`, `FR-017`, `FR-019`, `FR-026`) across `UI-07` and `UI-09`, enforcing controls `SEC-003`, `SEC-007`, `SEC-008`, `SEC-009`, and `SEC-010`.

Excluded from Phase 05: unverified live vendor daemon integrations, automatic package installation, token capture from external CLIs, and autonomous approval guessing from unstructured terminal output.

## 2. What was built

| Component | File path | Observed behavior | Requirement | Evidence |
| --- | --- | --- | --- | --- |
| CLI guides & live test transparency | `core/src/main/kotlin/com/mythen/core/agent/AgentSupervision.kt` | `CliTool` (`CODEX`, `CLAUDE_CODE`, `ANTIGRAVITY`), `DefaultCliSpecs` (official docs, binary checks, login separation, uninstall hints, `structuredAdapterAvailable = false`), `CliGuideManager` (cancelled test = 0 requests, sign-in stays `LOGGED_IN_UNVERIFIED`, manual observation separate from `VERIFIED_STRUCTURED`) | `FR-019`, `FR-026`, `SEC-003`, `SEC-010` | `AgentSupervisionTest` |
| Enforceable autonomy policy | `core/src/main/kotlin/com/mythen/core/agent/AgentSupervision.kt` | `resolveAutonomy` intersects tool, host, and user limits without widening; `AUTOMATIC` still blocks forbidden actions and setup steps lacking explicit consent; changing level never answers pending requests or affects sibling runs | `FR-017`, `SEC-009` | `AgentSupervisionTest` |
| Supervised agent engine & strict parser | `core/src/main/kotlin/com/mythen/core/agent/AgentSupervision.kt` | Strict non-lenient `parseStructuredAgentEvent` rejects prompt-like terminal lines and malformed JSON with 0 decisions; `AgentSupervisionController` enforces `runId`, `controllerGeneration`, `hostEpoch`, `revision`, expiry, conflicting `requestId` reuse, distinct `ACKNOWLEDGED` vs `COMPLETED`, and `FallbackRequired` on lost adapter | `FR-016`, `SEC-007`, `SEC-008`, `SEC-009` | `AgentSupervisionTest` (14/14) |
| Android agent controller | `apps/android/src/main/kotlin/com/mythen/android/agent/AndroidAgentController.kt` | Lock-gated main-thread wrapper isolating per-profile CLI route states and contract-labeled `[SIMULATED]` agent supervision previews; zero secret/token logging; zero unauthorized billable requests dispatched | `FR-016`, `FR-017`, `FR-019`, `FR-026`, `SEC-005` | `assembleDebug`, `lintDebug` |
| Bilingual `UI-09` & `UI-07` screens | `apps/android/src/main/kotlin/com/mythen/android/ui/AgentLabels.kt`, `AgentScreens.kt`, `SshScreens.kt`, `MainActivity.kt` | `ProviderCliGuideScreen` (tool cards with `Icons.Outlined.Info` details popup, `Open terminal to sign in`, `FR-026` cost/destination test preview sheet, separate manual confirmation) and `AgentSupervisionScreen` (capabilities, autonomy selector, pending requests with setup-consent `Checkbox`, event timeline, fallback banner offering Terminal, collapsible contract test drawer) | `FR-016`, `FR-017`, `FR-019`, `FR-026`, `UI-07`, `UI-09` | `assembleDebug`, `lintDebug` |

## 3. Deviations

| Plan | Actual behavior | Reason | CR or DEC |
| --- | --- | --- | --- |
| Live vendor App Server / SDK / ACP daemons | `structuredAdapterAvailable = false` with explicit Terminal-only fallback and labeled local `[SIMULATED]` supervision preview | No vendor account/daemon integration was authorized yet; zero fabricated claims | Phase 05 exit checks |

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
| Core JVM unit tests (offline) | `.\gradlew.bat :core:test --offline --no-daemon` | `BUILD SUCCESSFUL in 1m`; 63/63 JUnit 4 tests passed (including 14 `AgentSupervisionTest` tests covering Codex/Claude/Antigravity failure modes, injection rejection, expiry, stale controller, conflicting ID reuse, autonomy intersection, and `FR-026` cancel = 0 requests) | 2026-12-24 | `[VERIFIED: :core:test --offline, 2026-12-24]` | Pure-JVM contract and policy tests |
| Android debug build and lint (offline) | `.\gradlew.bat :apps:android:assembleDebug :apps:android:lintDebug --offline --no-daemon` | `BUILD SUCCESSFUL in 3m 35s`; `assembleDebug` and `lintDebug` passed with zero errors; `check-docs.mjs --phases` and `--reverse` passed | 2026-12-24 | `[VERIFIED: assembleDebug + lintDebug --offline, 2026-12-24]` | Full Wave 2C build including `ProviderCliGuideScreen`, `AgentSupervisionScreen`, and `MainActivity` routing |
| Physical phone install & launch | `adb -d install -r`, `am start -W`, `logcat` | Physical Android 12 (API 31, `arm64-v8a`) phone over USB (no emulator): `Success`, cold launch `3485 ms`, zero `logcat` errors | 2026-12-24 | `[VERIFIED: adb -d physical phone, 2026-12-24]` | Install/launch smoke check only |
| Physical phone walkthrough (`UI-09` & `UI-07`) | Open `AI CLI & agents`, inspect tool info popup, preview/cancel live test, launch manual terminal, open supervision preview | Owner completed interactive walkthrough on the physical Android 12 USB phone | 2026-12-24 | `[VERIFIED: owner physical-phone check, 2026-12-24]` | Covers UI, `FR-026` cancel preview, and labeled `[SIMULATED]` supervision controls only |
| Live authorized Codex / Claude Code / Antigravity host daemons | Real CLI login, live reply check, and live structured adapter supervision on an authorized host | Not yet run | 2026-12-24 | `[UNTESTED]` | Required before claiming live structured agent control |

## 6. Security checks

- `SEC-003` / `SEC-010`: Installation, sign-in, configuration, and billable live test preview remain strictly separated; cancelling a preview dispatches zero requests; CLI logins remain in the user's terminal and are never captured into Chat.
- `SEC-007`: Prompt-like terminal text (`Allow edit to config.yml? [y/N]`) and malformed JSON yield `null` and zero decisions.
- `SEC-008`: Every approval checks `runId`, `controllerGeneration`, `hostEpoch`, `revision`, expiry, and duplicate/conflicting `requestId` reuse.
- `SEC-009`: `AUTOMATIC` autonomy still blocks forbidden actions and requires explicit setup-consent checkbox confirmation.

## 7. Known issues and debt

| Description | Impact | Proposed action |
| --- | --- | --- |
| Live structured adapters for Codex, Claude Code, and Antigravity are `[UNTESTED]` | `structuredAdapterAvailable` stays `false`; manual Terminal stays primary | Qualify per tool/version on an authorized test host before enabling |

## 8. Configuration, schema and API changes

- Added pure-JVM package `com.mythen.core.agent` and Android package `com.mythen.android.agent`. No breaking schema changes to existing encrypted stores.

## 9. Changelog entries

- [added-phase-05-cli-guides-and-agents.md](../changelog/unreleased/added-phase-05-cli-guides-and-agents.md)

## 10. Next steps

1. Run build, lint, doc checks, and install on the physical Android 12 USB phone (`adb -d`).
2. Owner reviews `UI-09` (`AI CLI guides`) and `UI-07` (`Agent supervision` preview) on the phone.
3. Commit and push Phase 05 once approved, then prepare [Phase 06](../planning/phases/06-continuity.md).
