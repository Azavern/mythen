# Mythen · Architecture blueprint

| Version | Date | Status | Owner |
| --- | --- | --- | --- |
| 0.7 | 2026-12-23 | Draft for review | Product owner |

## 1. System boundaries

An Android client selects a profile and opens an authenticated connection to the chosen host. A command runs on that machine. A model may run there or at an explicitly selected external provider. The diagram shows a proposal for the personal Android release and later extensions.

```mermaid
flowchart LR
  subgraph Client
    A[Android UI] --> S[Session coordinator]
    S --> V[Device key references]
    S --> T[Verified SSH connection]
  end
  subgraph UserVPS[User VPS]
    T --> P[PTY or persistent session]
    P --> C[Original CLI]
    T --> R[User API client]
    T -. optional .-> H[Helper and membership policy]
    H --> I[Isolated member context]
    I --> R
    R --> O[Local model]
  end
  R --> E[Approved external endpoint]
  C --> E
  S -. later .-> L[Windows local process or Android local model]
```

## 2. Invariants

- Bind every input to host identity, account, workspace, member, session and controller generation. A screen label or selected tab MUST NOT serve as the routing key.
- The execution environment MUST enforce privileged actions. Hidden controls alone are insufficient.
- Keep raw terminal input, structured agent events and Chat responses separate. Untrusted output MUST NOT create an approval.
- A host switch MUST NOT move a credential, draft or unanswered request. A disconnect MUST NOT trigger blind retries.
- No client path may require a Mythen-owned network service. A user declining the helper retains the supported personal path.

## 3. Candidate technologies and validation

[UNDECIDED] No framework has been selected. Start with native Android as a comparison baseline because the available phone is the first validation target. Compare identical cases before committing to a stack. See [platform evidence and constraints](../research/platforms.md).

| Layer | Candidate | Trade-off and test |
| --- | --- | --- |
| Android client | Kotlin and native UI | Direct lifecycle and key APIs. Measure input and terminal accessibility. Additional desktop work |
| Shared client | Tauri 2, Rust and xterm.js | Potential code reuse. Verify WebView selection, keyboard composition, ordered output and bridge isolation |
| Shared client | Flutter and Dart | Shared widgets. Check terminal maintenance, IME, SSH host verification and native key integration |
| Connectivity | SSH over a reachable address or user VPN | Direct access needs a permitted route. Verify identity even inside a VPN. No automatic firewall changes |
| Continuity | Verified terminal multiplexer or native agent reattachment, temporary route otherwise | Test detachment, last logout and restart separately. Disclose any fallback before launch |
| Data | Local profile database and platform key store | Use identifiers for secrets. Compare transactional migration, backup exclusion and device loss |
| Collaboration | Owner-managed helper over a private channel | Extra maintenance. Require enforceable membership before exposing managed features |

For the connection baseline see [DEC-001](../decisions/DEC-001-infrastructure.md). A public gateway adds a reachable service, certificate management and a separate authorization surface. Prefer an existing private route. If inbound access is blocked, show the owner how to check the host console and network rules. Do not open a port automatically.

## 4. Components and responsibilities

### 4.1 Client and setup

| ID | Owns | Cannot do |
| --- | --- | --- |
| APP | Lock, language, preferences, navigation and local lifecycle | Treat unlock as approval |
| SETUP | Practice data, per-step plan, preview, consent, progress and verification | Run a second action on the previous consent |
| STORE | Profile records, trust pins, credential references and authorized history policy | Persist a password or sync secrets through general device backup |
| LINK | Address resolution, SSH identity verification and separate connection handles | Authorize access based on display names |

### 4.2 Active work

| ID | Owns | Cannot do |
| --- | --- | --- |
| SESSION | Controller ownership, pending sends, reattachment and event order | Replay ambiguous input |
| TERM | Pseudoterminal (PTY), input keys, resizing and bounded scrollback | Turn escape sequences into native actions |
| AGENT | Versioned integration capabilities, progress, proposed changes and approvals | Convert arbitrary shell text to a trusted action |
| CHAT | Provider requests, response stream, model choice and cancellation state | Invoke terminal or agent tools |
| NOTIFY | Activity, Android notifications and opt-in Telegram delivery from the user's VPS | Send session content or accept approvals from a message |

