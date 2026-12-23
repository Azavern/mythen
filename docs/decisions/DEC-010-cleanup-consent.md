# DEC-010 · Confirm personal cleanup by default

Accepted · Recorded 2026-12-23 · Owner direction during discovery

## 1. Context

[DEC-009](DEC-009-personal-retention.md) defines when saved personal chats become eligible for cleanup. Eligibility alone does not grant permission to delete them.

## 2. Options and trade-offs

| Choice | User experience |
| --- | --- |
| Always ask | The user reviews each batch, but cleanup waits for a response |
| Always automatic | Cleanup can proceed without interruption, but the user cannot review individual batches |
| Configurable | Users who want review keep it. Other users can deliberately allow recurring cleanup |

## 3. Decision

Ask for confirmation before each personal history cleanup by default. Let the user explicitly choose automatic cleanup under their configured time and storage limits. Let them switch back to confirmation. These modes apply to saved personal Mythen Chat history on the selected VPS or device.

## 4. Consequences

Declining or ignoring a confirmation leaves the records intact. A one-time confirmation cannot enable future automatic removal. Neither mode grants permission to remove unrelated data or run setup actions. Temporary chats have no saved record to clean up.

[ASSUMPTION] Scope automatic permission to the selected author, workspace, store and rule revision. Ask again after a material rule change or device restore. Recheck current records before removal and stop on stale authorization. See the [proposed execution rules](../planning/BLUEPRINT.md).

[Decision index](README.md) · [Requirements](../planning/PRD.md)
