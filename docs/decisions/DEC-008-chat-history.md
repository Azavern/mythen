# DEC-008 · Choose where Mythen saves Chat history

Accepted · Recorded 2026-12-23 · Owner direction during discovery

## 1. Context

A person may reconnect from a new phone, work on a shared VPS or prefer to leave no saved Mythen conversation. The location of a transcript is separate from the location where the model processes a prompt.

## 2. Options and trade-offs

| Choice | Benefit | Limit |
| --- | --- | --- |
| VPS | A replacement device can retrieve retained history after verification | The host must be reachable and its administrator may have access |
| This device | The user can review local history without retrieving it from a VPS | A new phone cannot retrieve it through SSH |
| Temporary | Mythen keeps no persistent conversation record | The thread cannot be restored after it ends |
| Automatic dual storage | A local copy can remain available during a network outage | Adds synchronization, deletion and revocation problems |

## 3. Decision

For Chat in a VPS workspace, default to saving Mythen history on the selected VPS. Offer the current device and a temporary mode with no saved Mythen history. The choice applies to Mythen's conversation record. It does not change the selected model, execution route or the author's sharing rights.

## 4. Consequences

Apply the conversation access rules in [DEC-005](DEC-005-workspaces.md) in every mode. A remote administrator, CLI, service provider or backup system may keep independent records. A retained transcript cannot restore an interrupted process or authorize a pending action.

[ASSUMPTION] Capture the location when a conversation starts. Apply preference changes to future conversations and leave existing records untouched. Show a failed save and offer an explicit recovery action without resending the model request. Do not upload local history when a VPS becomes available.

See [DEC-009](DEC-009-personal-retention.md) for personal history limits and [DEC-011](DEC-011-selective-backup.md) for explicit local backup and restore. [UNDECIDED] Moving conversations between stores, shared exports and the initial preference for later device-only execution remain open.

[Decision index](README.md) · [Product requirements](../planning/PRD.md) · [Storage design](../planning/BLUEPRINT.md)
