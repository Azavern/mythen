# Mythen implementation plan

Working proposal 0.2 · 24 December 2026 · Revised by [CR-001](../change-requests/CR-001-exclude-flutter-from-shortlist.md) · [Current authority](../_meta/STATUS.md) · [Approved foundation](../_meta/audits/2026-12-23-consistency.md)

**Start with one failure that could damage real work.** Two terminals have the same name. A coding agent on one server requests permission while the user is typing on another. The connection drops immediately after a send. The first engineering task is to demonstrate that focus, input and consent stay with their original targets through recovery.

Phase 01 provides the architecture evidence. Phase 04 makes an existing shell useful on a phone. Phase 05 adds guided CLI access and agent control. By Phase 08 a newcomer can follow the whole route to a model response on a VPS they supply. Phase 11 is the first personal stability review. A date, stack choice or release cannot be inferred from a phase number.

## 1. Work sequence

The owner requested a full plan in one pass. Each link opens an ordered work list with its own tests and recovery actions. The numbers suggest a working order for a single engineering team. The prerequisites show which work can proceed independently. The count assigns each requirement one delivery target in the [matrix](../traceability.md). Tests may start earlier and recur later.

| Phase | Plan | After | Target count | User or engineering outcome |
| --- | --- | --- | --- | --- |
| [01](phases/01-trial.md) | Android feasibility trial | Start | 0 | Measure safe routing and recovery on the same phone. Recommend a stack or document why none qualifies. |
| [02](phases/02-foundation.md) | App lock, practice and consent | 01 | 7 | Open a locked, bilingual app. Practice, skip or replay without contacting a host. |
| [03](phases/03-ssh.md) | Personal SSH and host identity | 02 | 5 | Connect two independent accounts and reject a changed host before sign-in. |
| [04](phases/04-terminal.md) | Mobile terminal and session selection | 03 | 3 | Use an existing shell on either host with isolated input, drafts and paste. |
| [05](phases/05-agents.md) | CLI setup and supervised agents | 04 | 4 | Guide a CLI login and supervise a supported agent decision in its original context. |
| [06](phases/06-continuity.md) | Session continuity and control | 05 | 8 | Rejoin only a verified surviving task. Distinguish disconnect, stop and loss of a reply. |
| [07](phases/07-chat.md) | History stores and text Chat | 03 | 5 | Send text through the selected VPS and recover a failed save without repeating inference. |
| [08](phases/08-providers.md) | Provider guides and first response | 06, 07 | 4 | Go from no server to a confirmed model response, including the path without a resident helper. |
| [09](phases/09-recovery.md) | Personal cleanup, backup and restore | 07 | 7 | Preview cleanup, revoke automation and restore an encrypted selection on a replacement device. |
| [10](phases/10-alerts.md) | Activity, Android alerts and Telegram | 06 | 4 | Receive verified status without transferring control or requiring an external recipient. |
| [11](phases/11-personal.md) | Personal Android qualification | 08, 09, 10 | 6 | Review physical-device, integration, privacy and cost evidence for all 53 personal requirements. |
| [12](phases/12-membership.md) | Workspace membership and isolation | 11 | 4 | Invite two members on the owner's VPS, isolate their work and revoke a live grant. |
| [13](phases/13-sharing.md) | Explicit sharing and collaboration qualification | 12 | 1 | Share exactly the selected content, verify revocation and repeat the personal suite. |
| [14](phases/14-windows.md) | Windows desktop with local and remote execution | 11 | 1 | Run the same task on the PC and a VPS while keeping credentials and execution targets separate. |
| [15](phases/15-device.md) | On-device Android Chat | 11 | 1 | Run a compatible model offline on the phone and reject unsupported workloads safely. |

```mermaid
flowchart TD
  A[01 Compare Android candidates] --> B[02 Lock and consent]
  B --> C[03 Personal SSH]
  C --> D[04 Terminal]
  D --> E[05 CLI and Agent]
  E --> F[06 Recovery]
  C --> G[07 Chat and stores]
  F --> H[08 First reply]
  G --> H
  G --> I[09 Data recovery]
  F --> J[10 Alerts]
  H --> K[11 Personal stability review]
  I --> K
  J --> K
  K --> L[12 Member isolation]
  L --> M[13 Explicit sharing]
  K --> N[14 Windows]
  K --> O[15 On-device Chat]
```

**Fast path.** After 03, the Chat and storage branch can progress while the Terminal and Agent branch resolves integration questions. Build the common consent and destination summary in 02 so both can use it. Start 09 with a working store and 10 with a reliable event source. If a live account is unavailable, continue fixtures and independent branches and record the gap. Claim stability only with the required evidence.

**Later work.** Give collaboration first attention after personal stability. Windows and on-device Android Chat each depend on the personal contracts. Their relative order remains open under [DEC-002](../decisions/DEC-002-rollout.md). Windows can run without collaboration. iOS, a Mythen relay and other notification networks have no delivery allocation.

## 2. Handoff between phases

Use [PRD 0.8](PRD.md), [Blueprint 0.9](BLUEPRINT.md), [Security 0.8](SECURITY.md), [Design 0.8](DESIGN.md), [Guidelines 0.3](GUIDELINES.md) and [AGENTS.md](../../AGENTS.md) at the reviewed revisions in the audit. Recheck for approved revisions at each start. Each target inherits its complete matrix row, the named PRD sections, every denial case for the linked controls and the relevant two-language UI walkthroughs. Phase examples concentrate on the highest risks.

