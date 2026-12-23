# Mythen · Product requirements

| Version | Date | Status | Owner |
| --- | --- | --- | --- |
| 0.7 | 2026-12-23 | Draft for review | Product owner |

## 1. Executive summary

A developer away from their desk can open an Android phone, identify the right server, inspect a running AI task and respond without disturbing another session. A first-time user can start with no server, practice for free, connect infrastructure they control and verify a real model reply. The first personal release ends at a stable repeatable workflow. Collaboration follows that evidence.

The application is free with voluntary donations. A user may separately pay for a VPS, connectivity, provider account or API use. A subscription for one tool does not establish permission to use a different service. See [DEC-001](../decisions/DEC-001-infrastructure.md) and [DEC-007](../decisions/DEC-007-access.md).

## 2. Background and problem

A shell gives access to a CLI, yet a user also needs to know which task is waiting, who can approve it and whether an interrupted request ran. A chat client alone cannot recover a remote shell. Switching between tools on a phone increases the chance of sending the right command to the wrong host. The setup guide also needs to explain the difference between a remote machine, an agent program and a model provider.

[ASSUMPTION] The first audience includes developers using several tools and beginners configuring a VPS. Validate both with observed tasks. Compare completing the same task with a standard SSH terminal, the provider's own application and a manually managed remote session. Avoid claims of superiority until measured.

## 3. Goals and proposed indicators

Use consensual test sessions with synthetic projects. No central telemetry is required. Measure setup from a reachable VPS and record provisioning, sign-in and model download time separately.

| Outcome | Baseline | Proposed target and measurement |
| --- | --- | --- |
| Beginner obtains an answer | Unmeasured | At least 4 of 5 first-time testers reach a verified reply without staff intervention on an available test host |
| Expert bypasses setup | Unmeasured | One skip action reaches an empty workspace without credentials |
| Correct delivery | Unmeasured | No duplicate or misdirected events in the NFR-001 and NFR-002 trials |
| Recovery is honest | Unmeasured | Each interrupted trial ends with a verified state or an explicit unresolved state |
| Permission safety | Unmeasured | No cross-member content or unauthorized action in the shared test suite |

## 4. People and scenarios

| Person | Situation | Observable outcome |
| --- | --- | --- |
| First-time operator | No server, key or provider yet | Practices safely, chooses a route, understands costs and gets an answer |
| Mobile developer | Two hosts, several CLI instances, unstable network | Returns to the correct waiting task without repeating a command |
| Workspace owner | Wants to offer one allowed model to a team | Configures services and limits without handing out a login |
| Invited member | Needs a private session on a shared VPS | Uses allowed services without another member's files or history |

A developer starts tests on host A, consults Chat on host B, then loses mobile coverage. On return, the developer can tell which observations are stale before responding to an approval on A. A healthy connection to B is insufficient evidence about A.

## 5. Scope and exclusions

- **Personal Android.** Terminal is the default for personal use. Agent uses verified interfaces. Chat has no tools. Guided paths cover the first connection through the first answer. See [DEC-003](../decisions/DEC-003-setup.md) and [DEC-004](../decisions/DEC-004-sessions.md).
- **Chat history.** [DEC-008](../decisions/DEC-008-chat-history.md) defines the three storage choices. Device-only storage still sends the request through the selected VPS. Temporary mode does not erase independent provider, CLI or system records.
- **Personal retention.** [DEC-009](../decisions/DEC-009-personal-retention.md) covers independent time and storage limits for saved personal chats. Neither limit changes the scope of a share or the provider's retention policy.
- **Later scope.** Shared Android workspaces, Windows with remote and local targets and on-device Android inference follow [DEC-002](../decisions/DEC-002-rollout.md) and [DEC-005](../decisions/DEC-005-workspaces.md). iOS remains under review.
- **Excluded.** Mythen supplies no infrastructure, model, bundled agent, shared consumer login, hosted relay or billing service. It cannot guarantee a third-party service, preserve a terminated process or purchase resources for the user.
- **Notifications.** [DEC-013](../decisions/DEC-013-notifications.md) covers app notifications and optional guided Telegram. No external messaging account is needed for the personal workflow. Other external notification adapters are outside this baseline.
- **Candidate enhancements.** Other model runtimes and optional local history caches need separate review. The test workload is a minimum for evaluation, never a product cap.

## 6. Functional requirements

MoSCoW priorities apply to the personal Android release. “Won’t in personal release” identifies later work in section 10. Acceptance scenarios are proposed minimum checks. They do not represent completed tests.