### 4.3 Execution and collaboration

| ID | Owns | Cannot do |
| --- | --- | --- |
| HOST | Remote transport adapter, optional helper and later local adapters | Change execution location silently |
| POLICY | Server-derived identity, capability checks, scope, quotas and revocation | Trust a member ID supplied by the client |
| INVITE | Single-use grant, expiry, redemption and device replacement | Send the owner's CLI or provider credentials |

## 5. Proposed data model

```mermaid
erDiagram
  PROFILE ||--o{ SESSION : connects
  WORKSPACE ||--o{ MEMBERSHIP : includes
  MEMBERSHIP ||--o{ SESSION : owns
  SESSION ||--o{ ACTION : awaits
  MEMBERSHIP ||--o{ CONVERSATION : authors
  CONVERSATION ||--o{ SHARE : grants
  MEMBERSHIP ||--o{ SHARE : receives
  WORKSPACE ||--o{ ROUTE : exposes
  ROUTE ||--o{ SESSION : selects
```

| Entity | Key fields | Authority and lifetime |
| --- | --- | --- |
| Profile | profileId, host, port, pin, account, keyRef | Device. Remove locally after confirmation. Distinguish from server revocation |
| Workspace, membership | workspaceId, principalId, policyVersion, expiry | Owner VPS for managed access. Personal sessions use a local owner identity |
| Route | routeId, executionTarget, origin, model, credentialRef, capabilities | Scoped to host and principal. Recheck when destination changes |
| Session | opaqueId, remoteId, hostEpoch, controllerEpoch, lifetimeMode, lastObservedAt | Local reference and remote process. A reboot invalidates process bindings |
| Action | actionId, sessionId, epoch, intent, expiry, outcome | Issuing integration. Confirm only while still valid |
| Conversation | workspaceId, authorId, conversationId, historyMode | [DEC-008](../decisions/DEC-008-chat-history.md) governs persistence. Temporary identifiers exist only in memory |
| Share | authorId, recipientId, selection, expiry | [UNDECIDED] Consider a separate read-only snapshot only after an explicit preview and grant |

Keep terminal history, provider history and Mythen Chat storage separate. Validate all foreign keys in the same workspace and member scope. A fresh install must establish a new trust relationship before accessing any remote history.

### 5.1 Chat storage and recovery

The Chat adapter routes a request to the selected model. STORE decides where Mythen keeps its own record. These operations can fail independently. A completed response with a failed save must remain distinguishable from a failed model request.

| Mode | Proposed storage path | Check after device loss |
| --- | --- | --- |
| VPS, default | Read or write private records over the verified personal SSH connection, using a permitted file subsystem where available. Managed workspaces use a server-authorized history operation | Require a verified host and authenticated author. Fetch only retained records within the current workspace |
| This device | Keep the transcript in protected app data. Exclude it from automatic transfer | An explicit encrypted backup can transfer the selected local history. Reconnecting to the VPS alone cannot restore it |
| Temporary | Keep only live conversation context in memory. Skip persistent indexes, previews, draft restoration and transcript backups | No Mythen transcript is available after closing the conversation or losing the process |

[ASSUMPTION] Bind each new conversation to its initial mode. Changing the preference affects subsequent conversations only. If the selected store is unavailable, show the failure and let the user decide whether to retry saving or choose another mode for a new chat. Do not switch stores, queue a hidden copy or repeat a model call. Where supported, deduplicate a save by conversation and message ID after checking its prior outcome.

Test with three synthetic markers, then relaunch, reconnect from another profile and inspect authorized and unauthorized stores. Repeat with a full disk, a missing file subsystem, a revoked member and a connection lost after the provider replied. Inspect the number of model requests independently of the number of save attempts.

### 5.2 Personal history limits

[DEC-009](../decisions/DEC-009-personal-retention.md) defines the supported combinations. The algorithm below is a proposal for review. Selecting candidates does not authorize deletion.

