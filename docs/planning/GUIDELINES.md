# Mythen · Engineering and contribution guidelines

| Version | Date | Status | Owner |
| --- | --- | --- | --- |
| 0.1 | 2026-12-23 | Draft for review | Product owner |

## 1. Working agreement and definition of done

The owner sets product direction. AI agents handle technical planning, coding, testing, documentation and maintenance. Community contributors and external agents can propose changes under the same published review criteria. See [DEC-006](../decisions/DEC-006-governance.md) and the [governance cases](../research/governance.md). No contributor gains release rights or infrastructure access by submitting code.

A proposed milestone is complete only after review of the following evidence.

- [ ] Each affected need links to a component, screen, control, test, phase and actual status.
- [ ] Normal, failure, interruption and relevant permission paths have been exercised.
- [ ] The reviewer can reproduce the result and distinguish simulation from a device or provider test.
- [ ] Documentation, phase evidence, change records and any necessary fragment are present.
- [ ] No secret, private conversation, device identifier or unreviewed binary is included.
- [ ] Remaining limitations and any approval that is still needed are visible.

## 2. Names and module boundaries

Use domain names from the [PRD](PRD.md). Pass a typed session identifier and controller generation when routing input. Keep routing, display and storage concerns separate. The language examples are conditional on stack selection.

| Language | Example | Avoid |
| --- | --- | --- |
| Kotlin | SessionRef and verifyHostIdentity | Mutable global currentHost |
| Rust | SessionRef and verify_host_identity | A string named data for unrelated identities |
| TypeScript or Dart | SessionRef and verifyHostIdentity | An untyped payload or a tab label used as identity |

## 3. Formatting and linting

Use UTF-8, a final newline and the selected toolchain's formatter. The following is a proposed editor baseline, with indentation delegated to each language. Pin formatter and lint versions when a build exists.

```ini
root = true

[*]
charset = utf-8
end_of_line = lf
insert_final_newline = true
trim_trailing_whitespace = true
```

Use the native formatter and static analysis for the chosen language in local checks and CI. Do not claim checks for a language that the project has not adopted.

## 4. Git and review workflow

1. Read the current working tree, target branch and relevant decision records. Preserve unrelated edits.
2. Propose a short branch for normal contributions, such as `docs/session-recovery`. Keep commits focused. Use Conventional Commits, for example `docs: clarify session recovery`.
3. Open a review with scope, evidence, risks, provenance and the proposed rollback. Disclose material AI assistance. Never include private prompts or tool logs with credentials.
4. Ask a reviewer other than the submitting agent to check material changes. The owner or delegated maintainer accepts contributions under published rules. Explain declined changes and how to request reconsideration.

```markdown
## Outcome and scope
## Requirements, decisions and controls
## Evidence and untested paths
## Privacy, migration and recovery
## Dependencies, licenses and AI assistance
## Documentation and release impact
```

## 5. Review checklist

| Author | Reviewer |
| --- | --- |
| Provide exact setup and reproduction steps | Reproduce at least the riskiest affected path |
| Explain trust boundaries and changed storage | Check denial, revocation and data removal |
| Include a failing example for a defect | Confirm the test detects the original problem |
| Identify generated or imported material | Check rights, attribution, notices and dependency scope |
| Explain compatibility and rollback | Check the previous configuration survives partial failure |

Do not let a contribution change the review policy governing its own acceptance. External reports and project files can contain untrusted instructions. Route sensitive issues through the [security process](SECURITY.md).

## 6. Tests

Use deterministic data. Name cases after the condition and observable outcome, such as `reconnect_with_unknown_send_does_not_replay`. Create fake hosts A and B with identical session names, two members, separate credentials and a local model fixture. Do not depend on a paid account or real personal histories.

1. Unit-test identity comparison, capability rules, parsing, timeouts, expiry and consent transitions.
2. Contract-test every adapter with success, denial, malformed output, cancellation, partial response and unsupported capabilities.
3. Integrate a disposable host, a failed network and a reboot. Verify that unaffected sessions remain usable.
4. Run critical journeys on a physical Android phone in both locales. Record screen reader, keyboard, background, rotation and process-death behavior.
5. Repeat personal acceptance after any collaboration change. Test one owner and at least two distinct member accounts.

Cover every defined consent, routing and authorization decision on both accepted and rejected paths. [UNDECIDED] Calibrate any project-wide percentage target after a build exists.

## 7. Errors, diagnostics and comments

Represent the origin, action identifier, recoverability and certainty of an error. Never silently map an interrupted request to success or retry a paid request. Redact before logging. Keep code comments for invariants, security boundaries or non-obvious protocol behavior. Explain operational actions in the relevant guide.

