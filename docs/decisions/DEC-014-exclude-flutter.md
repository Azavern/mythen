# DEC-014 · Exclude Flutter and Dart from Mythen

Accepted · Recorded 2026-12-24 · Product owner directive

## 1. Context

Initial discovery (`d8a5ae6`), [Blueprint](../planning/BLUEPRINT.md) section 3.1, and the [Phase 01 trial](../planning/phases/01-trial.md) included Flutter and Dart alongside native Android Kotlin and Tauri 2 because an explicit owner exclusion was not recorded during discovery. On 2026-12-24 the product owner confirmed an absolute exclusion of Flutter and Dart and narrowed Phase 01 to native Kotlin as the reference baseline and Tauri 2 as the second comparison candidate.

## 2. Options and trade-offs

| Option | Benefit | Limitation |
| --- | --- | --- |
| Keep Flutter and Dart in the Phase 01 shortlist | Compares a third cross-platform candidate | Violates the explicit owner directive; adds unavailable local SDK setup overhead and dependency maintenance risk |
| Exclude Flutter and Dart permanently | Aligns architecture and Phase 01 with owner direction; avoids wasted SDK work | Removes one cross-platform UI option; Kotlin and Tauri still require comparable evidence before selection |

## 3. Decision

Exclude Flutter and Dart permanently from Mythen for both Phase 01 feasibility trials and production builds. Keep Phase 01 scoped to native Android Kotlin as the reference baseline and Tauri 2 (Rust) as the second comparison candidate. No production stack is selected by this decision. Keep existing local `trials/flutter/` artifacts untouched, untracked, and excluded from Git: never stage, commit, or delete them without separate owner instruction.

## 4. Consequences

Approved baseline planning and research documents are revised under [CR-001](../change-requests/CR-001-exclude-flutter-from-shortlist.md) while preserving the historical Gate 3 audit record unchanged. No requirement ID, acceptance criterion, or security control changes. This decision relates to the [rollout order](DEC-002-rollout.md) and [zero-cost development](DEC-007-access.md).

[Decision index](README.md) · [Change request](../change-requests/CR-001-exclude-flutter-from-shortlist.md) · [Blueprint](../planning/BLUEPRINT.md)