1. Scope the rule to the authenticated author, personal workspace and selected store. Read two optional positive values, age in days and size in bytes. An absent value disables that check. Reject invalid input rather than interpreting zero as a command to erase all records.
2. Measure the saved Mythen chat content and its owned attachments once. Exclude unrelated files. Use the last saved message time in UTC for age. Reading a chat does not refresh that time. If timestamps, ownership or size are unreliable, stop and show the uncertainty.
3. If time is enabled, select inactive conversations at least that old. Deduct their recoverable bytes once from the projected total. For a size limit, add the least recently updated eligible conversations until the projected total is at or below the limit. Break ties by stable conversation ID. Keep active conversations and unsent work out of the candidate set.
4. Report projected remaining usage, selected IDs and any unresolved excess. Recheck identity, store, rule revision, current activity and conversation versions immediately before any authorized cleanup. Recalculate if the preview is stale. Reconcile the actual result after interruption.
5. When a user-managed VPS is unreachable, mark the estimate stale. Without a running service, check at the next authorized connection. Do not promise a deletion deadline while disconnected. A full disk can still block a save with both limits disabled.

**Worked fixture.** Four closed chats contain 25 MB, 15 MB, 30 MB and 50 MB. Their last messages are 45, 20, 10 and 2 days old respectively. Assume unique content, decimal MB and no concurrent edits. The exercise predicts candidates without modifying any record.

| Age | Size | Proposed candidates | Remaining |
| --- | --- | --- | --- |
| Off | Off | None | 120 MB |
| 30 days | Off | 45-day chat | 95 MB |
| Off | 100 MB | 45-day chat | 95 MB |
| 30 days | 100 MB | 45-day chat once | 95 MB |
| 30 days | 80 MB | 45-day and 20-day chats | 80 MB |

Repeat with total size exactly equal to the cap, a new message after preview, one active chat larger than the cap, a second host with identical thread names and temporary mode. Verify that no rule crosses author or store boundaries.

### 5.3 Cleanup authorization and interruption

[DEC-010](../decisions/DEC-010-cleanup-consent.md) sets the default to confirmation for every batch. The following execution rules are proposed for both personal stores.

| Event | Proposed response |
| --- | --- |
| No eligible records or both limits off | Do nothing. Do not request approval |
| Eligible batch in confirmation mode | Preview the store, affected chats and expected savings. Bind one confirmation to that exact batch. Cancel, dismissal or timeout grants no authority |
| Explicit opt-in to automatic mode | Record the selected store, author and current rule revision. Check that grant before each removal |
| User disables automation, changes a rule or restores settings | Invalidate pending automatic work. Return to confirmation for the affected policy |
| A chat changes or becomes active after selection | Exclude that chat and recompute. Never extend a previous confirmation to additional records |
| Disconnect or partial failure | Inspect the store on return. Show what was removed, retained or remains unknown. Never replay a stale batch |

Use a version check at the point of deletion. Stop if the adapter cannot confirm authorization and record identity together. A personal SSH client can evaluate cleanup when connected. Automatic mode alone cannot schedule work on an unreachable VPS.

**Revocation test.** Queue two eligible records. After the first removal, switch to confirmation mode. Verify that the second remains until confirmed. Repeat with the second record receiving a message, a changed host identity and a lost connection. Report the first removal accurately in each case.

## 6. Integration contracts

The following logical messages illustrate a structured integration. They are synthetic and define no public HTTP endpoint. The server derives identity from the authenticated connection. Never place a secret in the envelope.

```json
{"kind":"approval.respond","version":1,"session":"s7","hostEpoch":"h3","controllerEpoch":4,"action":"a9","choice":"deny","requestId":"q8"}
```

```json
{"kind":"approval.result","requestId":"q8","session":"s7","action":"a9","result":"rejected","reason":"stale_action","refresh":true}
```

A capable receiver atomically checks identity, current policy, expiry, session generation and the exact pending action. Record an outcome once per request ID and reject a reused ID with a different payload. A duplicate delivery must never perform a second action. Raw SSH bytes have no such contract. Report delivery as unknown after an ambiguous write.

