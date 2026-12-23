# Mythen documentation

The owner approved the [discovery scope](_meta/DISCOVERY.md), the [Gate 2 plan](_meta/PLAN.md), [product requirements 0.8](planning/PRD.md) and [architecture blueprint 0.8](planning/BLUEPRINT.md). Security, design and engineering guidelines are under review. Read the [current checkpoint](_meta/STATUS.md) to resume work. No implementation or release has been verified.

## 1. Find a document

| I want to | Read |
| --- | --- |
| Review the order, dependencies and remaining decisions | [Technical documentation plan](_meta/PLAN.md) |
| Understand the product, audiences and success criteria | [Product requirements](planning/PRD.md) |
| Understand the architecture and failure paths | [Blueprint](planning/BLUEPRINT.md) |
| Review the screens, onboarding and accessibility | [Design](planning/DESIGN.md) |
| Contribute or review a change | [Engineering guidelines](planning/GUIDELINES.md) and [governance](research/governance.md) |
| Work with an AI agent | [Agent instructions](../AGENTS.md) |
| Check delivery status | [Traceability](traceability.md), [phase index](implementation/README.md), [release index](../CHANGELOG.md) and [pending changes](changelog/unreleased/) |
| Understand private vulnerability reporting | [Security plan](planning/SECURITY.md). The contact still needs confirmation |
| Record or revisit a decision | [Decision index](decisions/README.md) |
| Propose a material change after approval | [Change requests](change-requests/README.md) |
| Record a repeatable lesson | [Learnings](learnings/README.md) |
| Prepare a release | [Changelog procedure](changelog/README.md) |

## 2. Explore the working examples

| Question | Supporting research |
| --- | --- |
| How does a beginner reach an actual model response? | [Provider setup and recovery](research/providers.md) |
| What survives disconnection or device loss? | [VPS access and sessions](research/connections.md) |
| How should Android, Windows and iOS be evaluated? | [Platform research](research/platforms.md) |
| How could people use the same service privately? | [Shared workspaces](research/workspaces.md) |
| How can contributors and agents work together? | [Governance and licensing](research/governance.md) |

Research notes preserve examples, external sources and alternatives. Check moving vendor requirements again before shipping a recipe. Use the decision index to determine what has been selected. Use the matrix for implementation status.

## 3. Files and identifiers

- `_meta/` contains the checkpoint, approved discovery scope and review plan. `planning/` describes intended behavior. `research/` holds supporting evidence. `implementation/` records what was observed in actual builds.
- `decisions/`, `change-requests/` and `learnings/` contain one record per item plus an index. `changelog/` holds pending fragments and release summaries. Create restricted security records only when an audit or incident occurs.
- FR and NFR identify functional and quality requirements. SEC identifies a security control. RISK identifies a risk. UI identifies a screen. DEC, CR and LRN identify records. Preserve IDs through renames.
- Use a three-digit record number, lowercase slug and one file per item. Number phases with two digits. Keep one row per release in the root index.
- Draft 0.1 is the first working revision. Planning versions, software versions and Git commits are separate. Link material changes to a record after approval. A new commit alone changes no review status.

## 4. How to read a proposal

Read the matching FR or NFR row in the PRD, then follow the matrix to the component, UI and security rule. The acceptance case is the expected observable outcome. A phase record supplies proof only after the named command or device test has actually run.

[ASSUMPTION] marks a working proposal. [UNDECIDED] identifies a choice. [NEEDS VERIFICATION] flags an external condition. [UNTESTED] means evidence is missing. A verified claim must include the check, date and observed result.

## 5. Check the documentation

From the project root, run `node docs/_meta/check-docs.mjs` with a recent Node.js installation. It checks local Markdown targets, table shape, decision index entries, the Given/When/Then format and matrix references to requirements, supporting PRD sections, components, screens and controls.

The checker also looks for each control in the threat and enforcement tables, verifies its owner and checks for a navigation node, both sample labels and a walkthrough per screen. It runs offline. It does not validate external websites, render diagrams, assess translation quality or test an app.
