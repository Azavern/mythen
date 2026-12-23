# Mythen technical documentation plan

| Version | Date | Review | Owner | Discovery baseline |
| --- | --- | --- | --- | --- |
| 0.2 | 2026-12-24 | Gate 2 approved; revised by [CR-001](../change-requests/CR-001-exclude-flutter-from-shortlist.md) | Product owner | [Gate 1 approved](DISCOVERY.md) at revision `1c2cc7d` |

## 1. What Gate 2 decides

The product owner approved the order, responsibilities and acceptance checks at revision `09fe9ae` on 2026-12-23. Begin with the existing product requirements. Use the approved scope to resolve contradictions and keep new proposals visible. The product owner reviews each document separately. After the final consistency review, a separate decision will be needed to start any implementation phase.

**The first outcome is stable personal use on Android.** A beginner can reach a real model response on a host they control. A developer can switch among multiple live tasks without sending input to the wrong server. Both can decline optional services. The first release must work without a Mythen-operated server or a paid development dependency.

**Starting point.** At the reviewed revision, the PRD, blueprint, security and design drafts are at 0.7. Engineering guidelines are at 0.1. Root agent instructions, the document map, templates, decision records and the matrix already exist. Reuse them. Do not regenerate a skeleton or overwrite approved choices. This plan makes no framework, purchase or launch commitment.

| Scope in the current PRD | Requirement IDs | Count |
| --- | --- | --- |
| Personal Android behavior | FR-001 through FR-027 and FR-035 through FR-050 | 43 |
| Personal quality targets | NFR-001 through NFR-010 | 10 |
| Shared workspaces after personal stability | FR-028 through FR-032 | 5 |
| Later Windows desktop and Android local Chat | FR-033 and FR-034 | 2 |

The 53 personal requirements include the ability to decline the helper and Telegram. The seven later requirements remain in the design so host, identity and execution boundaries can accommodate them. iOS is a research target pending test access. Neither a deadline nor an iOS release is promised.

## 2. Order and responsibility

The lead engineering agent maintains the agreed baseline, reconciles cross-document changes and presents the result to the owner. The owner resolves material product and safety trade-offs. A contributor can supply reviewed research or sanitized test cases without access to personal devices, provider accounts or release credentials.

```mermaid
flowchart TD
  A[Gate 1 accepted] --> B{Gate 2 plan review}
  B -->|Approved| C[PRD review]
  C -->|Approved| D[Blueprint review]
  D -->|Approved| E[Security review]
  D -->|Approved| F[Design review]
  D -->|Approved| G[Engineering review]
  E --> H[Reconcile contracts and review AGENTS.md]
  F --> H
  G --> H
  H --> I[Traceability and consistency audit]
  I --> J{Gate 3 owner review}
```

| Order | Lead and document | Inputs | Specific output and acceptance check |
| --- | --- | --- | --- |
| 1 | Product analyst · [PRD](../planning/PRD.md) | [Discovery](DISCOVERY.md), [decisions](../decisions/README.md), existing scenarios | Confirm priority, role, glossary and measurable success and failure cases. Account for all 60 IDs. Keep optional integrations optional to the end user. Mark proposed numerical targets explicitly. |
| 2 | Architect · [Blueprint](../planning/BLUEPRINT.md) | Reviewed PRD, [platforms](../research/platforms.md), [connections](../research/connections.md) and [providers](../research/providers.md) | Assign each state to one authority. Draw execution and data paths, including the personal path without the helper. Specify integration capabilities, contracts, failure handling, storage, compatibility and a reproducible stack comparison. |
| 3A | Security reviewer · [Security](../planning/SECURITY.md) | Reviewed contracts and trust boundaries | Walk all 21 control IDs through a threat, owner, denial case and verification method. Include credential exposure, host replacement, lost devices, restore, revocation and stale approval. Identify remaining release obligations. |
| 3B | Interaction designer · [Design](../planning/DESIGN.md) | Reviewed journeys, glossary and state transitions | Walk all 16 screens in English and Indonesian. Check keyboard, focus, layout changes, cost, cancellation, inaccessible hosts and interrupted tasks. Require a visible destination before a live action. |
| 3C | Engineering reviewer · [Guidelines](../planning/GUIDELINES.md) | Reviewed component boundaries, [governance](../research/governance.md), budget and candidate technologies | Specify repeatable local checks, review responsibility, release evidence, file conventions, contribution rules and the treatment of external agents. Label commands that depend on the future stack. |
| 4 | Lead agent · [Agent instructions](../../AGENTS.md) | Reviewed outputs of 3A, 3B and 3C | Confirm read paths, authority, working commands and update rules. Walk one feature proposal, one security change and one conflicting requirement. Keep instructions short enough to use in a fresh session. |
| 5 | Integration reviewer · [Matrix](../traceability.md) and [map](../README.md) | All six document reviews | Check every route from requirement to component, screen, control and test, then check the reverse links. Report unresolved contradictions and evidence gaps to the owner before Gate 3. |