| Route | Proposed adapter | Failure boundary |
| --- | --- | --- |
| Terminal | SSH PTY, terminal size and byte stream | A surviving shell is not proof of agent success |
| Agent | Only an officially supported structured interface for the installed version | Fall back to the original terminal when events or approvals are unavailable |
| Hosted Chat | User-configured client on the VPS with provider-specific request mapping | Do not reuse a CLI login as a general API key |
| Custom Chat | Text-only OpenAI-compatible adapter first | Validate destination, protocol and response shape before enabling streaming |
| Self-hosted | Installed Ollama service reached locally from the VPS | Verify model identity and processing location. Do not expose the model port publicly |

Without a persistent helper, propose a supported existing CLI or API client on the VPS. Pass structured data over a separate SSH channel with fixed process arguments and bounded standard input. Probe prerequisites first. Avoid shell interpolation of the prompt. If the route cannot be tested safely, disable that capability and explain the missing prerequisite. See [provider recipes](../research/providers.md).

## 7. Recovery and conflicting work

```mermaid
sequenceDiagram
  participant U as Phone
  participant S as Coordinator
  participant V as VPS
  U->>S: Submit once for session A
  S->>V: Send to verified owner of A
  V--xS: Link lost before acknowledgement
  S-->>U: Delivery unknown, last observation shown
  U->>S: Reconnect
  S->>V: Verify host, principal and original session
  alt Exact match
    V-->>S: Current state and pending action if supported
    S-->>U: Restore view without replay
  else Missing or ambiguous
    S-->>U: Explain uncertainty and offer a new session
  end
```

Track transport, remote process and task state independently. A connected transport can coexist with a missing process. A suspended phone can coexist with a live task. Hand off only after the old controller relinquishes input at verified idle. If the integration cannot enforce this, keep the controllers independent.

Controller exclusivity does not prevent two processes from writing one file. For managed edits, reserve a project path per writer or offer isolated worktrees. Reject stale patches against changed content. For unrestricted terminals, warn that external writers cannot be controlled. Never discard an existing change to resolve a conflict automatically.

### 7.1 Selecting a session lifetime

Use [DEC-012](../decisions/DEC-012-session-persistence.md) when creating Terminal and Agent sessions. A user's explicit temporary choice takes priority. Check the specific host, account, tool and integration version. A different tool on the same VPS can have a different result.

| Evidence at launch | Effective choice | What the user can expect |
| --- | --- | --- |
| Verified detach and reattach for this terminal | Persistent by default | Reconnect to the same surviving terminal |
| Agent supports identifying a live run and safely restoring its controller | Persistent by default | Retrieve the live state, refresh any pending action and resume supervision |
| Only a saved conversation, CLI login or surviving shell is available | Temporary for Agent unless a separate supported path exists | Reopen history or use Terminal where available. Never claim the original agent is attached |
| Support is unavailable, unverified or failed during creation | Explain before continuing | Choose a temporary session, cancel or enter guided setup where available |

