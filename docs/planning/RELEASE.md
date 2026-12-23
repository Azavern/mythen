# Release and maintenance plan

Working proposal 0.1 · 23 December 2026 · [Implementation sequence](ROADMAP.md) · [Change procedure](../changelog/README.md)

Use this plan for a candidate after an authorized milestone. No version, signing credential, release, store enrollment or distribution channel has been selected. A stable internal build can remain unpublished.

## 1. Prepare during development

| When | Owner | Deliverable and check |
| --- | --- | --- |
| First source contribution | Maintainer with owner review | Apply the [MPL 2.0 source decision](../decisions/DEC-006-governance.md). Review the official license text, notices, file scope and provenance before distribution. Identify separate terms for assets, documentation and third-party code. |
| Before accepting outside changes | Maintainer | Publish contributor guidance, setup commands tested on Windows, conduct and review expectations, reporting instructions, change template and how to challenge a decision. Give humans and AI contributors the same evidence and attribution rules. |
| Every visible change | Contributor and reviewer | Link the affected requirements, exact checks, migration, recovery, user guidance and a single appropriate fragment per independent change. Do not place private reports in public records. |
| Each adapter or dependency change | Engineering and independent reviewer | Verify current upstream source, supported versions, license, integrity, advisories, required privileges, rollback and test fixtures. Record the review date. Keep external patches away from release credentials. |
| Before any public support claim | Product owner and named responders | Confirm intended markets, data and store disclosures, private reporting route, monitored response process, supported versions, contact responsibilities and any costs. Review [Security sections 7–11](SECURITY.md) and [governance](../research/governance.md). |

## 2. Build a candidate dossier

1. Identify source revision, toolchain, target platform, distribution format and milestone. List all included scope and exclusions. For personal Android require [11](phases/11-personal.md). For collaboration require [13](phases/13-sharing.md). Use [14](phases/14-windows.md) or [15](phases/15-device.md) for their own target. Recheck previously shipped features affected by any change.
2. Compare the approved documents, actual implementation records and [matrix](../traceability.md) row by row. Link observed outcomes to the exact revision. Resolve proposed changes affecting this release. Report any omitted requirement or unresolved conflict before approval. Keep critical unknowns visible.
3. Reproduce a clean build and run the selected checks. Record failures, corrections and reruns. On real target hardware verify fresh install, upgrade with populated stores, denied permissions, safe downgrade handling, interrupted migration, launch and recovery. Test minimal and current supported environments separately.
4. Audit dependency inventory, signatures and build provenance, credential redaction, local diagnostics, consent, backups, helper lifecycle, data removal, release permissions and disclosures. Verify matching source and notices for the artifact. Use independent review. No untrusted contributor job receives signing access.
5. Prepare English and Indonesian instructions for onboarding, account costs, revocation, recovery and known limitations. List actual host and provider combinations, unsupported controls and changes the user may need on their own server. Review screenshots with synthetic records only. Test the no-donation and no-helper paths.
6. Prepare a rollback rehearsal, operator contact and decision summary. Stop for missing required evidence, unresolved serious security issues, destructive migration risk, hidden billed dependency, incompatible licenses or failed integrity checks. Preserve a tested earlier build and supported data path. Flag any rollback that needs manual recovery.

## 3. Release only within authorization

- **Release decision.** Present the candidate revision, evidence, unsupported combinations, material changes, proposed version, distribution scope, expenses and remaining risks. Confirm the public compatibility boundary before assigning the first version. Subsequent changes follow the agreed major, minor and patch rules in the change procedure.
- **Release preparation.** After owner authorization, validate all applicable fragments and group them by type in a versioned summary. Include date, comparison link, relevant phase evidence, migrations, known limits, recovery, acknowledgments and matching source. Update the root index, phase links, documentation map and checkpoint together. Retire only fragments included in that summary.
- **Artifact verification.** Build and sign only in an approved environment. Record checksums, source revision, signing authority and reproducibility limits without private keys. Verify the final package, clean install, upgrade, source availability and notices. Reassess any difference from the reviewed candidate.
- **Publication.** Use only authorized channels and approved expenses. Verify the distributed artifact and support links after publication. Keep public announcements, enrollment and payments separately scoped. Users retain control of their VPS, credentials and provider billing. No Mythen backend is part of deployment.

## 4. Recovery and ongoing maintenance

| Trigger | Immediate response | Evidence needed before restoring support |
| --- | --- | --- |
| Provider login or response changes | Disable the affected recipe or capability in a reviewed update. Keep existing user tools and unrelated routes accessible. Publish safe guidance through an authorized channel | Current primary documentation, pinned contract tests and a separately approved live result |
| Misdirected action, secret leak or cross-member disclosure | Start [incident handling](SECURITY.md#9-incident-response), contain affected access with the operator and preserve minimal restricted evidence | Root cause, fixed regression, independent review, incident follow-up and applicable notification review |
| Migration or helper failure | Stop rollout, retain the previous compatible package and protected snapshot, avoid blind downgrade or restored grants | Rehearsed recovery on a populated copy and verified ownership, identity and schema |
| OS, terminal renderer, runtime or dependency update | Re-run affected session, keyboard, lifecycle, privacy and adapter checks on supported versions | Versioned results, compatibility limits, replacement cost and a recovery route |
| User report or contribution | Reproduce with synthetic data. Separate a defect, requested behavior change and security report. Keep the contributor informed without exposing private records | Focused change, tests, review, decision or change request where applicable, updated guide and fragment |

For every candidate and significant upstream change, reassess the compatibility ledger. Triage reports as received. Keep support targets provisional until staffed. A user-operated server can be unreachable. Explain operator actions and never imply that a maintainer can revoke user assets remotely. Record lessons, restore evidence and the next checkpoint after each response.
