# Mythen working state

Updated 2026-12-23 · Discovery ready for Gate 1 review · No review gate has passed.

## 1. Resume here

Read [the map](../README.md), [discovery](DISCOVERY.md) and [the matrix](../traceability.md) before editing. The owner wants English files updated as the Indonesian interview progresses. Save each answer in the affected file, update its links and replace this checkpoint. Keep draft review distinct from implementation consent.

## 2. Owner decisions

- [DEC-001](../decisions/DEC-001-infrastructure.md) · [DEC-002](../decisions/DEC-002-rollout.md) · [DEC-003](../decisions/DEC-003-setup.md)
- [DEC-004](../decisions/DEC-004-sessions.md) · [DEC-005](../decisions/DEC-005-workspaces.md) · [DEC-006](../decisions/DEC-006-governance.md) · [DEC-007](../decisions/DEC-007-access.md)
- [DEC-008](../decisions/DEC-008-chat-history.md) · [DEC-009](../decisions/DEC-009-personal-retention.md) · [DEC-010](../decisions/DEC-010-cleanup-consent.md)
- [DEC-011](../decisions/DEC-011-selective-backup.md) · [DEC-012](../decisions/DEC-012-session-persistence.md) · [DEC-013](../decisions/DEC-013-notifications.md)

## 3. Active assumptions and questions

- [ASSUMPTION] A separate VPS console is available for verifying identity and recovering from a lost phone. Test this before relying on it.
- [ASSUMPTION] A new Chat storage preference applies to future conversations. Existing conversations retain their original locations.
- [ASSUMPTION] Start with both personal limits off. Preview older conversations first and count their size once. Do not remove active work.
- [ASSUMPTION] Use a user-held encrypted file, a separate passphrase and a conflict preview for personal backups. Recheck these proposals during design review.
- [NEEDS VERIFICATION] Test the terminal multiplexer and each agent control channel independently before offering persistent mode on a specific host.
- [NEEDS VERIFICATION] Test Android permission denial, optional Telegram pairing, delivery with the app closed and deactivation using a user-authorized destination.
- [UNDECIDED] The mobile stack, OS versions, shared workspace enforcement, release markets and reporting contact need further work. See the discovery register.
- Publication expenses are deferred. No additional development spending is authorized.

## 4. Evidence and next action

The working repository is [Azavern/mythen](https://github.com/Azavern/mythen). Drafts cover 50 functional needs, 10 quality targets, 16 screens and 21 security controls. There is no application build, release or license file yet. Review the discovery scope with the owner. After explicit Gate 1 acceptance, prepare the document plan for Gate 2, including dependencies, unresolved questions and verification steps.

[VERIFIED: `node docs/_meta/check-docs.mjs`, 2026-12-23] The structure check covered 36 Markdown files, 241 local links and 60 requirement mappings. Notifications, session continuity, backup, restore, cleanup, provider integration and device support remain [UNTESTED].
