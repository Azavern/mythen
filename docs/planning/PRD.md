# Mythen · Product requirements

| Version | Date | Status | Owner |
| --- | --- | --- | --- |
| 0.8 | 2026-12-23 | Approved at revision `e79d0f2` | Product owner |

## 1. Executive summary

A developer away from their desk can open an Android phone, identify the right server, inspect a running AI task and respond without disturbing another session. A first-time user can start with no server, practice for free, connect infrastructure they control and verify a real model reply. The first personal release ends at a stable repeatable workflow. Collaboration follows that evidence.

The application is free with voluntary donations. A user may separately pay for a VPS, connectivity, provider account or API use. A subscription for one tool does not establish permission to use a different service. See [DEC-001](../decisions/DEC-001-infrastructure.md) and [DEC-007](../decisions/DEC-007-access.md).

**How to use this baseline.** The [approved plan](../_meta/PLAN.md) covers 43 personal features, ten quality requirements and seven later features. Section 6 gives a primary check for each feature. Sections 5, 7 and 8 supply prerequisites, measurements and additional cases. The [matrix](../traceability.md) tracks delivery. All proposed cases are [UNTESTED].

## 2. Background and problem

A shell gives access to a CLI, yet a user also needs to know which task is waiting, who can approve it and whether an interrupted request ran. A chat client alone cannot recover a remote shell. Switching between tools on a phone increases the chance of sending the right command to the wrong host. The setup guide also needs to explain the difference between a remote machine, an agent program and a model provider.

[ASSUMPTION] The first audience includes developers using several tools and beginners configuring a VPS. Validate both with observed tasks. Compare completing the same task with a standard SSH terminal, the provider's own application and a manually managed remote session. Avoid claims of superiority until measured.

## 3. Goals and proposed indicators

Use consensual test sessions with synthetic projects. No central telemetry is required. Measure setup from a reachable VPS and record provisioning, sign-in and model download time separately.

| Outcome | Baseline | Proposed target and measurement |
| --- | --- | --- |
| Beginner obtains an answer | Unmeasured | At least 4 of 5 first-time testers reach a verified reply without staff intervention on an available test host. Count practice separately |
| Expert bypasses setup | Unmeasured | One skip action reaches an empty workspace without credentials |
| Correct delivery | Unmeasured | No duplicate or misdirected events in the NFR-001 and NFR-002 trials |
| Recovery is honest | Unmeasured | Each interrupted trial ends with a verified state or an explicit unresolved state |
| Permission safety in collaboration | Unmeasured | No cross-member content or unauthorized action in the later shared test suite |

**Measurement proposal [ASSUMPTION].** Record the selected route, elapsed time, last completed step, help requests and outcome for every participant. Start at the first live setup choice with a reachable host. Stop at the reply check in section 8.2, abandonment or a blocking error. Count blocked and abandoned attempts in the denominator. Report the first failing step even if the tester later recovers. Do not collect prompts, credentials or identifying addresses.

Use a separate walkthrough from zero for FR-004. A tester uses sample plan and cost information to explain what they would obtain and how they would recover access. Then provide an authorized test host. Report the procurement simulation separately from a live reply. An offline provider fixture can validate the guide, but cannot satisfy the live reply indicator.

## 4. People and scenarios

| Person | Situation | Observable outcome |
| --- | --- | --- |
| First-time operator | No server, key or provider yet | Practices safely, chooses a route, understands costs and gets an answer |
| Mobile developer | Two hosts, several CLI instances, unstable network | Returns to the correct waiting task without repeating a command |
| Workspace owner | Wants to offer one allowed model to a team | Configures services and limits without handing out a login |
| Invited member | Needs a private session on a shared VPS | Uses allowed services without another member's files or history |

A developer starts tests on host A, consults Chat on host B, then loses mobile coverage. On return, the developer can tell which observations are stale before responding to an approval on A. A healthy connection to B is insufficient evidence about A.

**Who can act.** A personal operator configures their own hosts and controls their sessions. In a later workspace the owner grants rights to individual members, subject to enforcement on the VPS. A member acts only within the effective grant. A conversation author chooses what to share. Owning the VPS may give an administrator access outside Mythen. Explain that limit before a member sends content. See [DEC-005](../decisions/DEC-005-workspaces.md).

## 5. Scope and exclusions

- **Personal Android.** Terminal is the default for personal use. Agent uses verified interfaces. Chat has no tools. Guided paths cover the first connection through the first answer. See [DEC-003](../decisions/DEC-003-setup.md) and [DEC-004](../decisions/DEC-004-sessions.md).
- **Chat history.** [DEC-008](../decisions/DEC-008-chat-history.md) defines the three storage choices. Device-only storage still sends the request through the selected VPS. Temporary mode does not erase independent provider, CLI or system records.
- **Personal retention.** [DEC-009](../decisions/DEC-009-personal-retention.md) covers independent time and storage limits for saved personal chats. Neither limit changes the scope of a share or the provider's retention policy.
- **Later scope.** Shared Android workspaces, Windows with remote and local targets and on-device Android inference follow [DEC-002](../decisions/DEC-002-rollout.md) and [DEC-005](../decisions/DEC-005-workspaces.md). iOS remains under review.
- **Excluded.** Mythen supplies no infrastructure, model, bundled agent, shared consumer login, hosted relay or billing service. It cannot guarantee a third-party service, preserve a terminated process or purchase resources for the user.
- **Notifications.** [DEC-013](../decisions/DEC-013-notifications.md) covers app notifications and optional guided Telegram. No external messaging account is needed for the personal workflow. Other external notification adapters are outside this baseline.
- **Candidate enhancements.** Other model runtimes and optional local history caches need separate review. The test workload is a minimum for evaluation, never a product cap.