**Parallel work.** After the blueprint review, separate reviewers or sub-agents can prepare 3A, 3B and 3C against the same revision. Each owns its document and reports conflicts to the lead. The lead alone merges common terminology, decision references and matrix changes. The same assignments can run sequentially with one agent. A review assignment conveys no authority to deploy, publish or approve its own work.

**When findings conflict.** For example, if Design offers an approval from a notification while Security requires a live session, remove the shortcut and trace the change through UI-11, SEC-012 and FR-049. Reopen an upstream review only when the agreed outcome or trust boundary would change. Keep one unresolved issue visible until it has an owner and resolution.

## 3. Technical review by user journey

The rows below partition the requirements for review. Each row has a primary set of IDs. Cross-cutting checks still apply across journeys. These groups do not assign implementation phases.

| Review area | Primary IDs | Dependency and evidence to design |
| --- | --- | --- |
| Entry, practice and live setup | FR-001–FR-005, FR-009–FR-010, FR-026–FR-027, NFR-008–NFR-009 | Start with zero credentials. Show practice, skip, safe replay, costs and per-step consent. Demonstrate how cancelling before a live step prevents side effects. |
| Trust and device access | FR-006–FR-008, FR-023, NFR-004–NFR-005 | Independent host verification precedes sign-in. Trace key import, password entry, lock, changed fingerprint, a lost phone and a second host that remains available. |
| Live sessions | FR-011–FR-015, FR-045–FR-047, NFR-001–NFR-003, NFR-010 | Require trusted hosts. Specify routing, keyboard and paste handling, single-controller ownership, temporary fallback, reattachment and stop semantics. |
| Agent and Chat | FR-016–FR-022 | Require the identity and session contracts. Match each path to a supported official login, observed capability and failure state. Prove the distinction between a CLI login, an API credential and a self-hosted model. |
| Localization and accessibility | FR-024, NFR-006–NFR-007 | Apply to every user-facing journey. Preserve commands and original output. Include TalkBack, large text, keyboard focus and long host names. |
| Saved history, cleanup and restore | FR-035–FR-044 | Require scoped identity and storage. Review VPS, device and temporary modes, all four retention configurations, revocation of automatic cleanup and all seven nonempty backup selections. |
| Notifications | FR-025, FR-048–FR-050 | Require verified events. Cover denied Android permission, optional Telegram, private recipient confirmation, closed app, stale results and revocation without stopping work. |
| Later workspace sharing | FR-028–FR-032 | Require the personal stability review. Check two member identities, enforcement on the owner's VPS, permitted provider access, isolation, explicit sharing and revocation. |
| Later local execution | FR-033–FR-034 | Keep the host running a tool separate from the system processing its model request. Validate desktop local and remote paths separately from on-device Android Chat. |

### 3.1 The first case to trace in every document

