# Mythen · Architecture blueprint

| Version | Date | Status | Owner |
| --- | --- | --- | --- |
| 0.8 | 2026-12-23 | Approved at revision `f3eac64` against [PRD 0.8](PRD.md) | Product owner |

## 1. System boundaries

The phone connects to each user-selected VPS independently. On the personal path the phone manages navigation, authorization prompts and session routing. The VPS runs the user's tools. The selected model can run on that VPS or at a provider chosen by the user. No Mythen account, relay, public API, notification backend or model proxy is required.

**Approval boundary.** The [product baseline](PRD.md) and linked [decisions](../decisions/README.md) constrain this architecture. All implementation paths below are [UNTESTED]. A candidate library, protocol example or host image does not confer support. No application stack is selected here.

```mermaid
flowchart LR
  subgraph Client[Personal Android client]
    A[Locked or unlocked UI] --> S[Session coordinator]
    S --> V[Protected local store and key references]
    S --> T[Verified SSH transport for VPS A]
    S --> U[Independent SSH transport for VPS B]
  end
  subgraph UserVPS[User VPS A]
    T -->|Terminal| P[PTY and original shell or CLI]
    T -->|Agent| G[Supported agent control interface]
    T -->|Chat| R[Request client without tools]
    T -->|VPS history only| D[Private conversation store]
    T -. optional .-> H[Helper with scoped operations]
    H -. if supported .-> G
    R --> O[Local model]
  end
  U --> B[Separate account and sessions on VPS B]
  R --> E[Approved external endpoint]
  P --> F[CLI configured service]
  G --> F
  H -. optional alerts .-> N[User Telegram bot destination]
```

The diagram shows available paths. Select exactly one execution route for an operation. An optional integration never receives a second copy of the same request. Onboarding practice uses a separate sample store and a transport with no live operations. Replaying the tutorial leaves live sessions in place and restores the previous navigation state.

**Later targets.** [DEC-002](../decisions/DEC-002-rollout.md) separates milestones. A shared workspace needs enforcement on its owner's VPS. Windows will choose either the SSH adapter or a local process adapter with its own account, filesystem and credentials. Android local Chat will need a model runtime and an offline route without shell authority. Design these as distinct target types. A failed remote request MUST NOT trigger a local fallback.

## 2. Invariants

- Bind every input to host identity, account, workspace, member, session and controller generation. A screen label or selected tab MUST NOT serve as the routing key.
- The execution environment MUST enforce privileged actions. Hidden controls alone are insufficient.
- Keep raw terminal input, structured agent events and Chat responses separate. Untrusted output MUST NOT create an approval.
- A host switch MUST NOT move a credential, draft or unanswered request. A disconnect MUST NOT trigger blind retries.
- No client path may require a Mythen-owned network service. A user declining the helper retains the supported personal path.
- Each provider, server, model, credential source and store MUST be explicit for its operation. An opaque CLI may know its own destination. Display unavailable details as unknown and do not certify a local-only route without evidence.
- Each live setup operation MUST receive its own informed approval. A login, restored preference, notification or change of agent autonomy MUST NOT satisfy that check.
- A credential reference MUST resolve only for the verified principal and destination. A saved name, changed address, forwarded URL or model output cannot rebind it.

## 3. Candidate technologies and validation

[UNDECIDED] No framework has been selected. Start with native Android as a comparison baseline because the available phone is the first validation target. Compare identical cases before committing to a stack. See [platform evidence and constraints](../research/platforms.md).

### 3.1 Android shortlist

