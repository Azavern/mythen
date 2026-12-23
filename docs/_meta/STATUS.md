# Mythen working state

Updated 2026-12-23 · PRD 0.8 approved · Blueprint 0.8 pending owner review

## 1. Resume here

On 2026-12-23 the owner approved [discovery](DISCOVERY.md) at `1c2cc7d`, [the Gate 2 plan](PLAN.md) at `09fe9ae` and [PRD 0.8](../planning/PRD.md) at `e79d0f2`. Review the [blueprint](../planning/BLUEPRINT.md) against that baseline. Read [the map](../README.md) and [the matrix](../traceability.md) before editing. Keep the English files current during the Indonesian interview.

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

The working repository is [Azavern/mythen](https://github.com/Azavern/mythen). PRD 0.8 covers 43 personal Android features, 10 quality targets and seven later features. There is no application build, release or license file yet.

**Next decision.** Review blueprint 0.8 against PRD sections 5 through 8. Kotlin and Codex App Server are proposed first trials only. After approval use blueprint section 11.1 for security, design and engineering reviews against the same revision. No implementation phase is authorized.

[VERIFIED: `node docs/_meta/check-docs.mjs`, 2026-12-23] Checked 37 Markdown files, 294 local links, 60 primary mappings and 68 supporting section references. The matrix is unchanged from `e79d0f2`. Separately consulted all 42 external blueprint references and checked five JSON examples for matching identities and five Mermaid blocks for structural consistency. No local Mermaid renderer was available. Visual rendering, device behavior and live integrations remain [UNTESTED].