1. **Before work.** Read the checkpoint, proposal and [phase index](../implementation/README.md). Confirm implementation scope from the owner's instruction. Check prerequisite outputs, outstanding risks and the working tree. Start with a failing fixture or an observable baseline. A planning link does not authorize code or external access.
2. **During work.** Pair each numbered work item with a focused change and a test. Record affected IDs. Cover success, refusal, loss of contact and recovery. Keep personal SSH usable without a helper. Use English and Indonesian from the first screen. Include keyboard, focus, text scaling, redaction and the app lock in every changed path.
3. **Before integration.** Run documented checks and include new verified application commands as available. Record exact versions, build type, costs, effect counts, failures and untested paths. Obtain independent review for connectivity, permissions, stored data and published artifacts. Handle material deviations through [change requests](../change-requests/README.md) before changing an approved contract.
4. **At handoff.** After actual work, create or update one [phase record](../implementation/_template.md), its index and the matrix. Link code and dated evidence. Add [change fragments](../changelog/README.md) for independent visible changes. Update the checkpoint with outcomes, deviations, security issues, debt and the next safe task. Keep the owner report within ten lines. Record reusable findings in [learnings](../learnings/README.md).
5. **If a check fails.** Preserve a reproducible case. Disable the affected route, retain unaffected work and retry from a known compatible state. For a schema change, snapshot a consistent protected copy, migrate a staged copy, verify counts, identities and permissions, then switch atomically. Roll back only to a compatible version. Keep partial work visible and never use a reset as migration.

The [release and maintenance plan](RELEASE.md) applies after each qualifying milestone. Component readiness, personal stability, a tagged release and public distribution require different evidence.

## 3. Resolve uncertainty when evidence is available

| Point | Engineering proposal or experiment | Decision rule and fallback |
| --- | --- | --- |
| 01 → 02 | Native Kotlin reference and Tauri under one workload (Flutter excluded per [DEC-014](../decisions/DEC-014-exclude-flutter.md)) | Present comparable results, limitations and the recommended architecture to the owner before committing to the production stack. If none qualifies, repair or narrow the experiment. |
| 02–03 | Test key operations and protected store bindings on the selected phone and OS range | Require key-first and password paths, explicit trust and loss recovery. Record supported bindings and OS limits. Block unsafe methods individually. |
| 05–06 | Test official control protocols separately from terminal multiplexing | Expose capabilities only for a verified host, tool, version and account. Keep temporary and manual paths visible. No inferred approvals. |
| 07–09 | Test transactional VPS writes, eligibility across clients, archive portability and conflicts | Preserve the VPS default and separate consent. Leave uncertain deletion disabled. Review any default affecting privacy, privilege or data loss before enabling it. |
| 10–11 | Verify a user-hosted sender, notification denial, real provider replies and target device measurements | Keep routine checks offline. Missing live evidence limits qualification. Validate compatibility and thresholds on recorded builds. |
| 12–13 | Compare enforceable member isolation, permitted service access and how shares survive revocation | Resolve shared retention, export, deletion and recovery with the owner before hosting other members' data. Keep personal profiles private. |
| 14–15 | Test Windows process control and phone resource limits independently | Retain explicit destinations. Publish only tested combinations. Do not silently change where a prompt goes. |
| Publication | Review jurisdiction, private reporting, response coverage, distribution channel and cost | The owner decides publication, actual spending and support commitments separately. Keep an offline build and test path. |

Engineering can choose reversible details inside the approved contracts. Bring a material design decision with the observed trade-off, recommended option and affected IDs. Routine choices need no new questionnaire. Capture selected technical choices in the [decision index](../decisions/README.md) after review.

## 4. Evidence rules

| Layer | Required observations | Boundary |
| --- | --- | --- |
| Deterministic fixtures | Explicit clock, synthetic secrets, receiving event counts, state before and after, no paid traffic | Tests state transitions. Cannot demonstrate vendor support. |
| Isolated integration | Two independently controlled SSH targets, known host identities, controlled denial and interruption, restorable test data | Record actual OS, account and network. Do not generalize a local result to untested server images. |
| Android device | Same keyboard and workload across candidates, both locales, focus changes, rotation, lock, process death and resource use | Keep device identifiers and private paths out of reports. Distinguish emulator results. |
| Authorized live route | Exact installed tool, model, account class, destination, permissions, complete response or denial, cost exposure and date | Authorize each account and recipient separately. A manual CLI observation cannot validate managed control. |
| Qualification | Link the applicable phase evidence, reviewed revision, residual risks and recovery steps | Mark a requirement VERIFIED only when its full acceptance is supported. A passing prototype alone leaves the delivery status PLANNED. |

Use [Guidelines section 6.1](GUIDELINES.md#61-common-fixtures-for-all-client-candidates) as the shared fixture catalog. Start every refusal test with an allowed operation so a dead adapter cannot count as safe. Record an uncertain effect as unknown. Separate the number of actions requested, received, applied and confirmed.

## 5. Reproduce the plan check

Run `node docs/_meta/check-docs.mjs --phases` from the repository root to check the plan and list the IDs assigned to each phase. Run `node docs/_meta/check-docs.mjs --reverse` before changing the scope of a component, screen or control. Neither command starts a build or contacts a provider.