A developer opens two sessions on host A and a third on host B. Two have the same display name. An agent on A waits for permission while the developer types on B. The phone loses its network after a send, then Android closes Mythen.

1. **Before interruption**, input belongs to B. The alert from A does not take focus or grant permission.
2. **While disconnected**, the app knows only the last observation. A supported task may continue on A. The selected autonomy policy and setup consent rules remain in force.
3. **On return**, the user unlocks the app. Verify host identity, account, original process and controller. Reconcile an uncertain send without replaying it. Refresh the pending request before offering an action.
4. **If A restarted**, show that the original process is unavailable. A transcript may remain. Offer a new session through a separate action. Do not route pending input to another task with the same name.

Trace FR-006, FR-014, FR-015, FR-016 and FR-045 through LINK, SESSION and AGENT to UI-03, UI-06 and UI-07. Review SEC-004, SEC-008 and SEC-020 together. Use NFR-001 and NFR-002 for the proposed quantitative checks. A wrong destination, repeated command or stale approval requires correction before a candidate can qualify.

### 3.2 Technical choices and evidence

| Question | Proposed comparison | Who resolves it and when |
| --- | --- | --- |
| Which client stack fits the available Windows PC and Android phone? | Use native Kotlin as the reference and compare Tauri with Rust and a web terminal against the same input, selection, resizing, secure storage, lifecycle and accessibility cases. Flutter and Dart are excluded under [DEC-014](../decisions/DEC-014-exclude-flutter.md). Record setup costs, dependency health, licensing and desktop reuse. | Engineering proposes a shortlist in the blueprint. Record a final decision only after comparable evidence. |
| What can work through personal SSH alone? | Separate plain terminals, a verified multiplexer, agent-native control, existing API clients and the optional helper. Record minimum privileges, dependencies and behavior when the user declines installation. | Architecture and security review before defining setup recipes. Verify later by supported host and tool version. |
| Which server targets can be claimed? | Compare candidate Ubuntu LTS and Debian Stable images. Check machine architecture, login policy, storage, memory and model fit. Treat other Linux setups as manual. | Engineering publishes a proposed matrix before tests and a verified matrix only after actual trials. |
| How should data survive interruption or replacement? | Trace each store, credential reference, active session, notification route and backup independently. Review retention defaults, archive conflicts, revocation and the recovery console. | The owner resolves data-loss trade-offs. Engineering evaluates candidate storage and backup libraries during technical review. |
| Which actions can each provider supervise? | For Codex, Claude Code, Antigravity, OpenAI, Anthropic, Gemini, custom compatible APIs and Ollama, distinguish a text reply, stream, tool event, approval, cancellation and reattachment. Keep unsupported controls unavailable. | Integration review checks current official sources before a recipe is accepted. Each runtime capability requires evidence before shipping. |
| Which details belong to later reviews? | Resolve membership enforcement and shared retention before collaboration. Review Windows, Android local inference and iOS separately. Confirm markets, private disclosure, license notices and store terms before public distribution. | Owner plus relevant reviewer at the applicable milestone. Publication costs remain deferred. |

The architecture review may approve an evaluation method with a choice still open. Use existing evidence for the paper comparison. If a final answer needs a prototype, record the uncertainty and propose a narrowly scoped feasibility trial for later authorization. No build, package installation, provider login or VPS change is part of Gate 2.

### 3.3 First PRD review tasks

Every requirement in the reviewed PRD has a primary scenario. A single scenario can cover only one side of a behavior. Start the next review with these concrete gaps in revision `1c2cc7d`.

