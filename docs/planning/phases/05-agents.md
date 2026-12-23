# Phase 05 · CLI setup and supervised agents

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Guide a CLI login and supervise a supported agent decision in its original context.

**Prerequisites.** [04](04-terminal.md)

**Delivery targets.** FR-016, FR-017, FR-019, FR-026

## 1. Build in order

1. Extend UI-09 and UI-04 with the [provider guide](../../research/providers.md) and destination summary. For each installed version check official documentation, license, sign-in eligibility, host support, existing state, account and outbound access. Document verification date and rollback. Separate installation, login, configuration and one potentially billable test. Cancel each independently.
2. Offer manual CLI use in Terminal. Keep interactive login, browser/device flow and API credentials distinct. Show which user account and machine will hold credentials. Never transfer a phone browser session or capture CLI tokens. For headless or unsupported sign-in, show the official alternative if verified or leave the route unavailable.
3. Implement AGENT as a new managed run on a separate channel. Establish capabilities for progress, changes, decision, cancellation and recovery separately. Evaluate these candidates in order using [Blueprint section 6.2](../BLUEPRINT.md#62-provider-capability-matrix). Check official support again before enabling any version.

| Tool | First experiment | Specific failure to exercise |
| --- | --- | --- |
| Codex | App Server over standard input and output with the user's supported CLI login | Restore a thread without its original turn or server instance. Reject the old decision |
| Claude Code | Interactive CLI separately from a supported SDK callback in a dedicated context | Expire the callback while the underlying conversation remains visible |
| Antigravity | Interactive CLI separately from an eligible ACP session | Lose the ACP process. A saved conversation cannot answer the former request |

4. In UI-07 show real events and a reviewable action with destination, project, scope, change and expiry. Intersect requested autonomy with verified tool, host and user limits. Make unsupported levels unavailable. Strict, Balanced and Automatic are examples. Changing a level cannot answer pending work or waive setup consent.
5. Correlate pending intent, revision, session, controller generation, host lifetime and request ID. A live denial is one recorded decision. A stale response has zero effects. Reject conflicting reuse of a request ID and refresh after a gap. Distinguish decision acknowledgment from completion.

## 2. Exit checks

- SEC-003, SEC-005 and SEC-010. For each tool exercise cancelled login, authenticated but unanswered, a manually observed answer and missing account eligibility. Cancel a paid test and count zero requests. Display execution host, processing destination, model when known and possible charges before proceeding. Keep each credential scoped.
- SEC-007 to SEC-009. Inject a prompt-like terminal line, malformed event, duplicate request and stale controller. All yield zero decisions. On the original pending request, test deny and allow separately. Count one effect per current action. Test forbidden actions and setup under every supported policy.
- Repeat with a real supported agent on a separately authorized host before claiming supervision. Preserve an active run when a managed interface is missing. Offer a new Terminal only if the user chooses it. Record manual, simulated and verified outcomes separately.

## 3. Handoff and recovery

Deliver a capability matrix by tool and version, a fixture for every observed outcome and an independent manual route. Disable only the failing adapter or capability. Preserve existing CLI configuration, active processes and drafts. Include explicit user-approved upgrade or removal instructions for changes made during setup.