### 5.1 Personal use without the optional helper

FR-006, FR-007, FR-008 and FR-010 require a reachable SSH service on a user-selected host, independent identity verification and an authorized account. Reachability can come from a direct route or a network the user manages. If blocked, identify the failed check, keep other hosts usable and offer console or network guidance. Never open a firewall rule, sign in to a different host or install a service as a side effect.

| Requested outcome | Minimum capability on the selected VPS | When the capability is absent |
| --- | --- | --- |
| Terminal | The account can start an interactive shell. A specific CLI also needs its own installation and sign-in | Explain a denied shell. If only the CLI is missing, keep the shell usable and offer a separate setup step |
| Agent | The chosen tool exposes a supported control channel for this account, project and run, including progress and decisions | Show missing capabilities. Offer a separate Terminal session where allowed. Leave any running task under its current controller |
| Chat | A supported request client can reach the chosen model with the required authorization and return text through the selected host | Identify the missing client, model, credential or destination. Let the user repair it or choose another route explicitly. Never switch to running a prompt on the phone |
| Save Chat on the VPS | The verified author can access private storage on this host | Explain the save failure and allow a safe save retry. Offer device-only or temporary storage for a new conversation without silently copying the current one |
| Return to running work | The particular Terminal or Agent route can reattach safely to the original live instance | Explain temporary mode before launch. Let the user choose it, cancel or inspect a separate setup proposal |
| Alerts while Mythen is closed | A verified event source and an authorized sender remain active on the VPS for optional Telegram | Keep Activity available on return. Explain that the phone may miss events while disconnected |

**Acceptance for FR-010.** With the helper declined throughout, exercise each available row on a prepared host. Start two terminals, observe an agent decision and receive a Chat reply. Repeat with each prerequisite missing in isolation. Only dependent operations become unavailable. Confirm zero helper installations, hidden service starts or requests to Mythen infrastructure. Test a plain SSH account with a shell alone as a separate case.

## 6. Functional requirements

MoSCoW priorities apply to the personal Android release. Each Must is a release requirement. For an optional service this means supporting both a working opt-in and a usable path after declining. “Won’t in personal release” identifies later work in section 10. Do not count an unsupported configuration as a successful test of a required path.