| ID | Priority | Requirement | Acceptance scenario |
| --- | --- | --- | --- |
| FR-001 | Must | Offer live setup, practice and skip before requesting credentials. | Given a fresh install, when any path is chosen, then only that path opens and skip leads to an empty workspace. |
| FR-002 | Must | Simulate real controls without touching a live environment. | Given saved hosts and no network, when a user practices through a reply, then all actions use samples and zero network requests occur. |
| FR-003 | Must | Replay the tutorial without resetting application state. | Given a running session and a draft, when the user replays and exits midway, then hosts, secrets, settings, draft, session and setup progress remain intact. |
| FR-004 | Must | Guide a beginner from selecting a plan to a first verified reply. | Given a person without a VPS, when they complete the external purchase and guided checks, then the chosen route returns a live answer with the destination identified. |
| FR-005 | Must | Offer guided setup on Ubuntu LTS and Debian Stable and manual SSH elsewhere. | Given one image from each family and another distribution, when the host is identified, then only verified recipes appear and a manual terminal remains available. |
| FR-006 | Must | Keep independent active connections to multiple user-supplied hosts. | Given hosts A and B with identical session labels, when A disconnects, then B continues streaming with its own credentials and settings. |
| FR-007 | Must | Verify the server identity before sending any sign-in material. | Given a saved host with a different identity, when the user reconnects, then authentication stops until independent verification and explicit replacement. |
| FR-008 | Must | Prefer generated or imported SSH keys and support interactive passwords. | Given a password-enabled host, when a new password login is required after restart, then the app asks again and stored records contain no password. |
| FR-009 | Must | Require a separate informed choice before each live setup action. | Given an approved installation and a pending configuration change, when the next step is declined, then configuration stays unchanged and no subsequent action runs. |
| FR-010 | Must | Allow basic personal use when the user declines a persistent helper. | Given a compatible host with a CLI and a reachable API, when installation is declined, then ordinary SSH and supported personal flows remain available with limitations shown. |
| FR-011 | Must | Open an interactive terminal by default for personal work with multiple independent instances. | Given two instances of the same CLI, when the user enters a unique marker into the first, then only that terminal receives the marker. |
| FR-012 | Must | Support special keys, selection, scrollback, resize and paste preview on a small screen. | Given a multiline clipboard and an open keyboard, when the user rotates and cancels the preview, then the visible target remains correct and no bytes are sent. |
| FR-013 | Must | Let users select a grouped panel, quick tabs or a persistent list. | Given two active hosts and an approval, when the user cycles through all layouts, then selection, per-session input and the pending approval are preserved. |
| FR-014 | Must | Keep active input and approval authority with the original controller. | Given an agent awaiting approval, when another view opens the task, then it cannot send input or grant approval and can return to the controller. |
| FR-015 | Must | Reconnect only to a verified surviving session without replaying input. | Given a network failure after submission, when the user reconnects, then an exact surviving session can resume and a missing session is reported without resending the command. |
| FR-016 | Must | Supervise supported external agents and display actual progress and requests. | Given a CLI with no structured events, when a user asks for Agent mode, then the app explains the limitation and offers Terminal without guessing approvals. |
| FR-017 | Must | Let the user choose an enforceable autonomy level within the active policy. | Given an agent set to automatic, when a forbidden action or setup step is proposed, then the forbidden action is blocked and setup still requires explicit consent. |
| FR-018 | Must | Send text through the selected host without granting tools. | Given a model response containing a request to run a command, when the response renders, then only text appears and no file or process changes. |
| FR-019 | Must | Guide supported Codex, Claude Code and Antigravity authentication paths. | Given a compatible installed CLI, when the user chooses a documented login path, then the CLI handles login and a separate test verifies an actual reply. |
| FR-020 | Must | Guide OpenAI, Anthropic, Gemini and Ollama Chat setup. | Given a CLI login with no API credentials, when the user chooses a hosted API, then a separate credential is requested when required and CLI tokens stay untouched. |
| FR-021 | Must | Support a user-defined OpenAI-compatible URL, model and optional credential. | Given a saved endpoint and a new destination, when the host changes or redirects, then old credentials are withheld pending a new binding. |
| FR-022 | Must | Guide capacity checks, installation, model selection, download and verification on the VPS. | Given a VPS with insufficient disk space, when a model is chosen, then the download is blocked and the guide offers a smaller fit or another route. |
| FR-023 | Must | Enable a configurable application lock by default. | Given a session waiting for approval, when the phone locks and is unlocked, then Mythen requires its configured unlock and the request remains unapproved. |
| FR-024 | Must | Support Indonesian and English across the interface and guidance. | Given an active shell with a draft, when the language changes, then labels and warnings change while commands, paths and output remain byte-identical. |
| FR-025 | Must | Show verified activity in Mythen and provide Android notifications when permitted without a paid messaging dependency. | Given denied Android notification permission and no Telegram account, when the app resumes, then Activity remains available, shows the last observation time and refreshes the status from the original source. |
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
| FR-048 | Must | Offer an optional interactive guide that connects a user-owned Telegram bot to a verified private destination. | Given a new profile, when the user skips setup or cancels before confirming the test, then routine Telegram delivery stays off and the application remains usable. |
| FR-049 | Must | Send minimal Telegram alerts directly from the selected VPS for supported events when explicitly enabled. | Given a verified destination and a supported agent awaiting input, when Mythen is closed and the VPS receives the event, then the configured private chat receives a generic alert with no sensitive content or approval action. |
| FR-050 | Must | Let users disable Telegram delivery without interrupting sessions or app notifications. | Given pending and future alerts, when the user disables delivery and the VPS confirms the change, then no further dispatch starts, existing work continues and Activity remains available. |

