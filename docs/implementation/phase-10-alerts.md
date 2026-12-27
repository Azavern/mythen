# Phase 10 · Activity, Android alerts and Telegram

| Period | Status | Commit range or PR | Planning versions |
| --- | --- | --- | --- |
| 2026-12-27 review | Partial | `6610181..fba8bc8` and integration changes | Roadmap 0.2, Blueprint 0.9, Guidelines 0.3, PRD, Security and Design 0.8 |

## 1. Goal and scope

[Phase 10 plan](../planning/phases/10-alerts.md) · [Matrix](../traceability.md) · [Candidate verification](phase-11-personal.md)

Show current events in Activity and optional Android notifications (FR-025). Restrict Telegram delivery to a verified private destination on a user-controlled VPS, and require separate evidence when deactivating it (FR-048 to FR-050).

## 2. What was built

| Component | Source | Behavior under review | Requirement | Evidence |
| --- | --- | --- | --- | --- |
| APP / NOTIFY | `MainActivity.kt`, `alerts/AndroidAlertController.kt` | Records observed events for the active profile. Android notification permission and the Activity view have separate controls. | FR-025 | UI-11 source review |
| NOTIFY | `alerts/AlertsAndTelegram.kt`, `alerts/ActivityAlertScreens.kt` | Models a private pairing challenge, approval for one test, receipt confirmation and event selection. | FR-048, SEC-021 | `AlertsAndTelegramTest` |
| HOST / NOTIFY | `VpsTelegramScriptGenerator` in `alerts/AlertsAndTelegram.kt` | Exports a Python sender for an independently configured event source. The route carries a revision and can enter pending deactivation. | FR-049, FR-050 | Sender and revocation fixtures |

## 3. Deviations

An exported sender requires its own authorized event source on the VPS. A foreground Android observation cannot establish delivery with the app closed. A working SSH connection alone supplies no evidence of recipient identity, message receipt or remote disablement.

## 4. Reproduction

From the repository root on Windows, use the cached [Android toolchain](../../AGENTS.md) and Gradle wrapper. To isolate the synthetic cases, run the following selection.

```powershell
.\gradlew.bat :core:test --offline --no-daemon --tests "*AlertsAndTelegramTest"
```

## 5. Verification evidence

The 2026-12-27 01:24 UTC JUnit report lists 5 synthetic cases with zero failures, errors or skips. They cover denied notification permission, stale events, rejected challenges, duplicate or uncertain dispatch and inbound message rejection. No real recipient participated in those cases.

[UNTESTED] Check permission granted and denied on the phone, then open an outdated event after locking. With separate authorization, verify a private test, one event with the app closed, offline disablement, remote revocation and a subsequent suppressed event. Record acceptance, observed receipt and suppression separately.

## 6. Security checks

SEC-003, SEC-005, SEC-008, SEC-012 and SEC-021 apply. Inspect lock-screen content and exports for fixture markers. Verify a group, wrong recipient, expired challenge and older route revision all fail. No incoming Telegram message may authorize execution or app approval.

## 7. Known issues and debt

| Issue | Impact | Next check |
| --- | --- | --- |
| External event source required | Closing Android can remove the only observer. | Test the actual event producer, sender and receipt on an authorized destination. |
| Remote disablement unconfirmed while offline | A remote sender may still run. | Keep a pending state and offer independent revocation. |

## 8. Configuration, schema and API changes

`POST_NOTIFICATIONS` supports the optional Android channel. The exported sender reads `~/.config/mythen/telegram.json` on the VPS and expects owner-only access. Keep the bot token off the phone. To retire a sender, disable its route on the server, verify suppression, disconnect the event source and remove the user-installed sender after review. Revoke the token independently if access is lost. Earlier delivered copies may remain with the recipient.

## 9. Changelog entries

[activity](../changelog/unreleased/added-phase-10-activity.md) · [telegram](../changelog/unreleased/added-phase-10-telegram.md)

## 10. Next steps

Engineering should check the actual hook and current permission on every supported route. The owner chooses whether to authorize a private destination. Keep external delivery unverified until independently observed.
