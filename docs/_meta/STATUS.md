# Mythen working state

Updated 2026-12-23 · Six documents approved · Consistency audit ready for Gate 3

## 1. Resume here

On 2026-12-23 the owner approved [discovery](DISCOVERY.md) at `1c2cc7d`, [the Gate 2 plan](PLAN.md) at `09fe9ae`, [PRD 0.8](../planning/PRD.md) at `e79d0f2` and [blueprint 0.8](../planning/BLUEPRINT.md) at `f3eac64`. The owner then approved [security 0.8](../planning/SECURITY.md), [design 0.8](../planning/DESIGN.md) and [engineering guidelines 0.2](../planning/GUIDELINES.md) at `5271fce`, followed by [AGENTS.md](../../AGENTS.md) at `ab5a192`. Read [the map](../README.md) and [the matrix](../traceability.md) before editing.

## 2. Owner decisions

- [DEC-001](../decisions/DEC-001-infrastructure.md) · [DEC-002](../decisions/DEC-002-rollout.md) · [DEC-003](../decisions/DEC-003-setup.md)
- [DEC-004](../decisions/DEC-004-sessions.md) · [DEC-005](../decisions/DEC-005-workspaces.md) · [DEC-006](../decisions/DEC-006-governance.md) · [DEC-007](../decisions/DEC-007-access.md)
- [DEC-008](../decisions/DEC-008-chat-history.md) · [DEC-009](../decisions/DEC-009-personal-retention.md) · [DEC-010](../decisions/DEC-010-cleanup-consent.md)
- [DEC-011](../decisions/DEC-011-selective-backup.md) · [DEC-012](../decisions/DEC-012-session-persistence.md) · [DEC-013](../decisions/DEC-013-notifications.md)

## 3. Active assumptions and questions

- [ASSUMPTION] Use a grouped panel, device language, a one-minute background lock, Balanced where enforceable and Chat-only invitation defaults as examples pending review. The three session layouts and configurable autonomy are required.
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

**Next decision.** Review the [consistency audit](audits/2026-12-23-consistency.md) at Gate 3. If approved, clarify the two examples in the [provider](../research/providers.md) and [platform](../research/platforms.md) notes and prepare a Phase 01 proposal on Android session routing and recovery. Implementation requires separate approval of the phase plan. No phase is assigned or authorized.

**Agent guide walkthroughs at approval.** These are document checks only. The table shows primary references. Use the matrix for dependent screens, components and controls.

| Example | Expected handling |
| --- | --- |
| FR-013 · Quick tabs | SESSION, UI-06, SEC-004. Keep focus and drafts isolated. An in-scope implementation needs an added fragment and phase evidence |
| FR-007 · Host identity mismatch | LINK, UI-03, SEC-002. Stop before authentication. A future defect correction needs a zero-credential regression test and coordinated security fragment |
| FR-049 · Proposed approval from Telegram | NOTIFY, UI-11, SEC-012. Preserve the prohibition. Route any proposed change through owner and security review before revising the baseline |

[VERIFIED: `node docs/_meta/check-docs.mjs --reverse`, 2026-12-23] All 60 scenarios and 68 PRD section references resolve. The 538 assignments link the requirements to 12 components, 16 screens and 21 controls. The nine review groups cover each requirement once. All 60 remain PLANNED. The approved files are unchanged. Application and live service behavior remain [UNTESTED].
