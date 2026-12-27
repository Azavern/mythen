# Phase 07 · History stores and text Chat

| Period | Status | Commit range or PR | Planning versions |
| --- | --- | --- | --- |
| 2026-12-27 review | Partial | `6610181..fba8bc8` and integration changes | Roadmap 0.2, Blueprint 0.9, Guidelines 0.3, PRD, Security and Design 0.8 |

## 1. Goal and scope

[Phase 07 plan](../planning/phases/07-chat.md) · [Matrix](../traceability.md) · [Candidate verification](phase-11-personal.md)

Keep Chat tool-free through a selected VPS (FR-018, FR-021). Separate model processing from the storage choice and recover only authorized history (FR-035 to FR-037).

## 2. What was built

| Component | Source | Behavior under review | Requirement | Evidence |
| --- | --- | --- | --- | --- |
| CHAT | `chat/AndroidChatController.kt`, `chat/ChatScreens.kt` | Captures the displayed conversation and route before sending. Close and retry target individual conversations. | FR-018, FR-035 | UI-08 source review |
| STORE | `chat/ChatStores.kt`, `MainActivity.kt` | Separates VPS SQLite, encrypted device and volatile stores. Message IDs and revisions distinguish a missing write from an already committed one. | FR-035 to FR-037 | `ChatAndProvidersTest` |
| CHAT / LINK | `chat/ProviderClients.kt` | Builds a text request for a custom HTTPS origin with an optional credential reference. Provider output is inert. | FR-018, FR-021 | Origin rejection and tool-output fixtures |

## 3. Deviations

The replacement-phone fixture uses the original logical profile ID. A newly configured phone can have a different local UUID. Matching labels never confer access to prior rows. Replacement-device qualification needs an independently trusted account and the correct remote history scope.

## 4. Reproduction

From the repository root on Windows, use the cached [Android toolchain](../../AGENTS.md) and Gradle wrapper. To isolate the synthetic cases, run the following selection.

```powershell
.\gradlew.bat :core:test --offline --no-daemon --tests "*ChatAndProvidersTest"
```

## 5. Verification evidence

The 2026-12-27 01:24 UTC JUnit report for `ChatAndProvidersTest` lists 11 synthetic tests with zero failures, errors or skips. This suite also covers [provider checks](phase-08-providers.md). Cases include disk-full, denied writes, lost acknowledgments, missing Python support, revision conflict, read-only history and scope changes.

[UNTESTED] On an isolated VPS, disconnect after a committed write. Confirm one model call and one saved message per ID. Close a temporary conversation, restart and inspect both durable stores. Repeat from a replacement phone after revoking the first identity.

## 6. Security checks

SEC-002, SEC-005, SEC-007, SEC-010, SEC-011, SEC-015 and SEC-016 apply. Check a changed destination, redirect, mismatched model, tool-shaped reply and missing credential. No command, file action or credential transfer to a second origin should occur. Confirm lock, profile switch and reconnect invalidate stale callbacks.

## 7. Known issues and debt

| Issue | Impact | Next check |
| --- | --- | --- |
| Custom endpoint network behavior | DNS or TLS changes may affect credential routing. | Use controlled HTTPS origins, verify the actual destination and count requests at both receivers. |
| Process recreation | An in-memory selection can disappear. | Check preference retention separately from message recovery. |

## 8. Configuration, schema and API changes

Device catalog v1 is separate from app settings. The VPS adapter uses a fixed Python 3 command over SSH, bounded JSON input and SQLite schema v1 at `~/.local/share/mythen/chat_v1.sqlite`. The account needs a private writable directory and Python SQLite support. Preserve the database and WAL together during recovery. Reject incompatible writes. Keep existing records in place if reverting to a client without Chat support.

## 9. Changelog entries

[text chat](../changelog/unreleased/added-phase-07-text-chat.md) · [chat history](../changelog/unreleased/added-phase-07-chat-history.md)

## 10. Next steps

Engineering should exercise two concurrent writers and the failed-save sequence on both durable stores. The owner should verify that changing the default affects future chats only and that Retry save never requests another inference.
