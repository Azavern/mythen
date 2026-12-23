# Change requests

Use `CR-NNN-slug.md` for a material revision to an approved scope, architecture, security control or acceptance criterion. During discovery, revise unapproved drafts directly and record material changes in their history. A visible fix within an approved behavior needs a [fragment](../changelog/README.md). Invisible internal changes generally need neither.

## 1. Process

1. Propose one change with the trigger, affected versions, before and after, alternatives and evidence.
2. Ask the owner to accept or reject it. Record the outcome and approval date. Mark replaced requests Superseded and link the new request.
3. For an accepted request, revise the affected documents, bump their versions and update the matrix.
4. Link the record from the phase. Add a fragment if product behavior changes. Preserve rejected proposals.

## 2. Worked example

This fictional example is outside the register. It does not approve a change.

| Metadata | Example value |
| --- | --- |
| ID and date | CR-EXAMPLE, 2026-12-23 |
| Author and status | Test contributor, Proposed |
| Documents | Blueprint 0.1 and PRD 0.1 |

**Trigger.** A provider adapter cannot identify a surviving process after a host restarts.

| Before | After |
| --- | --- |
| Offer a resume action when a label matches | Require a matching host epoch and remote session identity |

- **Impact.** Revisit FR-015, SESSION, UI-06, SEC-008 and the recovery test. Allow time for a reboot fixture.
- **Options.** A label match is convenient but ambiguous. A verified identity prevents attaching to an unrelated task. Link a relevant decision when accepted.
- [ ] Review the PRD, blueprint, security table and acceptance test.
- **Outcome.** No approval date while Proposed.

## 3. Index

Use the headings in the example for each request. Aim for at most 100 lines.

| ID | Title | Status | Record |
| --- | --- | --- | --- |
| CR-001 | Exclude Flutter and Dart from candidate shortlist | Accepted | [CR-001](CR-001-exclude-flutter-from-shortlist.md) |