| ID | Current scenario | Missing counterpart to specify |
| --- | --- | --- |
| FR-010 | Declining the helper leaves supported personal flows available | List the exact prerequisites for Terminal, Agent and Chat on a host without the helper. Show the fallback for each missing capability. |
| FR-016 | A CLI without structured events falls back to Terminal | Trace a supported agent from a verified progress event to one accepted or denied action and its observed outcome. |
| FR-020 and FR-021 | Missing API credentials and a changed destination | For each preset and one custom endpoint, define what proves the intended model returned a complete answer. Include a partial response. |
| FR-022 | Low disk space blocks a model download | Describe a successful first install and reuse of a compatible existing runtime. Verify local processing on the selected VPS. |
| FR-025 | Denied notification permission leaves Activity available | Specify a permitted local notification, the result of opening a stale alert and the absence of sensitive lock-screen content. |
| FR-048 | Skipping or cancelling leaves Telegram off | Specify private recipient verification, the approved test and confirmation of receipt before enabling delivery. |

These are review tasks within existing scope. Preserve IDs. Where a secondary case changes the intended user outcome, return that specific change to the owner before treating it as a requirement.

## 4. Risk and verification plan

| PRD risk | Check in the documents | Evidence needed later |
| --- | --- | --- |
| RISK-001 · Interrupted sends | State diagrams separate transport, process, task and delivery certainty | Fault injection with event counts, host restart and an Android process kill |
| RISK-002 · Provider changes | Each recipe names the official interface, prerequisites, fallback and review date | Version-specific negative and positive contract results |
| RISK-003 · Model capacity | The guide checks storage and memory before downloading | A constrained host refuses an unsuitable model without starting the download |
| RISK-004 · Concurrent writes | Distinguish one input controller from separate writers editing one project | A conflicting patch preserves user edits or fails safely |
| RISK-005 · Shared data exposure | Trace permissions on the VPS, including provider terms and revocation | Two isolated member sessions and denied cross-member reads, writes and approvals |
| RISK-006 · Lost device | Separate key revocation from recovery of settings or history | A new phone regains allowed data while the former device remains blocked |
| RISK-007 · Paid dependency | Keep a no-cost path for each routine check. Mark any live external test separately | Local simulation with zero billed calls. A real provider reply still requires a separately authorized test |

### 4.1 Evidence levels

- **During document review**, inspect requirements, run structural checks and walk failure paths with synthetic examples. A design walkthrough can reveal a missing transition. It cannot show that an application works.
- **During a future authorized feasibility trial**, test the highest-risk session case on the available hardware before committing to a stack. Compare candidates with identical fixtures. Capture OS, build, keyboard, device conditions, versions and failures. Disqualify unresolved misrouting, duplicate actions and privilege failures before comparing speed.
- **During implementation**, record commands, dates and observed outcomes in a [phase record](../implementation/README.md). Keep simulated, physical-device and live-provider results distinct. Assign phase numbers and advance requirement status only when justified by the authorized work.

### 4.2 Review cycle and Gate 3 handoff

1. Read the [checkpoint](STATUS.md), the source draft, related IDs and decisions. Surface only unresolved owner choices that affect the current document. Preserve the original scope and English file conventions.
2. Show the proposed changes to the existing outline if material. Revise the assigned draft in place. Link new decisions, update its version and change history, and flag remaining assumptions.
3. Have the reviewer check terminology, threat boundaries, positive and negative paths, sources and affected mappings. Run the checks below from the repository root. Confirm external references separately.
4. Return the document, actual verification evidence and open issues for its own review. Record approval only when given. Use a [change request](../change-requests/README.md) for a material revision to an approved baseline. Routine draft changes do not create release fragments.
5. After the six reviews, audit the complete [matrix](../traceability.md). Confirm each requirement has a meaningful test and control, including secondary controls missed by a single primary mapping. Report gaps and corrections before requesting Gate 3 approval. Keep the work resumable in the repository.

```powershell
node docs/_meta/check-docs.mjs
git status --short
git diff --check
git diff --cached --check
```

**Gate 2 acceptance.** The owner accepts this review order, division of work and handling of open questions. The next deliverable is the PRD review. No individual draft, runtime choice, implementation phase or release receives approval through this gate.
