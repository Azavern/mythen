# Mythen documentation consistency audit

23 December 2026 · Baseline `ab5a192` · Submitted for Gate 3

**Recommendation.** Accept the documentation package for phase planning. Clarify two research examples before using them to set defaults. No material conflict was found among the six approved documents. All 60 requirements remain PLANNED with no phase assigned. The highest unresolved engineering risk is acting on the wrong session after an interruption.

## 1. Reviewed scope

The owner approved [discovery](../DISCOVERY.md) at `1c2cc7d` and the [documentation plan](../PLAN.md) at `09fe9ae`. This review follows plan sections 3 and 4.2. It covers the root documents, planning files, research, references, templates, indexes and [13 decision records](../../decisions/README.md). The [map](../../README.md) links the full file set. The [checkpoint](../STATUS.md) records current authority.

| Approved artifact | Reviewed revision | What was compared |
| --- | --- | --- |
| [PRD 0.8](../../planning/PRD.md) | `e79d0f2` | Priorities, scenarios, seven risks, measurement assumptions and later scope |
| [Blueprint 0.8](../../planning/BLUEPRINT.md) | `f3eac64` | Component ownership, credentials, routing, capabilities and recovery |
| [Security 0.8](../../planning/SECURITY.md) | `5271fce` | Threats, control owners, denial paths and enforcement points |
| [Design 0.8](../../planning/DESIGN.md) | `5271fce` | Screen states, exits, navigation and sample labels in both languages |
| [Guidelines 0.2](../../planning/GUIDELINES.md) | `5271fce` | Test fixtures, free development path, contribution and change procedures |
| [Agent instructions](../../../AGENTS.md) | `ab5a192` | Required reading, approval boundaries, verification commands and documentation duties |

All six files retain their reviewed contents. The [matrix](../../traceability.md) carries the proposed mapping improvements. Its primary references, scenario IDs, test sections, statuses and empty phase fields match the baseline.

## 2. Findings for the owner

| Finding | Evidence and impact | Disposition |
| --- | --- | --- |
| A single reference hid dependencies | FR-015 pointed to SESSION, UI-06 and SEC-008. Checking a pending request alone misses host identity, input isolation, lock and process survival. | The matrix now includes LINK, TERM, AGENT and APP, the relevant screens, and SEC-002, SEC-004, SEC-005 and SEC-020. Review these dependencies together. |
| Quality checks cross feature boundaries | SEC-007 concerns untrusted output. SEC-012 concerns data minimization. Neither measures accessibility, localization or spending. | Keep the review points. Apply PRD sections 7 and 7.1, Design sections 6–8 and Guidelines sections 6, 9 and 10 to NFR-006 through NFR-008. Inspect both catalogs and all critical journeys, and count billed calls independently. |
| The autonomy example implies a settled default | The [provider guide](../../research/providers.md) says “Balanced · default” while its prose calls it proposed. PRD sections 8.3 and 12 and [DEC-004](../../decisions/DEC-004-sessions.md) preserve user choice. | Pending editorial approval. Use “Balanced · proposed default” and introduce the three labels as examples conditional on enforcement. Never let a policy change answer a pending request. |
| Settings navigation mixes a decision with an example | The [platform guide](../../research/platforms.md) places the menu path in a sentence marked as a decision. FR-013 requires all three layouts. Design sections 5 and 6 leave room for navigation choices. | Pending editorial approval. State the three layouts as required. Mark the Settings → Appearance → Session switcher path and initial layout as proposals. |

The last two edits also apply to the corresponding planning notes. They would leave the approved behavior intact. A change to the actual permissions, defaults or acceptance criteria requires the applicable [change review](../../change-requests/README.md).

## 3. Journey coverage and remaining evidence

The nine groups in the plan partition the 60 IDs exactly once. Related controls may occur in multiple groups. Each row below describes a document walkthrough and the observation a future test must supply.

| Journey | Primary IDs | Boundary to test |
| --- | --- | --- |
| Entry and setup · 11 | FR-001–FR-005, FR-009–FR-010, FR-026–FR-027, NFR-008–NFR-009 | Practice and replay preserve live state. Skip leaves setup unfinished. Decline the helper and test each prepared route, then remove one prerequisite. Expired consent starts no work. Identify the user’s charges before a live request. |
| Trust and device access · 6 | FR-006–FR-008, FR-023, NFR-004–NFR-005 | Stop before credentials on a changed host. Keep the other host usable. Exercise key and password paths, lost-device recovery and inspection for secret markers. |
| Live sessions · 12 | FR-011–FR-015, FR-045–FR-047, NFR-001–NFR-003, NFR-010 | Distinguish selection, controller ownership, process survival and stop confirmation. Check paste targets, duplicate labels, interruption and app termination. See section 4. |
| Agent and Chat · 7 | FR-016–FR-022 | Check Codex, Claude Code and Antigravity per supported interface. Verify Chat credentials separately for OpenAI, Anthropic, Gemini, custom endpoints and Ollama. Refuse an unsuitable model before download. A model reply grants no tools. |
| Language and accessibility · 3 | FR-024, NFR-006–NFR-007 | Complete setup, reconnect and approval with TalkBack and 200% text in English and Indonesian. Keep commands, user input and original output intact. |
| History and restore · 10 | FR-035–FR-044 | Distinguish retained VPS history from portable settings, profiles and device history. Test all four limit combinations, consent revocation and seven nonempty backup selections. Restoring a profile grants no trust. Never persist temporary Chat. |
| Notifications · 4 | FR-025, FR-048–FR-050 | Deny Android permission while keeping in-app activity. Require a verified private recipient and confirmed test for Telegram. Revoke delivery without ending work. An alert cannot authorize an action. |
| Later workspaces · 5 | FR-028–FR-032 | Check two principals on the owner's VPS. Revoke an already open channel on the server. Access to an allowed service conveys no right to another member's history. Verify sharing and provider permission separately. |
| Later execution targets · 2 | FR-033–FR-034 | Test Windows local and VPS execution independently. Test Android on-device Chat separately. Display the processing destination even when the tool runs locally. |