| ID | Priority | Requirement | Acceptance scenario |
| --- | --- | --- | --- |
| FR-001 | Must | Offer live setup, practice and skip before requesting credentials. | Given a fresh install, when the user selects setup, practice or skip, then only that path opens. Skip takes one action and opens an empty workspace. After dismissal or completion, relaunch opens the workspace without repeating the tutorial. |
| FR-002 | Must | Simulate real controls without touching a live environment. | Given a populated profile, when a user practices through a reply offline, then all actions use samples, the tutorial makes zero network requests and no real profile changes. |
| FR-003 | Must | Offer interactive replay from Help without resetting application state. | Given a running session, a draft and completed setup steps, when the user opens replay, selects a sample control and exits midway, then the user returns to the same screen with the original hosts, secrets, settings, draft, controller and progress. |
| FR-004 | Must | Guide a beginner from selecting a plan to a first verified reply. | Given no VPS, when a beginner reviews cost, capacity and recovery, obtains a server independently and follows the checks, then the guide identifies the host and route for a live answer. Returning with an existing server skips procurement. |
| FR-005 | Must | Offer guided setup on Ubuntu LTS and Debian Stable and manual SSH elsewhere. | Given one image from each family and another distribution, when the host is identified, then only verified recipes appear and a manual terminal remains available. |
| FR-006 | Must | Keep independent active connections to multiple user-supplied hosts. | Given hosts A and B with identical session labels, when A disconnects, then B continues streaming with its own credentials and settings. |
| FR-007 | Must | Verify the server identity before sending any sign-in material. | Given a saved host with a different identity, when the user reconnects, then authentication stops until independent verification and explicit replacement. |
| FR-008 | Must | Prefer generated or imported SSH keys and support interactive passwords. | Given two key-enabled test accounts, when the user generates and enrolls a key for one and imports an authorized key for the other, then each connects only with its assigned key. A fresh password login after restart asks again and no password is retained. |
| FR-009 | Must | Require a separate informed choice before each live setup action. | Given an approved installation and a pending configuration change, when the next step is declined, then configuration stays unchanged and no subsequent action runs. |
| FR-010 | Must | Keep personal SSH use available when the user declines the helper. | Given the prepared host in section 5.1, when the user declines the helper, then Terminal, supported Agent controls and Chat all work. Removing just the Agent interface leaves Terminal and Chat available. |
| FR-011 | Must | Open an interactive terminal by default for personal work with multiple independent instances. | Given two instances of the same CLI, when the user enters a unique marker into the first, then only that terminal receives the marker. |
| FR-012 | Must | Support special keys, selection, scrollback, resize and paste preview on a small screen. | Given an open keyboard, when the user sends Tab, Ctrl+C and an arrow, resizes, scrolls and selects earlier text, then the intended terminal receives the expected keys and size only. Rotating and cancelling a multiline paste sends no clipboard bytes. |
| FR-013 | Must | Let users select a grouped panel, quick tabs or a persistent list. | Given two active hosts and an approval, when the user cycles through all layouts, then selection, per-session input and the pending approval are preserved. |
| FR-014 | Must | Keep active input and approval authority with the original controller. | Given an agent awaiting approval, when another view opens the task, then it cannot send input or grant approval. Returning to the controller preserves the pending request. A transfer requires verified idle state and explicit integration support. |
| FR-015 | Must | Reconnect only to a verified surviving session without replaying input. | Given a network failure after submission, when the user reconnects, then an exact surviving session can resume and a missing session is reported without resending the command. |
| FR-016 | Must | Supervise supported external agents and display actual progress and requests. | Given a supported run in section 8.3, when a request arrives, then only its controller can answer and Mythen displays the observed result. If structured events are unavailable, offer Terminal without guessing approvals. |
| FR-017 | Must | Let the user choose an enforceable autonomy level within the active policy. | Given an agent set to automatic, when a forbidden action or setup step is proposed, then the forbidden action is blocked and setup still requires explicit consent. |
| FR-018 | Must | Send text through the selected host without granting tools. | Given a model response containing a request to run a command, when the response renders, then only text appears and no file or process changes. |
| FR-019 | Must | Guide supported Codex, Claude Code and Antigravity authentication paths. | Given each compatible CLI, when the user selects a documented login path, then the CLI manages its own login and Mythen never imports the credential into Chat. Perform a separate reply check per tool under section 8.2. A sign-in alone never marks a tool ready. |
| FR-020 | Must | Guide OpenAI, Anthropic, Gemini and Ollama Chat setup. | Given each preset in section 8.2, when the user authorizes one test, then a complete matching text answer verifies that route. A CLI login without required API credentials prompts for separate access and leaves the CLI session untouched. |
| FR-021 | Must | Support a user-defined OpenAI-compatible URL, model and optional credential. | Given a verified custom profile, when its address changes or redirects, then no existing credential follows the change. A separately authorized endpoint passes the same reply check as a preset. Failure preserves the working profile. |
| FR-022 | Must | Guide capacity checks, installation, model selection, download and verification on the VPS. | Given the two prepared VPS images in section 8.4, when the user follows each guide, then both return a verified local reply. On a host with insufficient space, no model download starts and the user can choose a smaller model or another route. |
| FR-023 | Must | Enable a configurable application lock by default. | Given the default lock and a pending approval, when the phone locks and reopens, then Mythen requires its own configured unlock. Changing a supported lock setting affects the next lock test and neither action approves the request. |
| FR-024 | Must | Support Indonesian and English across the interface and guidance. | Given an active shell with a draft, when the language changes, then labels and warnings change while commands, paths and output remain byte-identical. |
| FR-025 | Must | Show verified activity in Mythen and provide Android notifications when permitted without a paid messaging dependency. | Given a confirmed event, when Android permits an alert, then show a generic notification as in section 8.5. When permission is denied, Activity still shows observation time and refreshes from the original source without Telegram. |
| FR-026 | Must | Identify the execution host, model destination and possible external charges before a live test. | Given a hosted route, when the user cancels the test, then no paid request is made. |
| FR-027 | Must | Keep all Mythen features accessible without a donation. | Given a user who has never donated, when they configure an available feature, then no payment check or feature lock occurs. |
| FR-028 | Won’t in personal release | Let owners invite distinct members to a workspace on their own VPS. | Given an invitation already redeemed by one identity, when another identity tries to join with it, then no second membership is granted. |
| FR-029 | Won’t in personal release | Let owners configure modes, models, folders, usage limits and expiry per member. | Given a member whose terminal right was revoked, when a previously opened terminal submits input, then the server denies it and closes the affected channel. |
| FR-030 | Won’t in personal release | Isolate member sessions when using an authorized shared service. | Given two members using one model, when both submit unique test markers, then neither sees the other’s history, approvals or credentials. |
| FR-031 | Won’t in personal release | Hide each conversation from every other app identity unless its author shares it. | Given an owner viewing member usage, when they request an unshared transcript, then only allowed operational metadata is visible. |
| FR-032 | Won’t in personal release | Allow an author to share selected content with chosen recipients. | Given two recipients and one selected conversation, when the author chooses only the first recipient, then only that recipient gains the selected access. |
| FR-033 | Won’t in personal release | Offer a choice of VPS or execution on the Windows PC. | Given a locally installed CLI and no VPS, when a user selects This PC, then the tool runs locally and any external model route is disclosed. |
| FR-034 | Won’t in personal release | Support local Chat on a compatible phone in a later milestone. | Given a supported downloaded model with airplane mode on, when a user sends a local request, then the model answers without any remote request. |
| FR-035 | Must | Default new Chat history to the selected VPS and offer device-only or temporary storage. | Given a fresh VPS profile, when the user starts Chat, then the VPS is selected and both alternatives are available before the first message. |
| FR-036 | Must | Save Mythen conversation content only in the chosen location. | Given one unique message per mode, when the user ends the chats and restarts Mythen, then only the VPS message appears in the remote store, only the device message appears in the local store and neither store contains the temporary message. |
| FR-037 | Must | Restrict history retrieved by reconnecting to a VPS to retained conversations available to the verified identity. | Given three chats in different modes, when the same authorized user connects from a fresh phone without importing a backup, then only the retained VPS chat returns and no model request is repeated. |
| FR-038 | Must | Let users configure time and storage limits independently for saved personal Chat history. | Given a device or VPS history store, when the user saves and reopens each combination of the two switches, then all four configurations persist and changing one limit leaves the other unchanged. |
| FR-039 | Must | Evaluate only enabled limits against the applicable personal history. | Given a small old chat and a large recent chat, when each limit is tested alone, together and disabled, then time and size are evaluated independently, no conversation is counted twice and both disabled produce no cleanup candidates. |
| FR-040 | Must | Ask for confirmation before each personal history cleanup by default. | Given two eligible batches, when the user confirms the first and dismisses the second, then only the confirmed records are removed and confirmation remains the default. |
| FR-041 | Must | Let the user explicitly enable automatic personal cleanup and return to confirmation mode. | Given an enabled limit, when the user opts in, runs one eligible cleanup and switches back, then that cleanup needs no extra prompt and the next batch waits for confirmation. |
| FR-042 | Must | Create an encrypted personal backup of independently selected app settings, VPS profiles and device-only Chat history. | Given one unique marker per category, when each of the seven nonempty selections is exported and restored on a fresh device, then exactly the selected categories return and no unselected marker appears. |
| FR-043 | Must | Exclude credentials, trust grants and action approvals from backup and restore. | Given a connected profile with a pending approval, when the profile is restored, then it is disconnected, no stored authentication secret or grant returns and the user must verify the server and configure credentials before connecting. |
| FR-044 | Must | Restore only validated, selected backup content without silently overwriting existing data. | Given a populated phone, when the user cancels or supplies a damaged, incompatible or locked archive without valid authorization, then no existing profile, chat or preference changes and no network action runs. |
| FR-045 | Must | Default new Terminal and Agent sessions to persistent mode when supported by the selected host and tool. | Given a supported route and a running test task, when Android closes Mythen and the user reconnects, then the surviving original task is reachable with the same identity and exactly one execution. |
| FR-046 | Must | Allow temporary sessions and disclose when persistence is unavailable before starting work. | Given a capable host with a temporary selection or a route without verified persistence, when the user opens a session, then the launch screen shows the risk of disconnection and no installation or silent mode change occurs. |
| FR-047 | Must | Distinguish disconnecting the phone from ending the remote session. | Given a live persistent session, when the user disconnects, then no termination request is sent. When the user explicitly ends it, Mythen reports termination only after confirmation from the correct host. |
| FR-048 | Must | Offer an optional interactive guide that connects a user-owned Telegram bot to a verified private destination. | Given a new profile, when the user verifies a private recipient and confirms receipt of the approved test in Mythen, then the selected route can be enabled. Skipping or cancelling leaves routine Telegram delivery off. |
| FR-049 | Must | Send minimal Telegram alerts directly from the selected VPS for supported events when explicitly enabled. | Given a verified destination and a supported agent awaiting input, when Mythen is closed and the VPS receives the event, then the configured private chat receives a generic alert with no sensitive content or approval action. |
| FR-050 | Must | Let users disable Telegram delivery without interrupting sessions or app notifications. | Given pending and future alerts, when the user disables delivery and the VPS confirms the change, then no further dispatch starts, existing work continues and Activity remains available. |

