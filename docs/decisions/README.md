# Decision records

Capture one settled choice per file. Acceptance covers only the choice in section 3. Check the [current checkpoint](../_meta/STATUS.md) for separate document and phase approvals. Link a record from affected documents. Keep open alternatives in [discovery](../_meta/DISCOVERY.md) until resolved.

## 1. Index

| ID | Title | Status | Recorded |
| --- | --- | --- | --- |
| [DEC-001](DEC-001-infrastructure.md) | Run services on user infrastructure | Accepted | 2026-12-23 |
| [DEC-002](DEC-002-rollout.md) | Stabilize personal Android before collaboration | Accepted | 2026-12-23 |
| [DEC-003](DEC-003-setup.md) | Make setup optional, interactive and repeatable | Accepted | 2026-12-23 |
| [DEC-004](DEC-004-sessions.md) | Keep an active session under one controller | Accepted | 2026-12-23 |
| [DEC-005](DEC-005-workspaces.md) | Separate membership from conversation access | Accepted | 2026-12-23 |
| [DEC-006](DEC-006-governance.md) | Keep governance open and source under MPL 2.0 | Accepted | 2026-12-23 |
| [DEC-007](DEC-007-access.md) | Keep Mythen free with voluntary donations | Accepted | 2026-12-23 |
| [DEC-008](DEC-008-chat-history.md) | Choose where Mythen saves Chat history | Accepted | 2026-12-23 |
| [DEC-009](DEC-009-personal-retention.md) | Combine time and storage limits for personal Chat | Accepted | 2026-12-23 |
| [DEC-010](DEC-010-cleanup-consent.md) | Confirm personal cleanup by default | Accepted | 2026-12-23 |
| [DEC-011](DEC-011-selective-backup.md) | Let users choose what to back up and restore | Accepted | 2026-12-23 |
| [DEC-012](DEC-012-session-persistence.md) | Prefer persistent Terminal and Agent sessions | Accepted | 2026-12-23 |
| [DEC-013](DEC-013-notifications.md) | Use app notifications and optional Telegram | Accepted | 2026-12-23 |
| [DEC-014](DEC-014-exclude-flutter.md) | Exclude Flutter and Dart from Mythen | Accepted | 2026-12-24 |
| [DEC-015](DEC-015-mobile-stack.md) | Select Native Android Kotlin for the mobile client | Accepted | 2026-12-24 |

## 2. Template

Use `DEC-NNN-short-slug.md` with a unique number. Aim for at most 100 lines. Preserve a superseded record and link to its successor.

```markdown
# DEC-NNN · Title

Accepted or Superseded by DEC-NNN · Recorded YYYY-MM-DD · Authority

## 1. Context

Explain the need and affected requirements.

## 2. Options and trade-offs

Compare feasible options against the same constraints.

## 3. Decision

State the selected behavior and its scope.

## 4. Consequences

List costs, failure modes, tests and conditions for review.
```