## 7. Non-functional requirements

[ASSUMPTION] These numerical test conditions make the draft measurable. Calibrate on the reference phone before approving thresholds. Record device, OS, build, host, network and fixture version with every run. No third-party uptime or recovery guarantee is implied.

| ID | Priority | Requirement | Acceptance scenario |
| --- | --- | --- | --- |
| NFR-001 | Must | Deliver input only to its bound destination. | Given two hosts and three sessions, when 100 switches include duplicate display names, then zero misrouted events occur. |
| NFR-002 | Must | Preserve action identity through network loss. | Given 20 network interruptions at send and approval boundaries, when sessions resume, then zero duplicate sends and zero automatic approvals occur. |
| NFR-003 | Must | Keep the session picker responsive during output. | Given a warmed reference phone and a 1 MiB output fixture, when 100 local selections are sampled, then p95 tap-to-selected-label latency is at most 200 ms excluding network time. |
| NFR-004 | Must | Keep unaffected hosts usable. | Given two live hosts, when one is unavailable for 60 seconds, then the other accepts all 10 independent test commands. |
| NFR-005 | Must | Keep fixture credentials out of exported diagnostics. | Given three unique test secrets, when all errors and logs are exported, then zero full or partial fixture matches occur. |
| NFR-006 | Must | Make critical controls reachable with a screen reader and scaled text. | Given 200 percent text and TalkBack, when a user navigates setup, reconnect and approval, then all 3 journeys finish without a clipped action or unlabeled control. |
| NFR-007 | Must | Localize all first-party release strings. | Given both locales, when the string catalog is checked, then zero required keys are missing and zero executable examples differ. |
| NFR-008 | Must | Keep routine development and notification verification free. | Given a clean test environment, when the offline test suite and notification simulation run, then zero billed calls and IDR 0 of required new spend occur. |
| NFR-009 | Must | Prevent setup steps from inheriting a previous approval. | Given a disconnected client and 10 pending steps, when it reconnects after a timeout, then zero additional steps execute without fresh consent. |
| NFR-010 | Must | Survive routine interruptions on the reference Android phone. | Given two hosts, three sessions and a 30 minute run, when the user rotates, locks, disconnects and returns, then zero crashes, lost confirmed profiles or silently discarded drafts occur. |

## 8. Primary user flow

1. Choose live setup, an offline simulation or skip. Exit any tutorial without deleting progress.
2. Choose an existing host or follow the VPS guide. Verify identity independently before authentication.
3. Select Terminal, Agent or Chat. Show the actual tool, machine, model route and likely costs.
4. Check prerequisites. Present each action, wait for consent and inspect its result. Stop on denial, failure or uncertainty.
5. Let the user complete the supported sign-in flow and approve the test request. Mark ready only on a matching reply.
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
  J -->|Uncertain| K[Reconcile before retry]
  J -->|Verified model reply| D
```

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

1. Personal Android. Validate the riskiest path first with two hosts, three sessions and a broken network. Require guided setup and each personal mode before calling it stable.
2. Collaboration. Upgrade populated personal profiles without sharing them. Verify two member identities, revocation and sharing, then rerun the personal suite.
3. Later platforms. Evaluate Windows VPS and local execution separately from local Android Chat. Relative dates and iOS readiness remain open.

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

## 12. Open questions

See the [discovery register](../_meta/DISCOVERY.md) for continuity, recovery, target markets, platform support and release decisions. Ownership of an app workspace does not by itself establish permission to distribute a provider account.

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

## 14. References

- [Decision records](../decisions/README.md) and [traceability](../traceability.md)
- [Provider and installation paths](../research/providers.md)
- [Host and session research](../research/connections.md)
- [Collaboration cases](../research/workspaces.md)