For Terminal, evaluate [tmux](https://man.openbsd.org/tmux.1) as a candidate. Check host logout policy and session settings. Discovering an installed binary alone is insufficient. For Agent, validate the integration's own event and approval channel. An approved setup step may install a missing dependency. Session creation must not install one implicitly.

### 7.2 Reconnection and stopping

1. Record the effective mode and opaque session reference after the remote target confirms creation. If the response is lost, reconcile before starting any replacement. Keep controller credentials out of exports.
2. On phone lock, hide protected UI and block input. On transport loss, mark the last observation stale. Neither event ends remote work. Unattended execution stays within the existing autonomy policy and never resolves a pending approval by itself.
3. Reconnect through a verified host and account. Match the workspace, principal, server lifetime, remote instance and controller generation. Reject a name-only match. If a different controller is active, keep this view read-only.
4. Refresh task state and pending actions before enabling input. When a process has ended or the VPS rebooted, offer a new session separately. If status is uncertain, preserve that uncertainty. Never replay the prompt or infer success.
5. Disconnect releases the client connection. End session targets only the verified remote instance after explicit user action. If the tool cannot stop underlying child tasks, state that limitation. If the result is lost, inspect status before offering another stop request.

**Acceptance fixture.** Use two equally named sessions on separate hosts with distinct run IDs. Test a long-running terminal command and an agent waiting for confirmation. Lock the phone, change networks and kill the Android client in separate trials. Check one execution, one controller and zero automatic approvals. Repeat after changing the host identity, expiring membership, disabling persistence, ending the process and rebooting the VPS. A stale session must never attach to a replacement with the same label.

## 8. Infrastructure and deployment

1. Develop on Windows with local fixtures. Use disposable hosts on an existing machine for integration where practical.
2. Test an Android build on a physical phone. Use isolated secrets and record OS, ABI, versions and permission state.
3. Test the helper as an opt-in component. Preview installation, version, privileges, data directory and removal. Validate before activation and retain a recovery path on failure.
4. For shared operation, isolate execution identities and keep the policy service outside member-controlled processes. Reject restricted Terminal access if the OS cannot enforce its boundaries.
5. Distribute only reviewed artifacts. Users manage operational hosts, accounts and backups. No centrally hosted staging or production service is required.

## 9. Observability

Track event type, opaque correlation ID, component, result class, latency and a coarse timestamp locally. Do not capture prompts, keys, IP addresses or terminal output by default. Expose last contact and current uncertainty. A local notification requires an observed event.

### 9.1 Delivery paths

[DEC-013](../decisions/DEC-013-notifications.md) establishes two independent paths. The phone can display a local alert only when it observes a reliable event and permission allows it. Telegram can work while the app is closed if a verified event source and sender on the user's VPS continue running.

```mermaid
flowchart LR
  A[Verified tool event on VPS] --> B[Current session state]
  B -->|Live connection or later refresh| C[Mythen Activity]
  C -->|Permission granted| D[Android local alert]
  A --> E{Telegram enabled and recipient valid}
  E -->|Yes| F[VPS sends a fixed message]
  F --> G[Private Telegram chat]
  E -->|No| H[No external dispatch]
```

Use a supported tool hook or an optional sender in the user-hosted helper. Keep server changes subject to setup consent. If neither path can emit verified events, explain that external alerts are unavailable for this tool. Never infer success from an idle terminal, a lost connection or an agent turn ending.

| Observed event | Example external text | Follow-up in Mythen |
| --- | --- | --- |
| Input requested | A session needs your input. Open Mythen. | Unlock and fetch the current request |
| Confirmed completion | A task finished. Open Mythen for details. | Check the final result in the original session |
| Confirmed failure | A task needs attention. Open Mythen. | Show the failure only to the authorized user |
| Unknown or stale status | No external message | Show last observation time and reconnect |

### 9.2 Proposed delivery contract

1. Bind each route to a host, principal, verified private recipient and configuration revision. Keep the bot token on the selected VPS. Allow outbound requests only to the documented Telegram Bot API destination.
2. Accept a structured tool event from an authorized source. Deduplicate by session, event identity and route revision. Build a fixed localized message from the allowed event type. Never forward the source payload.
3. Recheck route status, permission, expiry and whether the request still applies before dispatch. Send through the [Telegram Bot API](https://core.telegram.org/bots/api) with paid broadcasts disabled. Do not accept commands or approvals through Telegram.
4. Separate server acceptance, human confirmation of the test and actual event delivery. Respect rate limits. Bound retries and expire stale events. A timeout after sending has an uncertain result. Avoid blind resends and never promise exactly-once delivery.
5. On disablement, invalidate unsent work for that revision. If the VPS is offline, show that delivery may continue until the host confirms disablement. Explain the independent option to revoke the bot token. Never stop the active task to stop alerts.

Test with a synthetic event source and a local receiver first. Cover denied Android permission, a closed client, duplicate events, a revoked recipient, a delayed approval, a rate limit and a timeout. Verify receipt separately on a real device before claiming end-to-end delivery.

## 10. Capacity, backup and recovery

Use bounded queues and per-session flow control. Keep a visible truncation marker when dropping old scrollback. Reconcile after reconnect with backoff and jitter for transport only. A different host must remain responsive. Determine safe concurrency by memory, CPU, network, model size and provider quotas.

Test a clean restore using a fresh device key. Preserve independently backed-up workspace records only after verifying the owner and a compatible schema. A VPS snapshot can restore files but cannot guarantee active process recovery. Measure recovery time and data loss separately for each storage mode.

### 10.1 Personal encrypted backup

[DEC-011](../decisions/DEC-011-selective-backup.md) sets the export boundary. STORE should construct a portable data set from explicit fields. Copying the entire application database would include unrelated state.

| Category | Proposed portable fields | Exclude |
| --- | --- | --- |
| Settings | Locale, appearance, session layout and limit values | Device lock exemptions, automation consent and outstanding approvals |
| VPS profiles | Label, address, port and account name | Passwords, SSH key material, passphrases, access tokens, API keys, active connections and inherited trust |
| Device-only Chat | Selected personal transcripts, titles and message timestamps | Remote and temporary transcripts, active drafts, CLI logs, grants and other members' content |

All three categories are independent. An archive containing only local chats must be readable without restoring a VPS profile. Render orphaned conversations as local history. Do not invent a provider connection, send a message or attach the conversation to an account by name.

### 10.2 Proposed export and restore transaction

1. Unlock the app, select at least one category and review the scope. Prepare a versioned, bounded snapshot with counts and stable record identifiers. Include no executable instructions or credential handles.
2. Use a maintained authenticated encryption library. Keep the manifest and all user content inside the encrypted payload. Use a portable unlocking method that works on a replacement phone. A separate backup passphrase is proposed. Never write an unprotected intermediate export.
3. Let the user choose a destination. Indicate success only after the complete encrypted file is written. Warn if a partial file may remain after an interrupted write. There is no Mythen storage service.
4. On import, unlock and validate the archive before preview. Check its supported version, integrity, resource limits and allowed fields. Reject unexpected privileged state. Do not trust filenames or links inside an archive.
5. Show available categories and collisions. Propose skipping identical records, keeping current data on conflict and offering an explicit separate copy where safe. Stage only selected changes. Commit atomically after approval or keep the original state intact on failure.
6. Keep imported profiles disconnected. Recheck the server identity independently and configure authentication on the destination device. Fetch authorized VPS history only after sign-in. Keep existing local security protections and require fresh authorization for automatic cleanup.

[NEEDS VERIFICATION] Validate device-to-device portability, safe interruption and large archive handling before choosing a format or library. Test all seven nonempty category combinations, empty selection, duplicate import, wrong passphrase, damaged data, unsupported version, cancellation and a full destination. Compare before and after state with synthetic records.

## 11. Test strategy

Start with routing, permission and reducer tests. Add provider contracts with corrupt, interrupted, expired and duplicate events. Replay SSH, lifecycle and network faults on disposable hosts. Finally run both locales on physical hardware. Cover every branch of consent and controller ownership, including denial. Use the [matrix](../traceability.md) for scenario ownership.

## 12. Proposed repository layout

```text
apps/android/            Android entry point after stack selection
apps/windows/            Later desktop client
core/                    Session, setup and policy contracts
adapters/                Provider, terminal and host integrations
helper/                  Optional user-hosted component
tests/fixtures/          Synthetic hosts, events and provider responses
docs/                    Planning and evidence
```

Only documentation is in scope for this draft. Revisit module boundaries after the framework trial.

## 13. Change History

| Version | Date | Change |
| --- | --- | --- |
| 0.1 | 2026-12-23 | Defined candidate boundaries, state, contracts and recovery cases. |
| 0.2 | 2026-12-23 | Distinguished history persistence, model execution and recovery for each Chat mode. |
| 0.3 | 2026-12-23 | Proposed retention evaluation, stale-preview checks and a worked size calculation. |
| 0.4 | 2026-12-23 | Added cleanup authority, interruption handling and a revocation test. |
| 0.5 | 2026-12-23 | Defined portable backup fields and proposed validation, conflict handling and recovery. |
| 0.6 | 2026-12-23 | Defined capability selection, reattachment and stopping for persistent and temporary sessions. |
| 0.7 | 2026-12-23 | Separated local activity from VPS delivery and documented notification failures. |

## 14. References

- [Decision records](../decisions/README.md) and [security controls](SECURITY.md)
- [OpenSSH manual](https://man.openbsd.org/ssh) and [tmux manual](https://man.openbsd.org/tmux)
- [Android process lifecycle](https://developer.android.com/guide/components/activities/process-lifecycle) and [connection research](../research/connections.md)