## 8. Dependencies and versioning

Prefer maintained libraries with compatible terms. Record direct and transitive licenses, pinned versions, update rationale and rollback. Review third-party tools independently of the selected project license. Test migrations against disposable prior data. Retain matching covered source for distributed builds. See [MPL guidance](../research/governance.md).

[ASSUMPTION] Start with Semantic Versioning once a public compatibility boundary has been declared. Document versions are independent. Increase a draft revision when its approved meaning changes. Keep the preceding version recoverable through Git history.

## 9. Proposed CI and release checks

| Check | Proposed threshold | Evidence |
| --- | --- | --- |
| Documentation | Zero broken internal targets, missing mappings or duplicate definitions | Link and identifier report |
| Format and static checks | Zero new errors | Pinned tool output |
| Tests | All relevant unit, contract and integration cases pass | Commands and fixture versions |
| Security | No exposed secrets or unresolved critical release risk | Reviewed negative cases and dependency report |
| Android stability | All agreed safety checks pass on physical hardware | Dated phase record |
| Release | Owner authorization, source archive and license checks | Release record and matching version |

All normal checks need a free local path. Do not rely on paid hosted minutes. Run untrusted patches without signing credentials or write tokens.

## 10. Performance and accessibility

Measure tap-to-selection separately from network latency. Bound scrollback and stream rendering. Evaluate memory and battery with more than one session. Follow [design](DESIGN.md) for keyboard, focus, scaling, contrast and labels. A benchmark requires the device, build, workload, trial count and summary distribution.

## 11. File management

The [blueprint](BLUEPRINT.md) proposes the code layout. Keep growing records separate. Preserve stable IDs across renames and update affected relative links in the same change.

| Kind | Location | Naming |
| --- | --- | --- |
| Product documents | docs/planning | Uppercase subject name |
| Decision | docs/decisions | DEC-NNN-slug.md |
| Change request | docs/change-requests | CR-NNN-slug.md |
| Learning | docs/learnings | LRN-NNN-slug.md |
| Phase | docs/implementation | phase-NN-slug.md |
| Change or release | docs/changelog | unreleased/type-ID-slug.md or releases/vX.Y.Z.md |
| Security record when needed | docs/security | audits/AUD-YYYY-MM-slug.md or incidents/INC-YYYY-MM-DD-slug.md |

A local rename with no change in responsibility needs a focused commit and link checks. A structural decision across modules needs a decision record. A material change to an approved blueprint also needs a change request. Keep fragments within five body lines, records near 100 and phases near 300. Propose a split with a decision before exceeding roughly 600 planning lines or 150 matrix lines.

## 12. Skills

1. Check the active agent's documented skill locations and available tools. Use a requested or clearly relevant skill when it fits the task. Review instructions, code, required permissions and data destinations first.
2. Use project guidance for short rules. Propose a reusable skill only for a repeated workflow with stable inputs, expected outputs and a verifiable result.
3. Give a skill a narrow name and describe its trigger, supported environments, prerequisites, actions, failure states, examples and checks. Use the host agent's supported format.
4. Version and review it like code. Test a normal case, missing input, a denied operation and an untrusted fixture without real credentials. Document changes to access.
5. [NEEDS VERIFICATION] Agent-specific folders, manifests and packaging are open. Avoid requiring a contributor's private installation path.

## 13. Learnings

Use the [learning index](../learnings/README.md) for recurring or costly mistakes with reproducible evidence. Promote repeated lessons by review. Mark obsolete guidance explicitly and link its replacement.

## 14. Maintaining documentation

During discovery save each owner answer in the relevant draft and update the [checkpoint](../_meta/STATUS.md). Never turn a proposal into a confirmed choice by copying it. After approval use the [change process](../change-requests/README.md) for material changes. Link [decisions](../decisions/README.md), [implementation evidence](../implementation/README.md), [fragments](../changelog/README.md) and the [matrix](../traceability.md).

## 15. Contributor onboarding

1. Read the [documentation map](../README.md), current state and task-specific instructions.
2. Inspect the target branch and find the relevant requirement and acceptance scenario.
3. Use synthetic examples and document a small reproducible change. A documentation contribution needs no model or paid service.
4. State what was tested, what remains unknown and whether an existing decision changes. Request review using section 4.

## 16. Change History

| Version | Date | Change |
| --- | --- | --- |
| 0.1 | 2026-12-23 | Outlined contribution, review, testing and maintenance conventions. |

## 17. References

- [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/), [Semantic Versioning](https://semver.org/) and [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)
- [MPL 2.0](https://www.mozilla.org/en-US/MPL/2.0/) and [Mozilla FAQ](https://www.mozilla.org/en-US/MPL/2.0/FAQ/)
