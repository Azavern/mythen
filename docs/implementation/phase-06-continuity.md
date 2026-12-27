# Phase 06 · Session continuity and control

| Period | Status | Commit range or PR | Planning versions |
| --- | --- | --- | --- |
| 2026-12-27 review | Partial | `6610181..fba8bc8` and integration changes | Roadmap 0.2, Blueprint 0.9, Guidelines 0.3, PRD, Security and Design 0.8 |

## 1. Goal and scope

[Phase 06 plan](../planning/phases/06-continuity.md) · [Matrix](../traceability.md) · [Candidate verification](phase-11-personal.md)

Keep authority and pending input with the original task (FR-014, FR-015, NFR-001, NFR-002). Distinguish persistent, temporary, detached and ended sessions (FR-045 to FR-047). NFR-003 requires a phone measurement.

## 2. What was built

| Component | Source | Behavior under review | Requirement | Evidence |
| --- | --- | --- | --- | --- |
| LINK | `ssh/ProxyJump.kt`, `ssh/JschTransport.kt` | A jump chain opens SSH channels in process. Each hop verifies its own host. The target supports separate exec and PTY operations. | FR-015, SEC-002 | `ProxyJumpAndExecTest` |
| SESSION | `continuity/SessionContinuity.kt` | Tracks controller release, read-only views, delivery uncertainty and saved session identities. The tmux adapter checks the boot ID, session name, ID and creation time. | FR-014, FR-015, FR-045 to FR-047 | `SessionContinuityTest` |
| TERM | `terminal/VtEmulator.kt`, `terminal/Terminal.kt`, `AndroidTerminalController.kt` | Handles alternate screens, split escape sequences, cursor keys and bracketed paste. Detachment invalidates pending input. | NFR-001 to NFR-003 | `VtEmulatorTest`, `TerminalContractTest` |

## 3. Deviations

The session coordinator models controller transfer. Actual Android reattachment uses the tmux adapter. A surviving shell provides no evidence that an Agent still owns a particular approval. The Android UI and each Agent adapter need independent checks.

## 4. Reproduction

From the repository root on Windows, use the cached [Android toolchain](../../AGENTS.md) and Gradle wrapper. To isolate the synthetic cases, run the following selection.

```powershell
.\gradlew.bat :core:test --offline --no-daemon --tests "*SessionContinuityTest" --tests "*ProxyJumpAndExecTest" --tests "*VtEmulatorTest" --tests "*TerminalContractTest"
```

## 5. Verification evidence

The Windows JUnit XML reports from 2026-12-27 at 01:24 UTC show 8 continuity, 9 SSH, 9 renderer and 12 terminal cases with zero failures, errors or skips. The coordinator selected two equally named sessions 100 times after a 1 MiB feed. Its method timings were p95 0.0022 ms and maximum 0.0891 ms with zero dropped selections. These timings exclude Android input, rendering and network latency. The 20 interruptions use injected faults.

[UNTESTED] On a warmed phone, measure tap to first selected frame under output load. Report p95, maximum and drops against the 200 ms target. Repeat with network loss, process death and a real server reboot.

## 6. Security checks

SEC-002, SEC-004, SEC-005, SEC-008 and SEC-020 require independent host verification and fresh controller authority. The fixtures cover a reused name, expired requests, reboot and missing stop acknowledgment. SEC-007 covers inert terminal controls. After any uncertain send, inspect the original task before entering new input.

## 7. Known issues and debt

| Issue | Impact | Next check |
| --- | --- | --- |
| Create reply lost | A remote tmux session might exist without a local record. | Inspect the original account before starting another task. |
| Real shell lifecycle and Agent recovery remain open | A simulated release cannot prove cross-client exclusion. | Use two independent connections and count remote input, decisions and detach effects. |

## 8. Configuration, schema and API changes

`ProfileCatalog` v1 accepts an optional `jumpProfileId`. Existing direct profiles default to no jump. `PersistedContinuityCatalog` v1 stores persistent locators separately in protected storage. Recheck trust after restoring a locator. On failure, leave the remote process alone. Before downgrading, detach and preserve the original encrypted data. An older client may not understand jump routes or recover persistent sessions.

## 9. Changelog entries

[ssh jump](../changelog/unreleased/added-phase-06-ssh-jump.md) · [terminal display](../changelog/unreleased/added-phase-06-terminal-display.md) · [session recovery](../changelog/unreleased/added-phase-06-session-recovery.md)

## 10. Next steps

Engineering should test a prepared and a shell-only account. The owner should confirm the difference between Disconnect and End on a disposable task. Review that closing one phone channel leaves other clients attached.