**Proposed first trial.** Use [Kotlin](https://developer.android.com/kotlin) with Compose for screens and an isolated [Android View](https://developer.android.com/develop/ui/compose/migrate/interoperability-apis/views-in-compose) for the terminal. This exposes the phone's input, focus and lifecycle behavior early. It leaves a separate Windows UI to design. Keep test fixtures and integration contracts portable regardless of the client choice.

| Candidate | Terminal and transport to investigate | Cost and risk on the same Windows PC | Later Windows path |
| --- | --- | --- | --- |
| Native Android | Compare an audited native terminal component with an isolated web terminal. Evaluate [SSHJ](https://github.com/hierynomus/sshj) for Android compatibility and protected signing | [Android Studio and SDK](https://developer.android.com/studio/install). Confirm IME composition, accessibility, key algorithms, packaging and Android support for all dependencies | Reuse contracts, fixtures and potentially JVM logic. Budget for a desktop terminal and local process adapter |
| Tauri 2 and Rust | [xterm.js](https://github.com/xtermjs/xterm.js) in a local WebView with [channels](https://v2.tauri.app/develop/calling-frontend/) for ordered output and [russh](https://github.com/Eugeny/russh) for SSH | [Android and Windows toolchains](https://v2.tauri.app/start/prerequisites/), Rust targets and native mobile integration. Test touch selection, output backpressure and [bridge isolation](https://developer.android.com/privacy-and-security/risks/insecure-webview-native-bridges) | Potentially reuse UI and Rust routing. Retest WebView2, keyboard behavior and Windows process controls |
| Flutter and Dart | [xterm](https://pub.dev/packages/xterm) widget with [dartssh2](https://pub.dev/packages/dartssh2) and a platform bridge for protected keys | Flutter plus Android SDK. Measure text composition, selection and maintenance work. Provide an explicit host-key verifier on every connection | [Flutter desktop](https://docs.flutter.dev/platform-integration/desktop) can share widgets. Retest terminal shortcuts, native plugins and local processes |

**Dependency review.** The [Termux view](https://github.com/termux/termux-app/blob/master/terminal-view/src/main/java/com/termux/view/TerminalView.java) is a behavioral reference. Review [file and repository licenses](https://github.com/termux/termux-app/blob/master/LICENSE.md) before adopting any code. Upstream labels identify SSHJ and russh as Apache-2.0 and xterm.js, Flutter xterm and [dartssh2](https://pub.dev/packages/dartssh2/license) as MIT. The Flutter terminal package listed version 4.0.0 as published two years before this review. Check recent fixes, supported SDKs and available maintainers before relying on it.

The dartssh2 documentation describes an accept-all default when host verification is omitted. Reject any configuration that permits this. For every candidate record exact versions, release dates, unresolved advisories, native dependencies, license notices and replacement cost. [NEEDS VERIFICATION] Compatibility with [DEC-006](../decisions/DEC-006-governance.md) and maintenance viability require review of the actual locked dependency set.

### 3.2 Transport and service choices

| Choice | What it provides | Cost, limitation and disposition |
| --- | --- | --- |
| SSH to a reachable user address | Verified shell, independent execution channels and file operations where permitted | First personal path. External exposure and host policy belong to the user. Show reachability and identity failures separately |
| SSH over a user-provided VPN or overlay | Private reachability where direct access is unavailable | Same host checks and channel rules. The user supplies network membership and any associated cost. Mythen never enrolls a device automatically |
| Optional local helper reached through SSH | Versioned structured operations, event observers or durable supervision where validated | Requires user installation and maintenance. Prefer an account-scoped process or local socket accessed via a fixed command. No new public listener |
| Owner-managed gateway or relay | An alternative route for constrained networks or managed access | Defer pending an identity, transport, exposure and operating-cost review. No Mythen relay fallback |

Use the [SSH connection protocol](https://www.rfc-editor.org/rfc/rfc4254.html) to distinguish a terminal with a pseudoterminal (PTY), an execution channel without a PTY and a permitted file subsystem. Multiplex only within the same verified host and account. Shared transport failure affects every channel on that transport. Separate hosts always have independent connection state, queues and retry budgets.

### 3.3 How to choose after authorization

1. Establish an IDR 0 path under [DEC-007](../decisions/DEC-007-access.md). Use the existing PC and phone, two local SSH fixtures and synthetic provider events. Record OS builds, device class, CPU architecture, keyboard, network conditions, tool versions, build mode, setup effort and any missing license or hardware. Mark blocked candidates explicitly.
2. Run the same workload in section 11. Start with a verified shell and an agent fixture, then measure routing, rendering, approval, lock and recovery. Use the same data and screen geometry. Do not compare a debug build with an optimized build.
3. Eliminate any candidate with unresolved wrong-host input, silent trust, exposed secrets, duplicate actions, inaccessible critical controls, mandatory spending or unacceptable distribution conditions. Measure latency, memory, energy, development effort and desktop reuse among remaining candidates. Prioritize reliable Android behavior over predicted code reuse.
4. Keep a per-candidate evidence table in the authorized phase. If none qualifies, report the failing contract before selecting a stack. Record the eventual choice and trade-offs in a new indexed decision after review. No prototype is part of this document review.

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

### 4.4 Who can change a state

| State | Authoritative source | Projection and invalidation |
| --- | --- | --- |
| Selection, input focus, unsubmitted text | APP owns navigation. SESSION owns the destination and current writer of each draft | A switch changes focus only. Bind a paste preview to its original session and discard the proposed send if focus or generation changes |
| Host trust and connection | STORE holds a verified pin. LINK owns each live connection generation | A new connection must prove identity again. A changed key blocks sign-in. Replacing a pin invalidates dependent handles, controller bindings and pending consent |
| Tool availability and sign-in | The actual CLI, installed runtime or provider determines account and operation availability | HOST reports a scoped observation. Recheck on version, policy, destination or account change. No credential moves between CLI and Chat |
| Session, task and approval | The selected host owns process lifetime. The integration owns the run and each outstanding request. SESSION enforces local writer exclusivity | An observation has an epoch and time. On disconnect mark it stale. Only a current authorized response can restore decision controls |
| Setup outcome | SETUP owns consent for one proposed step. The target owns the resulting installation, file or account state | Inspect a previously interrupted step before offering a new action. Restoring a checkpoint grants no consent |
| Chat response and persistence | CHAT owns response progress. STORE reports the confirmed version at the selected destination | A history failure cannot repeat inference. A saved draft, partial message or rounded progress indicator cannot complete a model test |
| Managed membership and sharing | POLICY on the owner's VPS owns grants, expiry and revocation. INVITE exchanges one invitation for a specific identity | The client caches a view only. Recheck access at the operation boundary. A host administrator may have access outside Mythen |
| Alerts | The tool owns event truth. NOTIFY owns delivery attempts. The user confirms receipt of a pairing test | Delivery never changes tool state. Revoke the server route separately from Android permission |

## 5. Proposed data model

```mermaid
erDiagram
  PROFILE ||--o{ SESSION : connects
  PROFILE }o--o{ WORKSPACE : addresses
  WORKSPACE ||--o{ MEMBERSHIP : includes
  MEMBERSHIP ||--o{ SESSION : owns
  SESSION ||--o{ ACTION : awaits
  SESSION ||--o{ ATTEMPT : submits
  MEMBERSHIP ||--o{ CONVERSATION : authors
  CONVERSATION ||--o{ MESSAGE : contains
  MEMBERSHIP ||--o{ RETENTION : configures
  MEMBERSHIP ||--o{ ALERT_ROUTE : enables
  CONVERSATION ||--o{ SHARE : grants
  MEMBERSHIP ||--o{ SHARE : receives
  WORKSPACE ||--o{ ROUTE : exposes
  ROUTE ||--o{ SESSION : selects
```

| Entity | Key fields | Authority and lifetime |
| --- | --- | --- |
| Profile | profileId, host, port, pin, account, keyRef | Device. Remove locally after confirmation. Distinguish from server revocation |
| Workspace, membership | workspaceId, principalId, policyVersion, expiry | Owner VPS for managed access. Personal sessions use a local owner identity |
| Route | routeId, revision, executionTarget, origin, model, credentialRef, capabilities | Scoped to host and principal. Recheck when destination changes |
| Session | sessionId, remoteId, hostEpoch, controllerEpoch, lifetimeMode, lastObservedAt | Local reference and remote process. A reboot invalidates process bindings |
| Action | actionId, sessionId, controllerEpoch, intentRevision, expiry, outcome | Issuing integration. Confirm only while still valid |
| Attempt | requestId, sessionId, operation, targetRevision, deliveryState | Bounded operation metadata. Preserve uncertainty across reconnect where permitted. Never queue payloads for replay |
| Conversation | workspaceId, authorId, conversationId, historyMode, revision | [DEC-008](../decisions/DEC-008-chat-history.md) governs persistence. Temporary identifiers exist only in memory |
| Message | conversationId, messageId, role, state, text, recordedAt | Selected history store only. Distinguish complete and interrupted responses. Text never supplies role or routing authority |
| Retention | workspaceId, authorId, storeId, revision, ageLimit, byteLimit, consentMode | Per personal store. A rule update invalidates older cleanup plans |
| Alert route | routeId, principalId, hostId, recipientRef, revision, events, status | VPS delivery state. Separate from model routes. The token remains outside the record |
| Share | authorId, recipientId, selection, expiry | [UNDECIDED] Consider a separate read-only snapshot only after an explicit preview and grant |

The diagram shows logical relationships for connected sessions. A profile is a local view of remote resources. Multiple devices can address the same workspace. Deleting a local profile never cascades into a remote delete. A personal owner supplies the membership context without a membership service. An unbound imported conversation retains its original provenance and grants no live access. For a plain Terminal the route names the selected shell. No model or API key is required.

Keep terminal history, provider history and Mythen Chat storage separate. Validate all foreign keys in the same workspace and member scope. A fresh install must establish a new trust relationship before accessing any remote history. Each message ID is unique within its conversation. A duplicate with different content is a conflict. Use UTC for displayable timestamps and scoped revisions for ordering. Clock readings and display names are insufficient for identity or freshness.

### 5.1 Chat storage and recovery

The Chat adapter routes a request to the selected model. STORE decides where Mythen keeps its own record. These operations can fail independently. A completed response with a failed save must remain distinguishable from a failed model request.

| Mode | Proposed storage path | Check after device loss |
| --- | --- | --- |
| VPS, default | Use an account-scoped store through verified SSH with the capabilities in section 5.4. Managed workspaces use a server-authorized operation | Require a verified host and authenticated author. Fetch only retained records within the current workspace |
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

### 5.4 Storage choices and concurrent writes

| Context | First candidate | Alternative and verification |
| --- | --- | --- |
| Android | App-private transactional database. Evaluate [Room migrations](https://developer.android.com/training/data-storage/room/migrating-db-versions) if Kotlin is used | Use a maintained SQLite binding for another stack. Check protected storage, backup exclusions and recovery independently of the query library |
| Personal VPS without a daemon | A compatible user-approved, one-shot database client over SSH operates on an account-private local database. Evaluate [SQLite transactions](https://sqlite.org/atomiccommit.html) with fixed operations and bound inputs | A permitted [SFTP subsystem](https://man.openbsd.org/sftp) can support private file access. Treat it as read-only for history unless the adapter proves safe concurrent changes. Do not transfer an open database file and overwrite it from the phone |
| Personal VPS with helper | A versioned account-scoped service may provide the same read, append and cleanup operations | Reuse the same store only with compatible schemas and locking. Do not migrate or create a second history silently |
| Shared workspace, later | A VPS service authorizes every read, append, share and removal under the effective member identity | Direct access to another member's files bypasses policy. Require separate OS isolation and exclude services that cannot enforce it |

**Without the helper.** Check for an existing approved client capable of transactions and safe parameter binding. A reviewed short-lived client may run for one request and exit. Show its source, version, dependencies and effects before setup. Never require a resident process for personal Chat. If no safe writer exists, leave the VPS as the selected preference with a clear unavailable state. Offer setup or explicit device-only or temporary selection for a new conversation before sending. The no-helper release trial requires a functioning VPS store as well as the refusal case.

**Concrete trial.** On a prepared host, evaluate an existing Python 3 runtime with [sqlite3](https://docs.python.org/3/library/sqlite3.html) for a reviewed, single-operation writer. Use a fixed invocation without a PTY, an account-private directory, bound database values and a bounded data stream separate from executable code. Test module absence, denied directory access, two simultaneous [transactions](https://sqlite.org/lang_transaction.html), lock contention and loss of the SSH connection just after commit. Do not install a runtime or change directory permissions automatically.

**Write contract.** Supply a scoped conversation ID, expected revision and message ID. In one target transaction verify access, prior message and revision. A matching existing message confirms the original write. A mismatched revision or content returns a conflict without overwriting. Otherwise insert once, advance the revision and acknowledge after commit. On a lost reply read by scoped ID before retrying a missing write. Never reissue the provider request. If state cannot be read, display an unresolved save.

**Cleanup.** Use the same transaction boundary to recheck policy revision, record version, activity and current authority for each deletion. A disconnected preview is advisory. [UNDECIDED] Multi-device activity and unsaved edits need a reliable signal across clients. Prevent automated removal wherever the store cannot establish eligibility. Test two clients editing the same conversation and a revoked cleanup rule between removals.

### 5.5 Credential lifetimes

1. Treat the independently verified SSH host pin, the device's SSH client key and the user's provider credential as different objects. Prefer a separate client key per device. Validate a supported public-key enrollment through an existing trusted path. Never send a private SSH key to the host.
2. Evaluate [Android Keystore](https://developer.android.com/privacy-and-security/keystore) for signing or wrapping supported key material. Test each actual library and algorithm. Distinguish a non-exportable generated key from imported material or a decrypted key in process memory. If a client requires unsupported access, block that mode and explain the limitation. Never downgrade to plaintext storage.
3. Hold a login password or import passphrase only for the immediate operation. No history, general clipboard automation, logs or backups. Reacquire authorization after a protected-key operation expires. Unlocking cannot resume an approval.
4. The provider CLI owns its login on the selected account. Prefer a protected provider-specific credential reference on the VPS for API use. Enter a new key via a dedicated masked path to a verified destination only after consent. Never persist it in profile data, command arguments or shell history. An operator with access to the same remote account may be able to read that account's credentials. Isolate managed services before offering member access.

## 6. Integration contracts

The following logical messages illustrate a structured integration. They are synthetic and define no public HTTP endpoint. The server derives identity from the authenticated connection. Never place a secret in the envelope.

```json
{"kind":"approval.respond","version":1,"sessionId":"s7","hostEpoch":"h3","controllerEpoch":4,"actionId":"a9","intentRevision":2,"choice":"deny","requestId":"q8"}
```

```json
{"kind":"approval.result","version":1,"requestId":"q8","sessionId":"s7","hostEpoch":"h3","controllerEpoch":4,"actionId":"a9","intentRevision":2,"result":"rejected","reason":"stale_action","refresh":true}
```

A capable receiver atomically checks identity, current policy, expiry, session generation and the exact pending action. Record an outcome once per request ID and reject a reused ID with a different payload. A duplicate delivery must never perform a second action. Raw SSH bytes have no such contract. Report delivery as unknown after an ambiguous write.

| Route | Proposed adapter | Failure boundary |
| --- | --- | --- |
| Terminal | SSH PTY, terminal size and byte stream | A surviving shell is not proof of agent success |
| Agent | Only an officially supported structured interface for the installed version | If structured events or approvals are unavailable, leave any existing run untouched. Offer a separate Terminal where allowed |
| Hosted Chat | User-configured client on the VPS with provider-specific request mapping | Do not reuse a CLI login as a general API key |
| Custom Chat | Text-only OpenAI-compatible adapter first | Validate destination, protocol and response shape before enabling streaming |
| Self-hosted | Installed Ollama service reached locally from the VPS | Verify model identity and processing location. Do not expose the model port publicly |

Without a persistent helper, propose a supported existing CLI or API client on the VPS. Pass structured data over a separate SSH channel with fixed process arguments and bounded standard input. Probe prerequisites first. Avoid shell interpolation of the prompt. If the route cannot be tested safely, disable that capability and explain the missing prerequisite. See [provider recipes](../research/providers.md).

### 6.1 Connection, consent and capability discovery

1. Select the profile and permitted network path. Record connection generation, address, port and account. Resolve the intended target without forwarding secrets. Distinguish DNS failure, timeout, refused connection, host mismatch, failed authentication and an unavailable subsystem.
2. Compare the full [SSH server identity](https://www.rfc-editor.org/rfc/rfc4251.html) against the saved trust binding or a user-verified independent fingerprint before sending authentication material. Unknown or changed identity blocks authentication. Permit explicit replacement only after verification. Start a fresh connection. Host trust never authorizes a finished setup action to run again.
3. Authenticate with the selected key or a transient password. Scope each transport to a verified identity and account. Bind every channel to a fresh channel instance. Never reuse an old channel number as proof of ownership.
4. Under [DEC-003](../decisions/DEC-003-setup.md), preview every live setup probe or change with destination, account, operation, arguments with secrets hidden, expected effect, privilege, cost and recovery. Match consent to the exact action revision, principal, connection and expiry. Reconcile interrupted steps. Practice uses simulated results only.
5. Record host, OS, architecture, permissions, tool and adapter versions and supported operations. Use a positive capability list. Unknown, stale or contradictory results disable only dependent operations. Refresh after changes to the account, installation, endpoint or policy. A running task is never restarted by a probe.

### 6.2 Provider capability matrix

The matrix gives **interfaces to evaluate**. For each route test sign-in, text, streaming, tool events, decisions, cancellation and live reattachment independently. A provider's documented interface is evidence for a candidate. The actual integration remains [NEEDS VERIFICATION]. User-supplied software runs on the selected VPS.

| Route and access | Candidate for text or events | Decision authority | Cancellation and recovery to verify |
| --- | --- | --- | --- |
| Codex CLI with its [supported user login](https://developers.openai.com/codex/auth/) | Use [Codex App Server](https://developers.openai.com/codex/app-server/) over standard input and output for a new managed run. Evaluate first for Agent because it exposes structured events and requests without a public listener | Bind pending requests to the exact server instance, thread and turn. Accept only capabilities advertised and tested for this version | Test interruption against a live turn. Loading a thread by ID does not prove that the server still owns the original request |
| Claude Code in Terminal, separate [programmatic integration](https://code.claude.com/docs/en/headless) for Agent | Use the unmodified CLI interactively. Evaluate a user-configured SDK adapter in its own execution context for managed work | Evaluate an [SDK approval callback](https://platform.claude.com/docs/en/agent-sdk/user-input) for a new request. A raw shell or text stream cannot satisfy it | Test callback expiry, explicit cancellation and disconnect. Resuming conversation history does not reattach a live callback |
| Antigravity CLI with [official sign-in](https://antigravity.google/docs/install/?tab=cli) | Evaluate [Antigravity ACP](https://antigravity.google/docs/ide/extensions/acp/) over standard input and output. Check initialization, scoped working directory, content, changes and tool events | Bind each supported permission request to the ACP session and request ID | Test a cancelled turn and loss of the ACP process. Opening a saved conversation cannot restore permission authority |
| OpenAI, Anthropic and Gemini Chat | Use each preset's own API authorization and parser in PRD section 8.2. Require a complete text result. Enable streaming only after fragment and finish tests | No tools, command execution or approvals. Ignore unsolicited executable content as instructions | Test each route separately. A closed stream cannot establish server cancellation. No automatic reattachment or resend |
| Custom compatible Chat | Start with a tested text-only Chat Completions shape. Check final HTTPS origin, certificate, model and explicit credential binding. Reject unapproved redirects | No tools. Compatibility claims cannot grant extra capabilities | Check interrupted output, wrong response shape, changed destination and unknown termination independently |
| Self-hosted Ollama Chat | Use a local runtime on the chosen host. Test model presence, capacity, actual local execution and complete reply per PRD section 8.4 | No tools. Installation and service changes each require separate consent | Verify the exact runtime and model after reconnect. No remote fallback. Do not stop the entire service to cancel one reply |

Use the [provider guide](../research/providers.md) for setup branches. Keep the original CLI login separate from any third-party integration. In particular, follow [Anthropic's integration conditions](https://code.claude.com/docs/en/legal-and-compliance) for the published binary and programmatic access. Do not offer Claude.ai sign-in inside Mythen or forward an individual's subscription credentials through an SDK. Check the account, organizational restrictions and permitted use for each adapter. Unsupported paths remain unavailable.

**Autonomy.** Advertise a setting only when the tool can enforce the behavior in PRD section 8.3. Intersect requested autonomy with the account, agent sandbox, effective policy and operation scope. A provider's matching label alone is insufficient. Show the effective result. If enforcement changes mid-run, block new managed decisions and refresh. An unanswered request cannot become approved through a settings change.

### 6.3 Message identity and failure handling

The version 1 examples use an internal adapter contract. Translate to each tool's documented protocol. Never send Mythen envelopes to an arbitrary CLI. Structured data travels on a dedicated non-PTY channel with separate diagnostics. Only fixed reviewed commands may start an adapter. Parse provider bytes as data, with limits on size, nesting and pending messages. Terminal bytes never enter a decision parser.

```json
{"kind":"capabilities","version":1,"routeId":"r4","revision":3,"sessionId":"s7","hostEpoch":"h3","controllerEpoch":4,"operations":["observe","respond"],"resumeLive":false}
```

```json
{"kind":"approval.pending","version":1,"sessionId":"s7","hostEpoch":"h3","controllerEpoch":4,"seq":18,"actionId":"a9","intentRevision":2,"operation":"project.edit","resource":"sample.txt","expiresAt":"2030-01-01T00:01:00Z"}
```

```json
{"kind":"approval.result","version":1,"requestId":"q8","sessionId":"s7","hostEpoch":"h3","controllerEpoch":4,"actionId":"a9","intentRevision":2,"result":"recorded","choice":"deny","refresh":false}
```

The recorded denial and earlier stale response are mutually exclusive outcomes of separate trials. The pending example abbreviates the proposed change. Before any decision fetch the full authoritative operation, target and effects for that exact revision. If unavailable, disable approval. An accepted decision acknowledges the choice only. Wait for a distinct observed task outcome.

| Condition | Expected adapter response | Client action |
| --- | --- | --- |
| Unknown major version, missing identity, malformed or oversized frame | Reject the affected message without execution | Invalidate the affected capability. Display a safe reason. Keep other hosts independent |
| Old connection or controller generation | Discard obsolete observations and reject stale actions | Restore a read-only view and refresh through the current channel |
| Duplicate or missing sequence | Suppress a proven duplicate. Pause decisions on a gap | Fetch an authoritative snapshot when supported. A local receive counter cannot establish continuity after reconnect |
| Same request ID and identical intent | Return the known result only when the receiver has a reliable record. Reject a different intent under the same ID | Do not submit a second action to find out whether the first succeeded |
| Approval expired or authority revoked | Reject the decision and invalidate pending controls | Show the current request only after the host rechecks authority |
| Timeout after dispatch, partial stream or unsupported cancel | Preserve the last verified state and mark unresolved delivery | Inspect the original operation where possible. A new attempt requires a new explicit choice and possible charge warning |

For a provider without a replay ledger, make at most one dispatch per observed request. Disable the control immediately. If correlation is lost, leave delivery unknown. Do not manufacture a successful outcome or claim exactly-once processing. Publish a supported integration only after denial, approval, duplicate and disconnect cases pass.

### 6.4 Chat response versus storage

```mermaid
sequenceDiagram
  participant U as User
  participant C as Chat on Android
  participant V as Client on selected VPS
  participant M as Authorized model
  participant S as Chosen history store
  U->>C: Authorize a test on the displayed route
  C->>V: One bounded request over verified SSH
  V->>M: One model request
  M-->>V: Text and status or partial output
  V-->>C: Route-bound result
  alt Completed and matched
    C-->>U: Show answer
    opt Saved history enabled
      C->>S: Append by scoped message ID and revision
      alt Commit confirmed
        S-->>C: Saved version
      else Acknowledgment missing
        C->>S: Inspect that message ID
        C-->>U: Show save state independently
      end
    end
  else Uncertain or failed
    C-->>U: Keep test unverified and disclose possible use
  end
```

Here the history store may be local or on the selected VPS. For temporary Chat it is never contacted. Update the visible save state only from a confirmed observation. A save retry goes exclusively to STORE. Compare model request counts and stored message IDs independently. For an unstructured CLI the user may confirm seeing a reply manually. That action does not verify an API route.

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

### 7.3 Independent state and ownership

| State | Normal transition | Failure transition and return condition |
| --- | --- | --- |
| Link | Offline → connecting → trusted → authenticated | Any mismatch blocks authentication. A broken connection invalidates its channels. A reconnect gets a fresh generation |
| Process | Starting → observed live → confirmed ended | Link loss yields unknown. A verified surviving instance restores live state. Reboot invalidates the old binding |
| Task | Running → waiting for input → running → observed result | A stale event cannot finish a task. Require current evidence for completion, failure or cancellation |
| Send | Draft → bound to destination → dispatched → acknowledged where supported | Loss after dispatch yields unknown. A transport write alone cannot establish execution. No transition from unknown to automatic resend |
| Controller | Read-only → verified writer → relinquished | Freeze both sides during a handoff. Require an authoritative new generation before enabling one writer. On ambiguity keep both read-only |

**Cross-host trial.** In [PRD section 8.3](PRD.md), A owns the pending request and B owns the typed marker. Reconnect B first. Even if B returns a result, A stays stale. Reconnect A once with an expired request and once after reboot with a reused display name. Expect zero approval dispatches in both trials. In a separate run activate the verified original controller and deny exactly once. Keep the unrelated Terminal on A independent.

**Controller scope.** [DEC-004](../decisions/DEC-004-sessions.md) covers writers through Mythen. Reserve the controller in SESSION before opening input. Serialize sends per session and recheck generation at dispatch. A raw shell, a second SSH client or another process under the same OS account may still edit files. A multiplexer alone cannot arbitrate other clients. Withhold managed handoff or writable reattachment when exclusive ownership cannot be established. Never force-detach another user to recover control.

## 8. Infrastructure and deployment

1. Develop on Windows with local fixtures. Use disposable hosts on an existing machine for integration where practical.
2. Test an Android build on a physical phone. Use isolated secrets and record OS, ABI, versions and permission state.
3. Test the helper as an opt-in component. Preview installation, version, privileges, data directory and removal. Validate before activation and retain a recovery path on failure.
4. For shared operation, isolate execution identities and keep the policy service outside member-controlled processes. Reject restricted Terminal access if the OS cannot enforce its boundaries.
5. Distribute only reviewed artifacts. Users manage operational hosts, accounts and backups. No centrally hosted staging or production service is required.

### 8.1 Proposed compatibility matrix

These are [UNTESTED] trial targets. Pin exact images, patches and executable versions in the trial record. Check the user-provided host after consent. A distribution name alone never enables a guide.

| Target | First trial | Follow-up and rejection criteria |
| --- | --- | --- |
| Android on the available phone | Record Android API level, ABI, OEM power settings, input method and available memory. Try lock, background, rotation, reconnect and process death | Compare another API level in a local emulator if available. [UNDECIDED] Set minimum OS after checking toolchains, secure storage, notification permission and accessibility on the target range |
| [Ubuntu LTS](https://ubuntu.com/about/release-cycle) | 24.04 and 26.04 server images on amd64 with unprivileged key access | Repeat on arm64 when available. Record OS release, SSH policy and per-tool binary support separately |
| [Debian Stable](https://www.debian.org/releases/stable/) | Debian 13 on amd64 with ordinary SSH, first with key login and then a dedicated password fixture | Repeat on arm64. Check package availability, shell, file subsystem and logout policy. Recheck which release is stable before publishing a guide |
| Other Linux or unidentified image | Manual SSH and explicit diagnostics | No inferred package instructions, OS changes or public port exposure |
| Restricted profile | Separate denied shell, disabled file subsystem, no package rights and blocked provider egress | Disable only dependent functions. Never infer administrator privileges from a successful login |

For each image record CPU architecture and available cores, memory including peak concurrent use, free and transient disk space, runtime requirements and network access. Test a shell-only case, API client, two simultaneous tools and a local model separately. Check artifact size, required working memory, download staging, runtime overhead and applicable quotas before proposing an install. If a safe fit cannot be established, explain the missing evidence and offer another route. Do not guess one universal VPS size.

### 8.2 Optional service and collaboration lifecycle

1. **Inspect.** Keep personal SSH available with no helper. If the user requests a feature requiring a host component, show why, what remains possible without it, source, version, privileges, files, network access and removal steps. Verify the selected artifact and compatibility before activation.
2. **Install or upgrade.** Obtain separate consent for each step. Stage under an isolated account where appropriate. Check protocol version, storage schema and a harmless health operation before switching. Preserve the previous compatible package and a recoverable snapshot. Block an incompatible upgrade with active sessions.
3. **Recover or remove.** On failure preserve existing data and show the observed version. Revert only with a compatible schema and approved recovery plan. Before removal show affected tasks, senders and grants. Never delete history or stop work as an incidental effect. Retire remote credentials separately.
4. **Later collaboration.** Following [DEC-005](../decisions/DEC-005-workspaces.md), an owner issues a scoped, expiring invitation through their own VPS. Redeem once after host verification and distinct member authentication. Enforce access, quotas and service authorization outside member-controlled processes. Deny shell access if it bypasses policy. Revoke active channels and queued operations on policy change. Recheck each access to a shared selection. A shared profile must never distribute a personal CLI login or provider key.

## 9. Observability

Track event type, opaque correlation ID, component, result class, latency and a coarse timestamp locally. Exclude prompts, credentials, bot URLs, host addresses, private paths, raw payloads and terminal output. Keep a bounded diagnostic buffer separate from history and offer an explicit redacted export preview. No remote telemetry is required. Measure selection latency, queue depth, truncated output, stale decisions rejected, unknown sends, failed saves and delivery outcomes independently. [UNDECIDED] Set diagnostic size and retention after security review.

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

1. Bind a single-use, expiring challenge to the host and principal. Reject a group, mismatched sender or replay. Preview the matched private recipient and test text. Send one approved test and require receipt confirmation in Mythen plus explicit event selection before enabling the route. Bind the route to a configuration revision. Keep the token on the selected VPS. Allow outbound requests only to the documented Telegram Bot API destination.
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

### 10.3 Recovery, migration and capacity limits

| Failure | Recovery and validation |
| --- | --- |
| Slow consumer or host flood | Bound per-session queues independently. Coalesce redundant size updates and shed old rendered scrollback with notice. Never silently drop input or decisions. Pause new submissions before saturation. Refresh task state after an event gap |
| Lost phone | From independent access revoke the old device key, active sessions, network grants and exposed provider tokens. Enroll fresh credentials. Restore only selected data and verify that the old device cannot act |
| VPS restored from snapshot | Verify host identity independently. Revalidate grants, invalidated credentials and any cleanup or delivery policy before reuse. Treat old controllers as stale. Verify history integrity separately from live processes |
| Schema upgrade | Inventory versions and available space. Create a consistent protected snapshot, migrate a staged copy, check row counts, ownership, message identity and access boundaries. Switch atomically only after validation. On failure retain the original store. Block unsupported downgrades and never auto-reset |
| Unknown or unavailable backup | Preserve existing data. A lost backup passphrase or absent device-only copy may make recovery impossible. Show the newest recoverable record and let the owner choose the source |

**Library comparison [NEEDS VERIFICATION].** Evaluate a maintained implementation of the [age file format](https://github.com/FiloSottile/age) with portable passphrase unlocking against a maintained [libsodium streaming adapter](https://doc.libsodium.org/secret-key_cryptography/secretstream) with a reviewed container and supported key management. Prefer a complete interoperable format where feasible. Compare Android and later Windows bindings, licensing, memory limits, authenticated end-of-file, failed unlock, interrupted restore and cross-version fixtures. No custom cryptographic primitives. An [SQLite consistent snapshot](https://sqlite.org/backup.html) can assist migration recovery. It must not replace a selective user export.

Measure recovery time from authorized recovery start to usable verified data. Measure loss from the newest confirmed write to the last recoverable record. Report separately per store and per incident. [UNDECIDED] No universal recovery-time, data-loss or uptime objective applies to independently operated hosts.

## 11. Test strategy

Start with routing, permission and reducer tests. Add provider contracts with corrupt, interrupted, expired and duplicate events. Replay SSH, lifecycle and network faults on disposable hosts. Finally run both locales on physical hardware. Cover every branch of consent and controller ownership, including denial. Use the [matrix](../traceability.md) for scenario ownership.

| Layer, from most to fewest cases | Minimum coverage before claiming the corresponding behavior |
| --- | --- |
| Unit | Every allowed and denied consent, route, policy, controller, history-mode and retention branch. Include four limit combinations and stale state after a generation change |
| Adapter contract | Every advertised operation on each supported version. Exercise success, refusal, malformed or missing data, duplicate, cancellation, interruption and unsupported operations. Test the synthetic examples in section 6 as different trials |
| Integration | Two hosts and three sessions with duplicate names. Include a helper-free run, failed upgrade, host replacement, a conflicting write, a full disk, one interrupted save and all seven backup selections |
| Physical phone | Both languages, all three session layouts, keyboard and paste, 200 percent text, TalkBack, lock, process death, recovery, permission denial and fresh versus stale notifications |
| Live external checks | Separately authorized account and destination per route. Verify a complete reply, real tool decision and recipient receipt independently. Record unavailable resources as untested. Routine development uses no paid service |

For each shortlisted stack follow PRD section 7.1. Use the same warmed 1 MiB fixture, 100 selections, 20 interrupted sends or decisions, ten expired setup steps, a 60-second outage on A with ten commands on B and a 30-minute endurance run. Record all samples and compare the proposed p95 target of 200 ms. Repeat trials from a clean fixture and report the distribution, observed memory peak and battery measurement method. Use [Android profiling](https://developer.android.com/studio/profile) where available. Never count a dropped selection as a fast success.

Record candidate, exact versions, test data revision, device conditions, command, expected and actual result, failed cases, cost and evidence type in a [phase record](../implementation/README.md) only after authorization. Require the original personal suite again after enabling [shared workspaces](../research/workspaces.md). Any wrong destination, unauthorized action, stale approval or silent history disclosure blocks qualification.

### 11.1 Questions for the next reviews

| Review | Check against this draft | Evidence to request later |
| --- | --- | --- |
| [Security](SECURITY.md) | Identify the actual party enforcing each decision in sections 4 through 7. In particular, check SEC-002, SEC-004, SEC-008 and SEC-020 together at reconnect. Review sensitive data across the host, diagnostic, notification and backup paths | Changed host before login, forged or stale request with no effect, denied cross-account reads and private markers absent from exported data |
| [Design](DESIGN.md) | Walk UI-03 through UI-09 with two identical labels. Show the host, current controller, lifetime, model target and history location at the point each matters. Verify that Help, lock, Activity and notification flows keep drafts scoped | Indonesian and English walkthroughs with the keyboard open, scaled text and a screen reader. Include a stale alert, failed save and interrupted setup |
| [Engineering](GUIDELINES.md) | Compare candidate versions, no-cost build prerequisites, terminal component provenance, migration tests and rollback. Preserve one shared set of fixtures across stacks | Reproducible commands and comparable results only after an authorized trial |

**Open decisions.** Client stack, supported versions, persistent-control mechanisms, credential bindings, storage and archive libraries remain open. Engineering must evaluate them against sections 3 and 11 before recommending a final selection. Changes to an approved product outcome require the [change process](../change-requests/README.md).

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
| 0.8 | 2026-12-23 | Aligned the proposal with PRD 0.8. Compared client and host options, defined ownership, data and provider contracts, corrected Terminal fallback and specified failure, migration and qualification tests. |

## 14. References

- [Decision records](../decisions/README.md) and [security controls](SECURITY.md)
- [OpenSSH manual](https://man.openbsd.org/ssh) and [tmux manual](https://man.openbsd.org/tmux.1)
- [Android notification permissions](https://developer.android.com/guide/topics/ui/notifiers/notification-permission) and [SSH transport](https://www.rfc-editor.org/rfc/rfc4253.html)
- [Android process lifecycle](https://developer.android.com/guide/components/activities/process-lifecycle) and [connection research](../research/connections.md)

External references in this blueprint were consulted on 2026-12-23. Revalidate live documentation, licensing and actual installed versions before selecting dependencies or enabling a guide.
