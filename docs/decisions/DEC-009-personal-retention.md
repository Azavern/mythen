# DEC-009 · Combine time and storage limits for personal Chat

Accepted · Recorded 2026-12-23 · Owner direction during discovery

## 1. Context

An infrequently used chat can stay small for years. A busy week can fill a storage budget even when nothing is old. A single limit cannot cover both needs.

## 2. Options and trade-offs

| Configuration | What the user controls | What remains unbounded by this setting |
| --- | --- | --- |
| Neither limit | Keep saved history without scheduled cleanup under this policy | Age and size, subject to actual available space |
| Time only | How long to keep a conversation | Space consumed by recent chats |
| Storage only | How much space to allocate to saved history | Age of conversations while the total fits |
| Both | Age and storage independently | Physical disk availability and separate third-party records |

## 3. Decision

Let users enable, change or disable a time limit and a storage limit independently for saved personal Mythen Chat history. Support all four configurations for history saved on a VPS or on the current device. See [DEC-008](DEC-008-chat-history.md) for the storage choices.

## 4. Consequences

Temporary mode has no saved Mythen transcript to clean up. A personal rule does not govern another member's history, shared snapshots, CLI sessions, external provider records, audit logs or backups.

[ASSUMPTION] Evaluate time first, then account for the remaining size once. Preview the effect on the selected store. A change to either limit must not silently authorize deletion. See the [worked example](../planning/BLUEPRINT.md) and [design](../planning/DESIGN.md).

See [DEC-010](DEC-010-cleanup-consent.md) for cleanup authorization. Initial values, timing, the age reference and handling of active conversations are proposed design details.

[Decision index](README.md) · [Requirements](../planning/PRD.md)
