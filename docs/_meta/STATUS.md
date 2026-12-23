# Mythen working state

Updated 2026-12-23 · Discovery and incremental drafting · No review gate has passed.

## 1. Resume here

Read [the map](../README.md), [discovery](DISCOVERY.md) and [the matrix](../traceability.md) before editing. The owner wants English files updated as the Indonesian interview progresses. Save each answer in the affected file, update its links and replace this checkpoint. Keep draft review distinct from implementation consent.

## 2. Owner decisions

- [DEC-001](../decisions/DEC-001-infrastructure.md) · [DEC-002](../decisions/DEC-002-rollout.md) · [DEC-003](../decisions/DEC-003-setup.md)
- [DEC-004](../decisions/DEC-004-sessions.md) · [DEC-005](../decisions/DEC-005-workspaces.md) · [DEC-006](../decisions/DEC-006-governance.md) · [DEC-007](../decisions/DEC-007-access.md)

## 3. Active assumptions and questions

- [ASSUMPTION] A separate VPS console is available for verifying identity and recovering from a lost phone. Test this before relying on it.
- [UNDECIDED] Decide where personal Chat history lives and how replacement devices recover it. Verify session persistence separately.
- [UNDECIDED] The mobile stack, OS versions, data retention, external alert route, release markets and reporting contact need further work. See the discovery register.
- Publication expenses are deferred. No additional development spending is authorized.

## 4. Evidence and next action

The working repository is [Azavern/mythen](https://github.com/Azavern/mythen). Drafts cover 34 functional needs, 10 quality targets, 14 screens and 15 security controls. There is no application build, release or license file yet. Continue from the first open discovery question, update the affected requirements and recheck references before requesting review.

[VERIFIED: `node docs/_meta/check-docs.mjs`, 2026-12-23] The structure check covered 30 Markdown files, 171 local links and 44 requirement mappings. External source availability was checked separately. Vendor behavior and actual device support remain [UNTESTED].