### 6.1 Additional checks for data and permissions

Run these with synthetic data and inspect both the user-visible result and the affected stores or services. Each row extends the named primary scenarios. Checks for shared access belong to the collaboration milestone.

| Case | Requirements | Exercise and expected result |
| --- | --- | --- |
| Unavailable recovery path | FR-007, FR-008, FR-023, FR-043 | Revoke the lost phone's key and active access through a separate console. The old phone can no longer act. If the console is unavailable, show recovery guidance and keep the connection blocked. A restored profile cannot grant trust |
| Complete answer, failed save | FR-018, FR-035, FR-036, FR-037 | Interrupt the VPS write after a complete reply. Keep the save status distinct from generation. After inspecting the store, retry only a missing write. Expect one model call, one stored message per ID and no hidden device copy |
| Retention boundaries | FR-038, FR-039 | [ASSUMPTION] Use the last saved message time. At a 30-day limit a closed thread exactly 30 days old qualifies, a newer one does not. At exactly the size limit no extra deletion is proposed. Repeat with both limits using the [worked example](BLUEPRINT.md) in section 5.2 |
| Changed cleanup batch | FR-039, FR-040, FR-041 | Add a message after preview, switch accounts, withdraw automatic consent or lose the connection before removal in separate runs. No stale authorization deletes content. Refresh the preview before a new decision. Never select active work |
| Selective recovery | FR-042, FR-043, FR-044 | Restore just one category from a three-category archive onto a populated device. Preview a name collision. Preserve the existing item unless the user approves an explicit resolution. Check zero restored trust, automation, bot and approval grants. Reconnect separately for retained VPS history |
| Invitation and revocation | FR-028, FR-029, FR-030 | Invite two distinct members. Grant one only Chat and the other a scoped session. A denied direct request fails on the VPS even if a screen is bypassed. Revocation blocks the affected member's next operation without interrupting the other member |
| Selected sharing | FR-031, FR-032 | Choose one conversation and one recipient. Cancel the preview and observe no grant. After explicit sharing only the chosen content becomes available to that recipient. Check that the owner, a second member and unrelated sessions gain no new transcript access through Mythen |

