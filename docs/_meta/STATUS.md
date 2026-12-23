# Mythen working state

Updated 2026-12-23 · Discovery and incremental drafting · No review gate has passed.

## 1. Resume here

Read [the map](../README.md), [discovery](DISCOVERY.md) and [the matrix](../traceability.md) before editing. The owner wants English files updated as the Indonesian interview progresses. Save each answer in the affected file, update its links and replace this checkpoint. Keep draft review distinct from implementation consent.

## 2. Owner decisions

- [DEC-001](../decisions/DEC-001-infrastructure.md) · [DEC-002](../decisions/DEC-002-rollout.md) · [DEC-003](../decisions/DEC-003-setup.md)
- [DEC-004](../decisions/DEC-004-sessions.md) · [DEC-005](../decisions/DEC-005-workspaces.md) · [DEC-006](../decisions/DEC-006-governance.md) · [DEC-007](../decisions/DEC-007-access.md)
- [DEC-008](../decisions/DEC-008-chat-history.md)

## 3. Active assumptions and questions

- [ASSUMPTION] A separate VPS console is available for verifying identity and recovering from a lost phone. Test this before relying on it.
- [ASSUMPTION] A new Chat storage preference applies to future conversations. Existing conversations retain their original locations.
- [UNDECIDED] Choose how long to keep saved personal conversations. Review export, deletion, backup and workspace policies separately.
- [UNDECIDED] The mobile stack, OS versions, data retention, external alert route, release markets and reporting contact need further work. See the discovery register.
- Publication expenses are deferred. No additional development spending is authorized.

## 4. Evidence and next action

The working repository is [Azavern/mythen](https://github.com/Azavern/mythen). Drafts cover 37 functional needs, 10 quality targets, 14 screens and 16 security controls. There is no application build, release or license file yet. Continue with personal history retention. Review FR-035 through FR-037 and SEC-016 when that choice is settled.

[VERIFIED: `node docs/_meta/check-docs.mjs`, 2026-12-23] The structure check covered 31 Markdown files, 182 local links and 47 requirement mappings. External source availability was checked separately. Vendor behavior and actual device support remain [UNTESTED].
