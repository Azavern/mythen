# Mythen working state

Updated 2026-12-23 · PRD and blueprint 0.8 approved · Document reviews 3A, 3B and 3C

## 1. Resume here

On 2026-12-23 the owner approved [discovery](DISCOVERY.md) at `1c2cc7d`, [the Gate 2 plan](PLAN.md) at `09fe9ae`, [PRD 0.8](../planning/PRD.md) at `e79d0f2` and [blueprint 0.8](../planning/BLUEPRINT.md) at `f3eac64`. All three drafts under review use this baseline. Read [the map](../README.md) and [the matrix](../traceability.md) before editing.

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
- [UNDECIDED] Select the mobile stack, OS versions and shared enforcement after evaluation. Confirm release markets, log retention, a monitored private reporting channel, responders and response targets before promising support.
- Publication expenses are deferred. No additional development spending is authorized.

## 4. Evidence and next action

The working repository is [Azavern/mythen](https://github.com/Azavern/mythen). PRD 0.8 covers 43 personal Android features, 10 quality targets and seven later features. There is no application build, release or license file yet.

**Next decisions.** [Security 0.8](../planning/SECURITY.md), [design 0.8](../planning/DESIGN.md) and [engineering guidelines 0.2](../planning/GUIDELINES.md) each await owner review. Preserve any partial approval. After all three, reconcile findings and review the root agent instructions before the consistency audit. No implementation phase is authorized.

[VERIFIED: `node docs/_meta/check-docs.mjs`, 2026-12-23] Checked 37 Markdown files, 308 local links, 60 primary mappings, 68 supporting references, 21 controls and 16 screens. Six in-memory faults were detected. An initial sample removed one of two valid threat references, so the missing-link trial was repeated on a sole reference. Separate checks covered 30 external references in these drafts, 27 navigation edges and 16 color pairs. Diagram rendering, device behavior, live integrations and private report delivery remain [UNTESTED].