See [DEC-010](../decisions/DEC-010-cleanup-consent.md) for cleanup, [DEC-011](../decisions/DEC-011-selective-backup.md) for portable data and [DEC-012](../decisions/DEC-012-session-persistence.md) for session lifetime. A backup may contain sensitive text the user included in a selected conversation. Warn before export and allow that category to be deselected.

## 7. Non-functional requirements

[ASSUMPTION] These numerical test conditions make the draft measurable. Calibrate on the reference phone before approving thresholds. Record device, OS, build, host, network and fixture version with every run. No third-party uptime or recovery guarantee is implied.

| ID | Priority | Requirement | Acceptance scenario |
| --- | --- | --- | --- |
| NFR-001 | Must | Deliver input only to its bound destination. | Given two hosts and three sessions, when 100 switches include duplicate display names, then zero misrouted events occur. |
| NFR-002 | Must | Preserve action identity through network loss. | Given 20 network interruptions at send and approval boundaries, when sessions resume, then zero duplicate sends and zero automatic approvals occur. |
| NFR-003 | Must | Keep the session picker responsive during output. | Given a warmed reference phone and a 1 MiB output fixture, when 100 local selections are sampled, then p95 tap-to-selected-label latency is at most 200 ms excluding network time. |
| NFR-004 | Must | Keep unaffected hosts usable. | Given two live hosts, when one is unavailable for 60 seconds, then the other accepts all 10 independent test commands. |
| NFR-005 | Must | Keep fixture credentials out of exported diagnostics. | Given three synthetic credentials with distinct random markers at both ends and in the middle, when all logs and error reports are exported, then zero complete values and zero individual markers appear. |
| NFR-006 | Must | Make critical controls reachable with a screen reader and scaled text. | Given 200 percent text and TalkBack, when a user navigates setup, reconnect and approval, then all 3 journeys finish without a clipped action or unlabeled control. |
| NFR-007 | Must | Localize all first-party release strings. | Given both locales, when the string catalog is checked, then zero required keys are missing and zero executable examples differ. |
| NFR-008 | Must | Keep routine development and notification verification free. | Given a clean test environment, when the offline test suite and notification simulation run, then zero billed calls and IDR 0 of required new spend occur. |
| NFR-009 | Must | Prevent setup steps from inheriting a previous approval. | Given a disconnected client and 10 pending steps, when it reconnects after a timeout, then zero additional steps execute without fresh consent. |
| NFR-010 | Must | Survive routine interruptions on the reference Android phone. | Given two hosts and three sessions in a 30 minute run, when the user rotates, locks, disconnects and returns with the app process alive, then there are zero crashes, lost confirmed profiles or silently discarded drafts. Test process death separately in section 7.1. |

### 7.1 Repeatable measurement conditions

The following workloads are [ASSUMPTION] until a reference device and host images are agreed. Incorrect routing, unauthorized access and duplicate actions are failures at any sample size.

1. **NFR-001 and NFR-004.** Use the three sessions in section 8.3. Give two sessions identical labels. Record an expected destination and a unique marker for every selection. Compare all receiving streams, including the unselected ones. In a separate run interrupt A alone for 60 seconds and count ten acknowledgments from B.
2. **NFR-002 and NFR-009.** For NFR-002 repeat five times at each boundary. Disconnect before dispatch, after a send but before acknowledgment, before an approval and after an approval but before its result. Compare received action IDs where available, raw terminal markers and observed effects. Record unknown delivery separately. A test cannot pass by dropping all requests. Verify the uninterrupted path first, then confirm a fresh action still works after recovery. Separately reconnect with ten expired setup previews and count any effects before renewed consent.
3. **NFR-003.** Start timing at the tap and stop at the first frame showing the selected session label. Feed the same 1 MiB output sample during each run. Sort all 100 elapsed times and use the 95th as p95. Count dropped selections as failures and report the slowest sample.
4. **NFR-005 through NFR-008.** Trigger login, provider and notification failures with different synthetic markers. Inspect diagnostics and locked previews. Exercise the three accessible journeys in both languages, then compare the release string keys and executable examples. Use only local fixtures for required development checks. Label external tests separately.
5. **NFR-010 and FR-045 through FR-047.** Repeat with Android terminating the process. Confirm saved profiles survive and reconnect only to a verified surviving task. Restore drafts only to their authorized context. Explain any volatile draft before use. A temporary Chat and its draft are lost with the process and must never be persisted to pass the endurance test. Reopen an ended session label on a replacement host and verify zero automatic attachments.

## 8. Primary user flow

1. Choose live setup, an offline simulation or skip. Exit any tutorial without deleting progress.
2. Choose an existing host or follow the VPS guide. Verify identity independently before authentication.
3. Select Terminal, Agent or Chat. Show the actual tool, machine, model route and likely costs.
4. Check prerequisites. Present each action, wait for consent and inspect its result. Stop on denial, failure or uncertainty.
5. Let the user complete the supported sign-in flow and approve the test request. Distinguish a user-confirmed CLI answer from a reply verified through a supported interface.
6. On interruption, verify the original identity and process before accepting fresh input. Offer a new session if the original ended.

