# Mythen working state

Updated 2026-12-23 · Gates 1 and 2 approved · Product requirements review

## 1. Resume here

On 2026-12-23 the owner approved [discovery](DISCOVERY.md) at `1c2cc7d` and [the Gate 2 plan](PLAN.md) at `09fe9ae`. The [PRD](../planning/PRD.md) is the first document under review. Read [the map](../README.md) and [the matrix](../traceability.md) before editing. Keep the English files current during the Indonesian interview.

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

The working repository is [Azavern/mythen](https://github.com/Azavern/mythen). The plan covers 43 personal Android features, 10 quality targets and seven later features. No individual draft has passed its own review. There is no application build, release or license file yet.

**Next decision.** Review PRD 0.8. Sections 5.1 and 8.2 through 8.5 address the six cases in plan section 3.3. The proposed measurements, defaults and compatibility questions remain open in PRD section 12. After owner approval, review the blueprint, starting with personal SSH and agent control capabilities. No implementation phase is authorized.

[VERIFIED: `node docs/_meta/check-docs.mjs`, 2026-12-23] Checked 37 Markdown files, 274 local links, 60 primary mappings and 68 supporting section references. Four in-memory negative cases detected an invalid section, duplicate section, wrong ID and incomplete scenario. A separate comparison with `09fe9ae` found no changed priorities, primary assignments or delivery states. All six external PRD references were consulted separately. Application behavior remains [UNTESTED].