**Overlap review.** FR-014 determines who can write. FR-015 determines what can reconnect. FR-045 through FR-047 govern lifetime, fallback and termination. NFR-001 and NFR-002 measure failures across those paths. Likewise, FR-037 governs identity-based access to retained history and FR-042 through FR-044 govern archive contents. Each has a distinct failure case. No requirement was merged or removed.

## 4. Highest-risk walkthrough

1. On host A open an Agent run and a Terminal. Open another Terminal on B. Give both terminals the same display name. While typing on B, receive a request on A. UI-06 must keep B selected. UI-07 must show A's verified request. SEC-004 and SEC-008 bind the two actions independently.
2. Lose connectivity after a send and before acknowledgment. Preserve uncertainty. An uninterrupted control run must first show that input arrives. Neither a missing acknowledgment nor an alert permits automatic resubmission.
3. After Android closes the client, unlock on UI-10. Verify the SSH host on UI-03. Check principal, original process, policy and controller before allowing input. Refresh the request before offering any decision. A transcript alone permits no live action.
4. Repeat after restarting A with the old display name. The old instance is unavailable. A replacement requires a separate action. A conflict between writers in separate sessions also needs a file-level check. One controller per stream cannot prevent conflicting edits.

This covers RISK-001 and RISK-004. The remaining plan risks map to provider contracts (RISK-002), model fit (RISK-003), shared access (RISK-005), device recovery (RISK-006) and development cost (RISK-007). Each remains open for empirical testing.

## 5. Verification on 23 December 2026

From the repository root, run the following checks. Use the reviewed revisions above to reproduce the historical comparison.

```powershell
git status --short --branch
node --check docs/_meta/check-docs.mjs
node docs/_meta/check-docs.mjs
node docs/_meta/check-docs.mjs --reverse
git diff --exit-code ab5a192 -- AGENTS.md docs/planning docs/decisions docs/research
git diff --check
git diff --cached --check
```

- **Document inventory.** The offline checker read 39 Markdown files and resolved 336 internal file and directory links. It counted 180 distinct external URLs. File checks exclude heading anchors. Node.js v24.22.1 was used for this review.
- **Matrix.** All 60 rows have matching PRD scenarios and 68 supporting section references. The 12 components have 193 assignments, 16 screens have 174 and 21 controls have 171. The 538 assignments include 180 primary and 358 supporting references. All 49 reverse lists matched the forward pairs. No orphan or repeated target was found.
- **Additional review checks.** Expanded the plan ranges and compared sorted IDs to the matrix. Matched all seven risk IDs against the PRD and the 13 decision IDs against the checkpoint. Parsed five JSON examples, compared approval identity fields and inspected the structure of five blueprint diagrams. All 16 screen nodes were reachable from the entry node across 27 navigation edges. These checks did not render a screen.
- **Negative probes.** In memory, introduced four invalid matrix cases, three risk or decision errors, three security table omissions or errors and three missing design elements. The checker rejected all 13. One expected diagnostic initially omitted APP from the updated component list. Correcting the test expectation and rerunning the probes confirmed the intended rejection.
- **Evidence limits.** Recheck the provider, OS and policy sources before accepting live recipes. Application behavior, accessibility, persistence, recovery, service charges and notification delivery remain [UNTESTED]. No build, provider login, installation or VPS change occurred.

## 6. Next decision

Gate 3 would accept this review, authorize the two wording clarifications and open planning for Phase 01. The proposed first investigation compares Android session routing and recovery on the available Windows PC and Android phone. Use synthetic hosts and offline fixtures first. Compare Kotlin, Tauri and Flutter under identical conditions before choosing a stack.

Proposed measurements from PRD section 7.1 include 100 selections with 1 MiB of output, 20 interruptions at four boundaries and a separate process-death case. Require zero misroutes, repeated sends and unauthorized approvals. Record unknown deliveries and demonstrate fresh input after recovery. Treat the local p95 target of 200 ms and reference workloads as provisional until measured.

The phase proposal must define its IDs, exclusions, risks, exit criteria and evidence before the owner authorizes implementation. Retention defaults, backup mechanics, supported host and tool versions, shared enforcement, reporting contacts and publication terms remain open in the [checkpoint](../STATUS.md) and [discovery register](../DISCOVERY.md).