```mermaid
flowchart TD
  A[First launch] --> B{User choice}
  B -->|Practice| C[Sample workspace]
  B -->|Skip| D[Workspace]
  B -->|Live| E[Choose or obtain VPS]
  C --> D
  D -->|Add host| E
  E --> F[Verify host and sign in]
  F --> G[Choose tool and model route]
  G --> H{Approve one action}
  H -->|No| I[Leave progress intact]
  H -->|Yes| J[Check result]
  J -->|Next step| H
  J -->|Failed or uncertain| K[Inspect outcome without resending]
  K -->|User chooses next step| H
  K -->|Leave| I
  J -->|Reply checked| D
```

### 8.1 Guided setup, skip and replay

Use the same visible controls in practice and live setup. Label practice throughout. For FR-001 through FR-005, FR-009, FR-024 and FR-027, exercise these branches in both languages. Use a fresh profile with no donation history. With the donation destination unreachable, confirm that the guide, all three personal modes and optional setup paths remain available. Identify any provider charge separately.

1. **Start without a server.** Explain how to compare CPU, memory, disk, network reachability, recurring cost and recovery console access for the intended tool. Direct the user to a provider of their choice. They manage any provisioning and payment there. On return accept the host, account and port, then compare the presented identity with an independent source before authentication.
2. **Use an existing server.** Let the user skip procurement. Check the selected account, OS, installed tools and available capacity with the user's consent. Show only applicable steps. Distinguish a failed connection, changed host identity, denied login and a usable manual terminal with no supported guide.
3. **Approve one step.** Preview the target, operation, expected effect, privilege, cost exposure and recovery option. An approved installation cannot authorize a later login, configuration change, download or model test. If the target, action or arguments change, invalidate approval. If the connection fails, inspect the outcome before offering a new action.
4. **Leave or replay.** Help opens an interactive sample and makes no use of saved credentials. A user can leave at any step. Returning to live setup requires an explicit choice and a fresh check of the target and completed steps. Opening the tutorial cannot reset a completed guide or replay an earlier approval.

### 8.2 What counts as an answer

For FR-004, FR-018 through FR-021 and FR-026, start each guided test with a short, harmless text request. Show the execution host, intended destination, model when known and possible charges. Cancel once and count zero inference requests. Approve a fresh test and correlate exactly one request with that route. Record the requested model separately from any model identifier the service reports. Never claim to have verified the underlying model from its prose.

**Terminal and CLI login.** Repeat for each supported Codex, Claude Code and Antigravity route in the [provider guide](../research/providers.md). Test a cancelled sign-in, a completed sign-in without a reply and a live text exchange. When only terminal output is available, let the operator confirm seeing the answer and label that confirmation as manual. It cannot establish structured Agent control or API access. Explain unavailable routes and keep the manual terminal accessible. Count manual confirmation separately from the verified reply indicator in section 3.

**Chat.** A verified test requires a complete response to the current request, usable nonempty assistant text, no reported failure or refusal and a normal end for the chosen interface. A known model mismatch fails the test. If an endpoint cannot report the serving model, show the requested model as unconfirmed. An alias mapping must be documented before accepting a different reported identifier. The following are example signals for controlled tests. Each one still requires the other checks.

