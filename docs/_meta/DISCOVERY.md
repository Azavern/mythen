# Discovery summary and review queue

Updated 2026-12-23 · Gate 1 ready for owner review · [Resume here](STATUS.md)

The interview takes place in Indonesian. Project files use English. Save working drafts in the [project repository](https://github.com/Azavern/mythen) during discovery. Writing a draft does not approve a milestone or authorize an application build.

## 1. Summary for Gate 1

**Decision requested.** Review the personal Android scope and the order of later work. Acceptance would allow the documentation plan to proceed to review. Technical proposals, numerical targets, later platform details, publication spending and implementation still need separate evidence or decisions.

**First successful journey.** A beginner practices without a server, rents a VPS directly, verifies the host and approves each setup action. They get a real reply through their chosen tool. An experienced user skips practice, starts another session on a second host and can return to the correct running task after an interruption. Telegram remains optional throughout.

FINAL means a stated direction or a delegated engineering decision. ASSUMPTION means a proposed detail. OPEN identifies a choice or missing evidence. These labels concern discovery only. Requirement delivery status lives in the [matrix](../traceability.md).

| Topic | Direction and evidence | Status |
| --- | --- | --- |
| A · Outcome | Let a person get an actual response and manage several VPS sessions from a phone. [DEC-001](../decisions/DEC-001-infrastructure.md) | FINAL |
| A · Business model | [DEC-007](../decisions/DEC-007-access.md). Developer budget and external usage charges have separate owners. | FINAL |
| A · Audience | Developers and newcomers are the initial test groups. Public markets and actual baseline metrics need research. | ASSUMPTION |
| B · Features | [DEC-003](../decisions/DEC-003-setup.md) and [DEC-004](../decisions/DEC-004-sessions.md). Include Terminal, Agent and Chat, major providers, custom connections and self-hosting. | FINAL |
| B · Scope order | [DEC-002](../decisions/DEC-002-rollout.md) and [DEC-005](../decisions/DEC-005-workspaces.md). Personal Android before shared workspaces. | FINAL |
| B · Notifications | [DEC-013](../decisions/DEC-013-notifications.md). Support app notifications and optional guided Telegram from the user's VPS. Keep approvals inside Mythen. | FINAL |
| C · Stability | Proposed reference trial of two hosts, three sessions, 100 selections and 20 interruptions. Set final thresholds on the target phone. | ASSUMPTION |
| C · Continuity | [DEC-012](../decisions/DEC-012-session-persistence.md). Prefer persistent Terminal and Agent sessions where supported. Allow temporary sessions. | FINAL |
| C · Availability | No service SLA from Mythen. Measure host recovery, application state and remote process loss independently. Formal recovery objectives remain open. | OPEN |
| D · Connectivity | [DEC-001](../decisions/DEC-001-infrastructure.md). Ubuntu and Debian guided, other Linux manual. | FINAL |
| D · Platform choices | Compare Tauri, Flutter and native implementations on the same device. Exact versions, data store and CI environment are pending. | OPEN |
| E · Safety | Key-first login with password support, default configurable lock, stepwise consent and private history with opt-in sharing. | FINAL |
| E · History | [DEC-008](../decisions/DEC-008-chat-history.md). Mythen Chat history defaults to the selected VPS. Users can select the current device or temporary mode. | FINAL |
| E · Personal retention | [DEC-009](../decisions/DEC-009-personal-retention.md). Users may enable a time limit, a storage limit, both or neither. | FINAL |
| E · Cleanup | [DEC-010](../decisions/DEC-010-cleanup-consent.md). Ask before each personal cleanup by default. Automatic cleanup requires an explicit choice. | FINAL |
| E · Personal backups | [DEC-011](../decisions/DEC-011-selective-backup.md). Encrypt selected settings, VPS profiles and device-only Chat history. Configure credentials again after restore. | FINAL |
| E · Operations | Shared retention, shared exports, lost-device access recovery, reporting contact and jurisdictions. | OPEN |
| F · Interaction | English and Indonesian, skippable first-run guide, replay without resetting progress and configurable session switching. | FINAL |
| F · Defaults | Grouped session panel, device language, one-minute background lock, Balanced agent policy and Chat-only invitations as starting points. | ASSUMPTION |
| G · Governance | [DEC-006](../decisions/DEC-006-governance.md). Owner direction, AI engineering, open contributions and MPL 2.0. | FINAL |
| G · Resources | Windows PC and physical Android phone. [DEC-007](../decisions/DEC-007-access.md). No deadline has been agreed. | FINAL |
| H · Working files | Save incremental drafts and sync to GitHub. Keep tested behavior separate from proposed behavior. | FINAL |
| H · Release policy | Milestone evidence, release fragments, a thin index and material revisions by change request after approval. | ASSUMPTION |
| I · Platform expansion | Local execution on Windows alongside VPS use. Later Android on-device inference. | FINAL |
| I · Testing | iOS appears in the outline. Hardware access, distribution, supported OS versions and scheduling remain open. | OPEN |

## 2. Questions and evidence needed

| Order | Subject | Working proposal | What resolves it |
| --- | --- | --- | --- |
| 1 | Alerts while closed | Use a verified event source and sender on the VPS. Keep external alerts off until configured. | Engineering checks permission denial, bot pairing, deactivation, privacy and receipt on Android before claiming delivery |
| 2 | Recovery | Use an independent host console and per-device keys. Compare a clean reconnect with a selective restore. | Exercise replacement, revoked access and loss of the only backup |
| 3 | Persistence support | Check the selected host and tool independently before promising reattachment. | Exercise connection loss, last logout, phone process death, a changed controller and host reboot |
| 4 | Compatibility | Begin with supported Ubuntu LTS and Debian Stable images. Select versions, CPU families, minimum OS and resource profiles per tool. | Engineering records a reproducible test matrix and stack selection |
| 5 | Shared access | Enforce member limits on the VPS. Consider scoped invitations and read-only snapshots. | Owner review of sharing, retention, export and deletion plus isolation tests |
| 6 | Product experience | Calibrate KPIs, themes, accessibility and reporting needs. | Observe both audiences on a physical phone |
| 7 | Operations | Confirm private reporting, markets, applicable requirements, support commitments, agent conventions and distribution options. | Owner and engineering review before accepting external releases |
| 8 | Later targets | Validate native Windows first, then assess WSL, additional model engines and iOS. | Platform-specific evidence and owner prioritization |

Publication fees and channels are explicitly deferred until release planning. Selecting optional Telegram support does not create a bot, send a test, grant access to an account or authorize a purchase.

**Proposed review boundaries.** Resolve recovery, persistence, Android compatibility and notification feasibility during technical design and controlled trials. Keep shared access and later platform details in their own milestone reviews. Confirm reporting, legal scope, store eligibility and any spending before public distribution. The owner can reopen any item during review.

## 3. Documentation plan for review

| Order | Output | Dependency and check |
| --- | --- | --- |
| 1 | [PRD](../planning/PRD.md) | Reconcile the owner answers, glossary, scope, later milestones and acceptance cases |
| 2 | [Blueprint](../planning/BLUEPRINT.md) | Trace each case to a component, state owner and recovery outcome |
| 3 | [Security](../planning/SECURITY.md), [design](../planning/DESIGN.md) and [engineering](../planning/GUIDELINES.md) | Review in parallel once the contracts are stable. Align consent, permissions, accessibility and tests |
| 4 | [Agent instructions](../../AGENTS.md) | Confirm reading paths, authority and real commands |
| 5 | [Traceability](../traceability.md) and [navigation](../README.md) | Check every identifier in both directions, internal links, unverified claims and evidence boundaries |

Gate 1 reviews discovery. Gate 2 reviews this sequence. Review each document, then use Gate 3 for the consistency audit. Maintain the files throughout these reviews. Implementation needs a separate request and a bounded phase. There is no implied approval from a commit.

## 4. Research map

- [Connections](../research/connections.md) covers obtaining a VPS, SSH, private routing, firewall reachability, trust, interruption, notifications and lost devices.
- [Providers](../research/providers.md) covers interactive setup, CLI login, API tests, custom service destinations, capacity and installing a model.
- [Platforms](../research/platforms.md) covers Android input, lifecycle, Tauri and alternatives, store review, Windows and local models.
- [Workspaces](../research/workspaces.md) covers isolation, rights, invitations, revocation, history and permitted provider sharing.
- [Governance](../research/governance.md) covers contributions by people and agents, review, disclosure and licensing.
