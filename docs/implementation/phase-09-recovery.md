# Phase 09 · Personal cleanup, backup and restore

| Period | Status | Commit range or PR | Planning versions |
| --- | --- | --- | --- |
| 2026-12-27 review | Partial | `6610181..fba8bc8` and integration changes | Roadmap 0.2, Blueprint 0.9, Guidelines 0.3, PRD, Security and Design 0.8 |

## 1. Goal and scope

[Phase 09 plan](../planning/phases/09-recovery.md) · [Matrix](../traceability.md) · [Candidate verification](phase-11-personal.md)

Keep age and size limits independent (FR-038, FR-039), require confirmation by default and support revocation (FR-040, FR-041). Export and restore only selected, validated personal data (FR-042 to FR-044).

## 2. What was built

| Component | Source | Behavior under review | Requirement | Evidence |
| --- | --- | --- | --- | --- |
| STORE | `recovery/CleanupAndBackup.kt` | Selects eligible records once per batch. Ties removal to scope, revision, policy, preview and current authorization. Supports explicit automatic cleanup opt-in and immediate revocation. | FR-038 to FR-041 | `CleanupAndBackupTest` |
| APP | `recovery/AndroidRecoveryController.kt`, `recovery/BackupCleanupScreens.kt` | Stores numeric limits per history location, shows cleanup candidates, supports direct execution while an automatic grant is active (with immediate revoke control), and prompts for a separate archive passphrase after file selection. | FR-038, FR-040, FR-041, FR-042 | UI-12 and UI-15 source review |
| STORE / LINK | `MainActivity.kt`, `ssh/AndroidSshController.kt`, `chat/ChatStores.kt` | Restores inactive profiles with new local IDs and imports local chats in a separate, read-only context. Pre-validates enums and rolls back newly added chats/profiles/preferences if a later category fails. | FR-043, FR-044 | Restore and conflict fixtures |

## 3. Deviations

The archive codec validates the complete archive before import. Across separate Android stores, `commitAndApplyValidatedRestore()` pre-validates threads and settings before writing and performs compensating rollback (`removeImportedThreads`, `rollbackImportedProfiles`, and preference restoration) if a later store write fails. A process kill mid-rollback remains an edge case to test on device.

## 4. Reproduction

From the repository root on Windows, use the cached [Android toolchain](../../AGENTS.md) and Gradle wrapper. To isolate the synthetic cases, run the following selection.

```powershell
.\gradlew.bat :core:test --offline --no-daemon --tests "*CleanupAndBackupTest"
```

## 5. Verification evidence

The 2026-12-27 01:24 UTC JUnit report lists 9 synthetic cases with zero failures, errors or skips. These include the 120 MB policy fixture, overlap counted once, a changed batch, withdrawal after the first removal, seven nonempty category combinations and conflict policies. This run used fixtures for persistence.

[UNTESTED] Round-trip the seven selections through the Android document picker. Check locked returns, a full destination, interrupted writes, identical reimport, conflict handling and failure after each category write. Measure recovery time and verify a second populated device remains usable.

## 6. Security checks

SEC-002, SEC-005 and SEC-016 to SEC-019 require exclusion of keys, trust, pending approvals, automation grants, VPS messages and temporary history. SEC-021 also excludes bot credentials and pairing authority. Users should inspect device messages for secrets embedded in their own text. Check cancellation, wrong passphrase, truncation, tampering, oversize input and unsupported versions before any write.

## 7. Known issues and debt

| Issue | Impact | Next check |
| --- | --- | --- |
| Concurrent writers on the VPS | Another client may still be using a conversation. | Refuse automatic deletion where current activity cannot be established. |
| Per-store commits | A partial restore may require reconciliation. | Inject each failure, compare category counts, then implement and verify recovery across stores. |

## 8. Configuration, schema and API changes

`MythenArchiveCodec` uses archive and payload versions 1, Argon2id, AES-256-GCM and a default 16 MiB archive limit. Android stores numeric limits in `mythen.retention.v1`. An archive never grants automatic cleanup. Keep the original encrypted file and earlier protected data when changing versions. Reject incompatible archives. A cancelled or failed export may leave an incomplete file. Verify a fresh backup before removing any previous copy. Cleanup cannot reconstruct deleted records.

## 9. Changelog entries

[history limits](../changelog/unreleased/added-phase-09-history-limits.md) · [encrypted backup](../changelog/unreleased/added-phase-09-encrypted-backup.md) · [restore preview](../changelog/unreleased/added-phase-09-restore-preview.md)

## 10. Next steps

Engineering should review archive compatibility and recovery with the owner. Verify the active grant, revocation, permission loss and per-record outcomes on disposable history before allowing unattended use.