| Route | Example of a normal finish | Counterexample that must leave setup unverified |
| --- | --- | --- |
| OpenAI | A [Responses stream](https://developers.openai.com/api/docs/guides/streaming-responses) reaches `response.completed` after usable text | A single text part ends and the connection closes before response completion |
| Anthropic | A [Messages reply](https://platform.claude.com/docs/en/build-with-claude/handling-stop-reasons) ends with `end_turn` and text | A token limit stops the reply or only a tool request is returned |
| Gemini | The selected [GenerateContent candidate](https://ai.google.dev/api/generate-content) contains text and ends with `STOP` | No usable candidate is returned or a safety restriction blocks the reply |
| Ollama | The chosen model returns text and the [Chat response](https://docs.ollama.com/api/chat) ends with `done` true and reason `stop` | A stream ends after a fragment or a different model answers |
| Custom endpoint | A separately tested [Chat Completions](https://developers.openai.com/api/reference/resources/chat/subresources/completions/methods/create) text response reports `finish_reason` of `stop` | A success status contains an error body, missing text, only tool calls or an unexpected redirect |

**Repeat per route.** Disconnect after the first fragment. Preserve any visible partial text as incomplete within the selected history policy. Show that the result is uncertain, keep the setup test unverified and perform zero automatic retries or changes of destination. Offer a new request only after warning of a possible second charge. For a custom profile, exercise both credential-free and authenticated test endpoints. Withhold saved credentials when the destination changes. Test streaming separately if offered.

The vendor references here and in section 8.4 were consulted on 2026-12-23. [NEEDS VERIFICATION] Recheck the actual provider, runtime, account and version before enabling a recipe. A compatible response format alone proves neither the operator's identity nor where inference ran.

### 8.3 Agent control, simultaneous sessions and recovery

Use host A with an Agent run and an independent Terminal. Open another Terminal on host B with the same display label as the first. Select persistent mode on verified routes and set a known initial file value in a disposable project on A. Apply FR-006, FR-011 through FR-017 and FR-045 through FR-047. Repeat the switching steps in each layout with an open keyboard and a pending paste preview. Confirm the preview never follows focus to another session.

| Step | What the tester does | What must be observable |
| --- | --- | --- |
| 1. Observe | Ask the supported agent to propose one edit requiring approval. Type a unique marker on B as A reports progress | Mythen shows the actual run and proposed change on A. B alone receives the marker. Progress and alerts never take keyboard focus |
| 2. Deny | Open a second view, then deny from the original controller | The second view cannot decide. One denial reaches the original request. The file is unchanged. Show a confirmed denial only after the integration reports it |
| 3. Allow | Request a new edit and approve once. Deliver the same event again | One authorized change is visible. The duplicate produces no additional decision or edit. Acknowledging the decision does not mark the entire task complete |
| 4. Interrupt | Leave a new request pending on A, send a command to B and cut connectivity before its result. Close the Android process | No stop, approval or resend occurs. On return require unlock, validate each host and session independently, then refresh the specific request. B may report unknown delivery even if A is healthy |
| 5. Reconnect | Repeat with a surviving run, then a rebooted A, a new controller and an expired request in separate trials | Only the verified surviving run under the original authority can receive a fresh decision. A label match or saved transcript cannot restore control. An unreachable host remains unknown until verified |
| 6. Conflict | Edit the same file independently before a managed change is applied | Preserve the newer contents. Isolate the work or stop the stale edit for review. If the tool lacks change protection, warn before concurrent work. Independent raw terminals cannot guarantee file isolation |

Repeat with a temporary session. Disclose its limits before launch, then disconnect without a stop request. On a separate persistent run, explicitly end the session. Distinguish a confirmed stop, an unconfirmed stop and child tasks that may still be running. Do not offer a blind retry.

For FR-017, exercise each offered autonomy setting on the same project. [ASSUMPTION] Test Strict with a requested write, Balanced with routine work and a protected change, and Automatic with an allowed task and a forbidden one. Show the effective limits before starting. Never offer a level that cannot be enforced. Increasing autonomy cannot decide a pending request, bypass a setup confirmation or expand another session's authority.

### 8.4 First model on a VPS

For FR-022, use two authorized hosts or clean test images. Both have sufficient measured resources for the selected model. Keep the Android phone connected to the selected VPS throughout the local inference check.

1. **Clean host.** Explain runtime and model terms, required storage, working memory, download size and service impact. Check fit before installation. Obtain separate approval for each applicable installation, service change, download and test. Verify each result before proceeding. Do not expose a public model endpoint.
2. **Existing installation.** Detect the compatible runtime and installed model. Confirm the selected instance, version and model. Reuse them with zero reinstalls, downloads or unexpected restarts. After reconnecting, verify a new answer only on request.
3. **Verify local processing.** Check [Ollama's local-only configuration](https://docs.ollama.com/faq) and explain any impact on existing users before proposing a change. In an isolated test environment with outbound inference unavailable, require a complete answer from the installed model and evidence of local execution on that VPS. A loopback address alone is insufficient. Stop the runtime and confirm that failure triggers zero requests to another provider.
4. **Insufficient capacity or interruption.** With inadequate space or memory, offer a smaller model or another explicit path without starting the download. After an interrupted transfer inspect what exists and recheck capacity. Require consent for further changes. Do not claim that a partial file is a usable model.

### 8.5 Notification paths

| Path | Trigger and expected result |
| --- | --- |
| Activity and Android · FR-025 | With permission and a live observer, emit one verified input request. Expect one generic notification, with no host, prompt, command, task name, credential or decision button. Resolve it independently. Opening the stale alert requires unlock and refresh, then shows no pending action. Repeat with permission denied. Expect no Android alert and the same refreshed Activity |
| Pairing · FR-048 | After explaining the external destination, guide the user to their own bot and a private chat. Bind a fresh challenge to this VPS and identity. Reject a group, wrong sender, expired challenge or replay. Show the matched recipient and exact generic test. Send only after separate approval. Delivery remains off until the user confirms receipt in Mythen and enables the chosen events |
| Delivery · FR-049 | Close the app with a verified VPS sender running. Emit a supported event. Check actual receipt in the chosen chat separately from server acceptance. A timeout remains uncertain. A stale or unsupported event sends nothing. A message cannot grant approval |
| Revocation · FR-050 | Disable delivery when offline. Display pending deactivation until the VPS confirms it. After confirmation no queued or new dispatch starts. Existing work continues. Previously delivered messages may remain in Telegram |

Repeat local tests with simulated events and a local receiver at zero cost. Mark real recipient pairing and closed-app delivery [UNTESTED] until separately observed with permission. See the [step-by-step notification guide](../research/connections.md).

## 9. Dependencies and risks

| ID | Dependency or failure | Response and evidence |
| --- | --- | --- |
| RISK-001 | Android suspends the app mid-send | Reconcile in NFR-002 and FR-015. Never infer completion from transport state |
| RISK-002 | A vendor changes its sign-in rules | Revalidate FR-019 and FR-020 and disable incompatible flows |
| RISK-003 | A VPS lacks capacity for a model | Test FR-022 before downloading and show the cost of alternatives |
| RISK-004 | Two agents edit the same project | Separate controllers, surface conflicts and exercise concurrent work in FR-014 |
| RISK-005 | Sharing leaks content or a paid entitlement | Deny unverified access and check FR-028 through FR-032 |
| RISK-006 | A user loses the only device key | Require a documented independent recovery path in FR-008 and FR-023 |
| RISK-007 | An integration requires paid infrastructure | Test NFR-008 and retain an offline development route |

## 10. Release milestones

1. **Personal Android.** Start with the interruption in section 8.3. Require evidence for all 43 personal features and ten quality requirements on the agreed test matrix before calling the release stable. Include a real supported Agent decision, the personal path without the helper, guided setup, each advertised provider route, data recovery, local Android notifications and optional Telegram. A simulation alone cannot qualify an integration. Record missing access or unverified variants explicitly.
2. **Collaboration.** After personal stability, upgrade populated personal profiles without sharing them. Verify FR-028 through FR-032 with an owner and two members on a user-managed VPS. Exercise revocation, quotas and selective sharing, then rerun the personal suite.
3. **Later platforms.** For FR-033 perform the same task on the Windows PC and on a VPS, checking destination and credentials independently. For FR-034 test a compatible phone with networking disabled. The relative order of these two targets, dates and iOS readiness remain open.

The [approved plan](../_meta/PLAN.md) governs document review. These milestones describe intended product outcomes. A release still requires evidence and owner authorization. A missing test resource never authorizes a purchase, account use or production change.

## 11. Glossary

| Term | Meaning in Mythen |
| --- | --- |
| VPS | A virtual private server supplied by a user or workspace owner |
| Host | The machine where a tool runs. The model can run elsewhere |
| Harness | The client that connects, routes input, presents state and supervises user-configured tools |
| Workspace | Projects, access policy and services scoped to an owner and host |
| Session | An identified interaction bound to a host, account, workspace, member and tool |
| Persistent session | A remote Terminal or Agent session that supports returning to the same surviving process after a client disconnect |
| Temporary session | A Terminal or Agent session without a promise of reattachment. This setting does not determine Chat storage or CLI logging |
| Controller | The sole authorized writer for a live session at a given time |
| Terminal | Raw interactive input and output for a shell or command-line interface (CLI) |
| Agent | A supervised tool with capabilities advertised by an integration |
| Chat | A conversation with a model without authority to run tools |
| Helper | An optional program installed on infrastructure supplied by the user |
| Provider | A third party serving a model or offering a tool, with its own rules and billing |
| Route | The selected execution host, account, tool or API, model destination and applicable permissions |
| Verified reply | A complete response correlated with an authorized test on the selected route, meeting section 8.2. It does not certify the answer's factual accuracy |
| Activity | The in-app record of observed events and their freshness. Opening an alert cannot approve an action |
| History location | Where Mythen retains a conversation. Independent of the host processing the prompt and the lifetime of a running tool |
| Principal | The authenticated person or account whose permissions apply to an operation |
| Controller transfer | A supported change of the sole writer at a verified idle point without pending input or decisions |

## 12. Open questions

The following items remain open after approval of the requirements. See the [discovery register](../_meta/DISCOVERY.md) for the wider list.

| Open item | Working proposal | Who resolves it and when |
| --- | --- | --- |
| KPI baselines and thresholds | [ASSUMPTION] Use the two audiences and proposed workloads in sections 3 and 7 to expose setup and routing failures | Product owner and engineering after a measured trial on the reference phone |
| Host compatibility and agent coverage | [NEEDS VERIFICATION] Start with Ubuntu LTS and Debian Stable. Determine supported versions, sign-in, agent control, reattachment and recovery separately | Architecture reviewer proposes a compatibility matrix. Engineering supplies evidence before any support claim |
| Personal defaults | [ASSUMPTION] Begin with both retention limits off, apply new history choices to future chats, and offer Balanced where enforced. These defaults avoid surprise deletion, movement and privilege changes | Owner reviews the effects during design and security reviews, before implementation |
| Shared services and data | [UNDECIDED] Check each provider's permission to share a service and define retention, export and revocation for shared copies | Owner and security reviewer before collaboration. A workspace alone grants no right to distribute an account |
| Distribution and support | [UNDECIDED] Confirm public markets, recovery expectations, reporting contact, store eligibility and any publication costs | Owner before public distribution |

## 13. Change History

| Version | Date | Change |
| --- | --- | --- |
| 0.1 | 2026-12-23 | Captured the interview, milestones, glossary and proposed acceptance cases. |
| 0.2 | 2026-12-23 | Added storage choices and replacement-device scenarios for Mythen Chat. |
| 0.3 | 2026-12-23 | Added independent time and storage limits and acceptance tests for all four configurations. |
| 0.4 | 2026-12-23 | Added per-batch confirmation and opt-in automatic cleanup under [DEC-010](../decisions/DEC-010-cleanup-consent.md). |
| 0.5 | 2026-12-23 | Added selective encrypted backup and restore under [DEC-011](../decisions/DEC-011-selective-backup.md). Distinguished local restore from VPS reconnection. |
| 0.6 | 2026-12-23 | Added [DEC-012](../decisions/DEC-012-session-persistence.md), temporary fallback and explicit disconnect and stop behavior. |
| 0.7 | 2026-12-23 | Added independent app notifications, guided Telegram setup, delivery and deactivation. |
| 0.8 | 2026-12-23 | Expanded the review cases for personal SSH, Agent control, provider replies, model installation and alerts. Specified quality measurements, interruption, history and milestone checks while retaining all 60 IDs and priorities. |

## 14. References

- [Decision records](../decisions/README.md) and [traceability](../traceability.md)
- [Provider and installation paths](../research/providers.md)
- [Host and session research](../research/connections.md)
- [Collaboration cases](../research/workspaces.md)
