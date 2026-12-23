# VPS access, session recovery and device security

[Documentation](../README.md) · Discovery notes · 2026-12-23 · [UNTESTED] product behavior

Use these cases when testing trust, disconnection and recovery. The capabilities of each host have to be observed. See the [decision index](../decisions/README.md) for the scope of owner choices.

A beginner should be able to choose and rent a VPS, secure the first connection and reach a real AI response from a phone. A returning user should be able to find the right live session after a disconnect without submitting the same work twice.

## Getting a first VPS

**Agreed scope.** Teach a first-time user what to rent, what it costs, how to connect securely and how to confirm their first response. The user chooses the provider, pays the provider directly and controls the account. Someone who already owns a suitable host can skip straight to connection setup.

### Proposed walkthrough

1. **Understand where AI runs.** A VPS is a rented computer that can keep working when the phone disconnects. It can run tools that call an external AI service, or it can run the model itself if it has enough resources. Explain the billing and data flow for the selected route.
2. **Pick the workload.** Ask whether the user wants to connect to a hosted AI model, connect to an existing private model endpoint or run a model on the VPS. Show only supported paths. Let the user try the simulation before committing to a rental.
3. **Compare plans.** Check location, network reachability, operating system, processor type, memory, storage, included traffic, public IP options, recovery access and backups. Show the provider’s current price page. Identify optional paid extras and avoid promising that a single machine size fits every model.
4. **Create the provider account.** Use the provider’s own site for sign-up, identity checks, payment and account recovery. Encourage multifactor authentication. Save only the tutorial step while the user is away. On return, ask whether the server already exists before showing creation instructions again.
5. **Prepare secure access.** If the provider accepts an SSH public key at creation time, offer to prepare one first. Explain which key may be copied and keep the private key on the device. Locate the independent browser console or rescue path before changing access settings.
6. **Create one server.** Choose an Ubuntu LTS or Debian Stable image covered by the guide. Confirm the regional price and complete creation on the provider site. Save the host address, port, login name and credential reference. Show where to find the server fingerprint via a trusted route.
7. **Secure the first login.** Confirm host identity, test a separate non-root login, check security updates and review firewall access. Show the purpose and impact of each proposed action, wait for approval and check the result. Preserve a recovery route throughout.
8. **Get an answer.** Continue with the [provider setup journey](providers.md). Verify the correct host, installed tool, credential method and a real model response separately. Tell the user which checks remain open if they leave early.

### Sizing examples for the guide

**Hosted models.** The [Codex installation requirements](https://github.com/openai/codex/blob/main/docs/install.md) list a 4 GB minimum and recommend 8 GB of RAM. [Claude Code](https://code.claude.com/docs/en/setup) lists 4 GB or more. Check the [Antigravity CLI installation guide](https://antigravity.google/docs/getting-started/?tab=cli) for the selected platform. Its CLI memory floor still needs verification. These figures describe single-tool prerequisites. Builds, repositories and simultaneous agents add load.

**Models running on the VPS.** Check the selected model against disk space, processor or supported accelerator, memory, context and concurrent requests before downloading it. [Ollama context length](https://docs.ollama.com/context-length) and [parallel requests](https://docs.ollama.com/faq) explain why memory needs change. The [guided model setup](providers.md) covers a fresh installation as well as an existing service.

**Test candidates.** Start the comparison with [Ubuntu Server 24.04 and 26.04 LTS](https://ubuntu.com/project/docs/release-team/list-of-releases/) and [Debian 13 Stable](https://www.debian.org/releases/). Verify specific images on x86-64 first and record ARM64 results separately. [Ollama](https://docs.ollama.com/linux) provides distinct packages for both architectures. A package for one tool does not establish compatibility for the entire guide.

**Chat sizing.** A request to an external API needs a reachable client and provider access. It does not require loading the model into VPS memory. Estimate the user's complete workload, including simultaneous CLI sessions. For a local Ollama model, check memory, storage, context and concurrency before recommending a server. Do not present a CLI memory minimum as the minimum for every Chat connection.

### Linux setup paths

**Decision.** Ubuntu LTS and Debian Stable receive full beginner guidance. Other Linux distributions can connect through SSH and use manual configuration. A hosting company does not determine support. The installed OS, release, architecture, account rights and available tools do.

1. **Identify the system.** After verifying the host and getting permission, read the distribution and version from [os-release](https://www.freedesktop.org/software/systemd/man/latest/os-release.html) as data and check the processor architecture. Display the result. Do not infer exact compatibility from a related distribution or the presence of a package manager.
2. **Select an approved guide.** For a tested Ubuntu LTS or Debian Stable image, show the matching instructions for access, updates, packages, optional persistence, AI tools and a first response. Check permissions before each step. Offer a separate preview and approval for each action that touches the host.
3. **Use the manual path.** For another distribution, an unknown version or a skipped inspection, keep SSH Terminal available. State that guided package changes are unavailable. Let the user use their distribution’s documentation. Offer a separately approved capability check when they return. Preserve the saved connection and existing setup.
4. **Verify actual capabilities.** An already configured CLI may work in Terminal on manually maintained hosts. Enable Agent or Chat only when the required interface, authentication and access checks pass. A manual setup must never inherit a verified status from a different host.

### Costs and recovery

**Before purchase.** Check billing interval, any monthly cap, taxes, network charges, additional storage and backup prices. Explain that stopping a machine can leave charges running. [DigitalOcean](https://docs.digitalocean.com/reference/doctl/reference/compute/droplet-action/power-off/) and [Hetzner](https://docs.hetzner.com/general/billing-and-account-management/billing-at-hetzner/billing-system-hetzner/) both document this. Removing a host from Mythen does not cancel the rental. Show how to review remaining resources such as [snapshots and volumes](https://docs.digitalocean.com/products/droplets/how-to/destroy/). Warn about permanent data loss before discussing cancellation.

**Before changing access.** The [DigitalOcean creation flow](https://docs.digitalocean.com/products/droplets/how-to/create/) accepts a public key. [Hetzner’s creation instructions](https://docs.hetzner.com/cloud/servers/getting-started/creating-a-server/) distinguish adding a key during creation from later changes on the server. Verify recovery requirements in advance. For example, [DigitalOcean’s recovery console](https://docs.digitalocean.com/products/droplets/how-to/recovery/recovery-console/) may require a local password.

**Avoid lockout.** Follow the selected OS guidance, such as Ubuntu’s [OpenSSH settings](https://documentation.ubuntu.com/server/how-to/security/openssh-server/), [firewall rules](https://documentation.ubuntu.com/server/how-to/security/firewalls/) and [automatic updates](https://documentation.ubuntu.com/server/how-to/software/automatic-updates/). Keep the original session open while testing a second login. Do not remove a fallback method or block the actual SSH port before verifying an independent recovery route.

### Proposed acceptance checks

- **New user.** Starting with only a phone, the user can explain who bills for the server and the AI, find the provider’s recovery console, complete login and obtain a real reply after approving the test.
- **Interrupted purchase.** When the provider requires identity checks or the browser closes, re-enter at the saved step without creating another server or assuming payment succeeded.
- **Existing VPS.** Skip provider selection, payment and creation. Detect existing tools with permission and preserve working settings.
- **Wrong server or failed login.** Stop before transferring a credential to an unverified host. Offer the appropriate provider recovery route without weakening verification.
- **No purchase.** Simulation remains usable without a provider account, VPS, payment method or live model request.
- **Distribution coverage.** Repeat the beginner journey on clean Ubuntu LTS and Debian Stable systems. On a third Linux distribution, verify SSH access and confirm that the app never offers an Ubuntu or Debian package command. Repeat with missing OS metadata, a declined check, insufficient privileges and a preconfigured host.

**[UNTESTED]** The examples illustrate independent provider workflows. Confirm each supported path on mobile browsers and the selected server images before advertising end-to-end compatibility.

## Proposed connection options

**Direct SSH.** A user supplies a reachable host, port, account and authentication method. This gives a terminal with few server dependencies. A new SSH session by itself cannot promise recovery of the original terminal. A blocked inbound route needs user action on the network or an existing private route.

**SSH over a user-managed network.** The user first establishes connectivity through their own network or VPN. Mythen connects to the reachable private address and still verifies host identity. [WireGuard](https://www.wireguard.com/quickstart/) requires a viable path between peers. An overlay such as [Tailscale](https://tailscale.com/docs/concepts/control-data-planes) adds a coordination service and can involve relays. Treat it as an optional user choice.

**SSH with a persistent terminal on the VPS.** One candidate is [tmux](https://man.openbsd.org/tmux.1), which supports detaching and reattaching to a running terminal. This works over a public or private route. Check the Linux [logout policy](https://www.freedesktop.org/software/systemd/man/latest/logind.conf.html) because it can stop processes when the last login ends.

**Decision on VPS software.** A Mythen helper is optional for each VPS. Basic use remains available without it. Offer guided installation when a user wants a feature that needs it. Explain the feature, resource use, permissions and changes before each action. A refusal, installation error or unsupported host must leave the existing setup usable.

### What works with and without the helper

**Example.** A task starts on the VPS. The user closes Android while it runs. The agent then asks permission to change a file. The system must not approve the request on its own. On return, Mythen should check whether that exact request is still active.

- **Without the helper.** Open the terminal directly. Use existing provider interfaces for Agent and the configured API client for Chat where supported. A [tmux](https://man.openbsd.org/tmux) session may survive a disconnect. Reconnect to inspect the live session. A surviving terminal alone cannot establish a structured agent event or deliver a phone alert.
- **With the helper.** An integration could record a verified event, such as a pending action, and forward a minimal alert if enabled. When the phone reconnects, confirm current status with the original agent. The helper cannot approve a request or manufacture an event that the agent never reported.
- **If the helper stops.** Keep independent sessions accessible. Show the last confirmed event time. Mark subsequent activity unknown until the original tool confirms it. Never claim the task stopped or finished solely because the helper became unreachable.

**Proposed boundary.** Use native agent events first. A helper may relay verified status or track an unresolved request for the user. It must not infer approvals from terminal text or replace the selected agent. Keep control private to the user’s infrastructure, avoid opening a public listener and document status, version checks, log retention, disablement and removal.

**Proposed checks.** Test the same task with the helper absent, present and unexpectedly stopped. Revoke the agent request while the phone is disconnected. On reconnect, show the correct session, reject stale actions, avoid replaying commands and distinguish missing evidence from a successful task. A reboot remains a separate recovery case.

### Proposed installation and removal

Each operation below has its own preview and approval. The user can stop between operations. Reopening the guide resumes from verified state and never repeats a change on its own.

1. **Inspect the selected host.** Show the account, host fingerprint and requested feature. With separate permission, check OS, architecture, available space, service manager, existing helper version and the connected tool’s native capabilities. Reuse a compatible installation.
2. **Review the package.** Show the source, version, size, target path, privileges and expected network use. Prefer a verified package transferred over [SFTP](https://man.openbsd.org/sftp) through the trusted host connection where packaging rules allow. Keep a manual installation route. Do not require a Mythen download server. Reject an unverified or mismatched package.
3. **Install under a regular account.** Keep files and settings separate from the agent, credentials and projects. Record only the files created by this installation. Use a private channel over [SSH](https://man.openbsd.org/ssh). Avoid an additional public port or a general command execution interface.
4. **Start and test.** Request approval to start the helper. Verify its identity, version and supported events separately. Use a synthetic event with no real prompts or tokens. Offer external notifications in a separate opt-in flow. A working status check does not prove external delivery.
5. **Explain persistence.** Check what happens after the last SSH logout. On systemd hosts, [user lingering](https://www.freedesktop.org/software/systemd/man/latest/loginctl.html) can keep a user’s service manager running after logout. It affects the account beyond this helper. Explain that scope, require a separate decision and preserve any pre-existing setting. Report limits if persistence cannot be confirmed.
6. **Update or recover.** Show the installed and proposed versions, affected features and a rollback route. If an update fails, retain the last working version where possible. If connectivity drops, inspect the observed state with permission before any retry.
7. **Disable or remove.** Show affected features and any dependent tasks first. Disable alert delivery, stop the helper, remove its startup registration and remove owned files as separate actions. Ask separately about retained event history. Keep credentials, projects, unrelated services, CLI installations and existing terminal sessions intact.

**Protect active work.** Keep long-running tasks outside the helper’s service group. The [systemd stop policy](https://www.freedesktop.org/software/systemd/man/latest/systemd.kill.html) can terminate processes in the same group. If the app cannot prove a safe stop, explain the dependency and postpone the operation until the session is idle.

**[UNTESTED]** Exercise decline, interrupted install, incompatible package, existing installation, rejected permission, last logout, update failure and removal. Compare the original workspace and session identifiers before and after each test. Confirm a second session continues to receive output and no pending request changes state without an authorized decision.

### Multiple active VPS connections

**Decision.** Keep several VPS connections active at once. Each VPS has its own session list, credentials, configuration and connection state. Users can move freely between them. Two servers can both have a terminal named **build**. Display the host and workspace with each terminal. Never match sessions by display name alone.

**Proposed check.** Open identical session names on two VPS hosts. Take one offline during a request and verify that the other remains usable. Keep drafts, approvals, helper state and reconnect attempts tied to their original identities. Test a personal profile and an invited member on the same host as distinct identities. See the [shared workspace design](workspaces.md).

## First connection and trust

1. Show the destination, port and account. Check reachability separately from authentication. Point users to the VPS console or their VPN if the route fails. Avoid making firewall changes automatically.
2. Show the host key type and fingerprint. Guide comparison against a trusted independent VPS console before acceptance, following [OpenSSH host verification](https://man.openbsd.org/ssh#VERIFYING_HOST_KEYS).
3. If a trusted key changes, stop before sending credentials. Explain that a host rebuild or an unexpected endpoint can cause the change. Resume only after an independent check and explicit replacement.
4. Prefer a dedicated SSH key per phone and a non-root account. Show the public key for installation through an already trusted route. Verify access before changing any fallback method. Retain an independent recovery path.
5. Check the availability of a shell, interactive terminal and any requested session manager. Offer an explicitly temporary session if persistence cannot be verified. Explain the loss of recovery before starting a long job.

### SSH sign-in

**Decision.** Make SSH keys the preferred sign-in method. Support creating a device key or importing a compatible existing key. Allow password authentication when the host supports it. Never persist the SSH password or use it automatically on a later connection.

**A server created with a password.** Some hosts permit initial password access, as in [DigitalOcean's connection guide](https://docs.digitalocean.com/products/droplets/how-to/connect-with-ssh/). Honor the server's [SSH authentication policy](https://man.openbsd.org/sshd_config). Never enable password login silently. Keep password, private key passphrase, administrator prompts and provider API keys distinct.

**Proposed transition to a key.** Show the selected server and account before accepting a password in a masked field. Clear it after the attempt or cancellation. Offer a separate guided step to enroll the public key. Verify through a second connection before changing any fallback method. A failed test leaves the original session intact. Never disable password login as a side effect.

**Reconnect.** Check the server identity first. Use the selected key only if device policy permits it. If authentication requires a password or an unlock, pause until the user responds. Avoid automatic guesses or a silent switch of accounts. Once connected, locate the original session without resending input. Leave other VPS connections usable.

**Proposed key handling.** Distinguish the server fingerprint from the public key a user installs. For a new device key, offer only its public portion for server enrollment. For an import, use a local file picker and show the key fingerprint before assigning it. Explain that an original copy remains wherever the user stored it. Reject unsupported formats without changing the active profile.

**Proposed verification.** Use synthetic credentials. Test a canceled attempt, rejected password, locked private key, changed host identity and the death of the Android process during login. Inspect saved UI state, logs, diagnostics, crash reports and backups for the test password. Any retained copy fails the check.

## Moving between Terminal and Agent

A developer starts a task in Terminal. The agent asks permission to edit a file. Opening Agent leaves the running task and its approval in Terminal. Where the tool reports live status, Agent can display it alongside **Return to Terminal**. The same rule applies when Agent started the task.

### What provider interfaces establish

- **Codex.** [Codex App Server](https://developers.openai.com/codex/app-server/) supports structured activity, approvals and thread management. Reading a thread, resuming a thread by ID and controlling a live request are different operations. Confirm the server and thread before offering an active control.
- **Claude Code.** [Agent view](https://code.claude.com/docs/en/agent-view) can list sessions and attach a terminal to a background session. [Programmatic use](https://code.claude.com/docs/en/headless) can continue a saved conversation. Neither capability alone confirms a custom mobile UI can answer a pending request in an arbitrary CLI process.
- **Antigravity.** [The ACP integration](https://antigravity.google/docs/ide/extensions/acp/) can expose tool activity, changes and permission requests. It can reopen saved CLI conversations. Conversations from the Antigravity App and IDE are outside that CLI list. Check the working directory before continuing.

### Decision on active sessions

**Keep control in the original view by default.** A view switch is navigation only. It must never restart a task, send keystrokes, confirm an action, cancel a session or start a second agent. Let the user return to the controlling view in one tap. Keep Chat independent of both.

**Allow a limited handoff only after validation.** When the agent is idle and no command, approval or delivery is pending, a verified integration may offer an explicit change of control. Confirm the same host, account, workspace and live session. Require exclusive control before enabling input in the destination. If the tool or version cannot provide that guarantee, leave the feature disabled.

**Treat uncertainty as a reason to wait.** If a connection drops mid-transfer, temporarily disable sending in both views until ownership can be confirmed. Recheck the live request before displaying approval controls. Discard obsolete controls and never retry a prompt or approval automatically.

**Separate history from control.** Label a stored transcript as history. Only offer to resume it when the provider supports that action. Never silently fork a conversation or equate matching project names or directories with the same session.

**Limits.** This policy covers input through Mythen. A separate SSH client or another agent editing the same files can still cause conflicts. Warn before opening a second editable task in a workspace that Mythen knows is already busy. Consider isolated working copies where practical.

### Proposed release checks

- While a command is running, switch views repeatedly. The original task keeps its identity. No extra process, duplicate request or cancellation is produced.
- Simulate connection loss before and after transfer of control. At most one view accepts input. Where ownership is unknown, neither view accepts it.
- Repeat on a tool that exposes history only. Show a route back to the original session without offering interactive takeover.
- Treat any failed or untested handoff case as a reason to retain independent controls for that integration and version.

**[UNTESTED]** Start two sessions of the same CLI in the same project. While one waits for approval, change views, disconnect and answer the request from the original terminal. Verify that a stale control cannot send a second decision. A successful test must also leave the other session untouched.

## What should survive a disconnect

**Decision.** Default new Terminal and Agent sessions to persistent mode when the server and the selected tool can support it. Allow a temporary session on request. When support is missing or uncertain, explain the risk before starting a temporary session. No software is installed without separate approval.

**Capability check.** For Terminal, verify that the remote process survives detachment and can be identified again. For Agent, verify the actual run and its control channel independently. A surviving shell, transcript or CLI login is insufficient. Check the [tmux session options](https://man.openbsd.org/tmux.1) and the host logout policy before advertising persistence.

**User controls.** Disconnect releases the phone connection. End session requests termination of the identified remote session. Show a pending or unknown result until the host confirms it. A temporary session may end on disconnection. A disconnected session can still use resources or incur charges.

Keep connection state, remote terminal state and agent state separate. For example, after losing connectivity, the phone knows the connection is down. The remote process may still be running or waiting for input. Keep the last observation time visible until the user reconnects.

- **Network change or app termination.** Recheck host identity, reconnect and find the exact remote session. Bind the local entry to the host, account and session identity. Reused names alone are insufficient. Stop for a choice if the match is ambiguous.
- **App returns during an approval.** Fetch the live request if the integration supports it. An old approval must never apply to a newer action. In a generic terminal, show the current screen and let the user respond there.
- **Remote program exits.** Show the remaining shell or the confirmed end of the session. A successful exit alone gives no assurance that all requested agent actions succeeded.
- **VPS restart or missing session.** Offer a new session. If a tool supports restoring conversation history, present that option separately. An old transcript cannot restore an in-flight process.
- **Uncertain command delivery.** Preserve unsent drafts when safe, identify ambiguous input and leave any retry to the user. Never automatically replay a prompt, paste, tool approval or payment-related action.

## Notifications without a Mythen server

[iOS background execution](https://developer.apple.com/documentation/uikit/extending-your-app-s-background-execution-time) is time-limited. [Android Doze](https://developer.android.com/training/monitoring-device-state/doze-standby) can suspend network access. The phone should be able to disappear at any point without becoming the only place that knows a remote job exists.

**Application notifications.** Show activity and pending input while Mythen is connected. Refresh when the user returns. If the agent does not report a reliable event, show the last observation time and mark current status unknown. Silence in a terminal does not establish success.

**Optional alerts outside Mythen.** A supported event from an agent on the user’s VPS can trigger a message to a destination they control. [Codex App Server](https://developers.openai.com/codex/app-server/) and [Claude Code hooks](https://code.claude.com/docs/en/hooks) expose different events. Verify that they still arrive when the phone disconnects. A turn ending alone does not establish that a task succeeded.

**Native push tradeoff.** [Firebase pricing](https://firebase.google.com/pricing) lists Cloud Messaging at no cost. [FCM](https://firebase.google.com/docs/cloud-messaging/server-environment) and [Apple push notifications](https://developer.apple.com/documentation/usernotifications/setting-up-a-remote-notification-server) still require a trusted sender. [FCM on Apple platforms](https://firebase.google.com/docs/cloud-messaging/ios/get-started) also requires APNs configuration. Keep publisher credentials off user VPS hosts. The proposed starting point avoids a central push sender.

### Notification testing within the development budget

Use synthetic events and a local test receiver on existing hardware. No paid messaging service, rented test server or billable model call should be necessary. Public distribution and the user’s production VPS are separate expenses.

**Selected optional channel.** Ordinary messaging through the [Telegram Bot Platform](https://core.telegram.org/bots) is free. Observe the [free messaging limits](https://core.telegram.org/bots/faq), combine repetitive alerts and leave paid broadcasts disabled. Each user supplies their own bot and initiates a private conversation. Their VPS sends a short message directly to that chat. Receipt depends on Telegram and the phone’s settings.

**Unselected alternative.** [Discord webhooks](https://docs.discord.com/developers/resources/webhook) support posting directly to a channel controlled by the user. Treat the webhook URL as a secret, honor [rate limits](https://docs.discord.com/developers/topics/rate-limits) and confirm pricing terms before promising a free integration. External accounts are optional.

### Interactive Telegram setup

**Prerequisites.** Keep Activity available without Telegram. Show the selected host, supported events and whether a trusted event source and sender can run after the phone disconnects. Offer guided setup only for supported routes. A terminal transcript alone is insufficient.

1. **Choose alerts.** Start with Telegram off. Explain the external recipient, example message and data visible to Telegram. Allow the user to leave at any step. Request separate consent for each real VPS change.

2. **Create a bot.** Follow [Telegram’s bot tutorial](https://core.telegram.org/bots/tutorial). The user opens BotFather, runs `/newbot` and keeps the token private. Recommend a dedicated bot. Guide secure entry on the selected VPS without putting the token in shell history, logs, chat or a backup.

3. **Verify the recipient.** The user starts a private chat with their bot. The proposed pairing flow uses a short-lived, single-use challenge tied to this host and user. Reject groups, expired challenges and an unexpected sender. Show the matched private destination for confirmation. Never choose the most recent chat automatically.

4. **Respect existing bot settings.** For a dedicated bot, check for an existing webhook or another consumer before polling. Do not replace an existing integration. The [Bot API](https://core.telegram.org/bots/api) documents the separate update methods. If the bot is in use, offer a dedicated one or cancel.

5. **Send one test.** Preview a generic message and ask for approval. Use the bot on the VPS to send the test. Keep the route inactive until the user confirms receipt in Mythen. API acceptance alone cannot prove the intended user saw it.

6. **Enable or disconnect.** Choose verified events such as input requested, completed or failed. Recheck permissions before sending. Disabling the route stops pending delivery without stopping work. Offer separate steps to remove the stored token and revoke it through BotFather. Messages already delivered remain outside Mythen.

### Proposed alert behavior

1. Keep external messages off until the user chooses a destination. Explain what the third party will receive. Use a generic alert such as “A session needs your approval. Open Mythen to review.”
2. Store the secret on the user’s server. Confirm the recipient before a user-approved test. Exclude prompts, terminal output, paths, project names, credentials and approval links.
3. When the phone disconnects, let a confirmed event on the VPS trigger an alert. Delivery, a tap or a timeout never grants permission. Keep approval in the original Mythen session.
4. Recheck pending actions after reconnection. Disable stale controls. The user can turn delivery off, revoke credentials and remove a destination without interrupting an agent.

**[UNTESTED]** Check duplicate events, invalid destinations, rate limits, disabled delivery, disconnected phones and previously resolved prompts with a local receiver. An authorized end-to-end test must separately verify arrival on a device. A provider accepting a message is insufficient proof.

## Lost phone and sensitive data

**On the phone.** Evaluate device-bound protection through [Apple Keychain](https://support.apple.com/guide/security/keychain-data-protection-secb0694df1a/web) and [Android Keystore](https://developer.android.com/privacy-and-security/keystore). Test authentication prompts, background locking, unavailable biometrics, backup and restore. Check key algorithm support and imported-key behavior on real devices before promising hardware protection.

### Android app lock

**Decision.** Enable the lock by default. The proposed default locks immediately with the phone or after one minute in the background. Let the user change that delay. Use biometric authentication or the device PIN, pattern or password when available.

**Browser sign-in.** Hide sensitive content while the user switches to the provider’s browser. On return, check the lock before displaying the session. Restore only the original pending step if still valid. A sign-in callback cannot unlock Mythen, approve a command or switch the selected VPS.

**Proposed handling after a restart.** When a protected profile exists and Android starts a new process, ask the user to unlock it before showing private content. If the elapsed time or earlier phone lock cannot be established, require authentication. A new installation should allow the first tutorial choices before any credential prompt.

**Device authentication.** Evaluate [Android biometric and device credential prompts](https://developer.android.com/identity/sign-in/biometric-auth) on supported OS versions. If device protection is unavailable, explain the limitation before persisting a private key. Keep temporary access separate. Check [Android backup rules](https://developer.android.com/identity/data/autobackup) for cloud and device transfers. Exclude credentials and private caches.

**Remote state.** Locking the UI must not send a termination signal or approval. Actual job survival depends on the remote process and host policy. Check the current status after reauthentication and leave outdated actions disabled. The user may have to reenter the SSH password if the connection dropped.

**[UNTESTED]** With the default delay, return from the browser at 59 seconds and at 60 seconds, keeping the phone unlocked. The first return should preserve the active step. The second should show the app lock. Repeat just before and at a different configured delay. Lock the phone during a shorter absence and confirm the app locks immediately.

**Additional checks.** Cancel authentication, try device credential fallback, reopen through a notification and terminate the Android process during browser login. Verify that no secret appears before unlock, no approval is sent, no password is restored and each session still belongs to its original host.

### Personal backup and restore

**Decision.** The user chooses which settings, VPS profiles and device-only Chat history go into an encrypted backup. Exclude authentication material. The user configures the required credentials again. Reconnect to the original verified VPS to fetch remote history. Temporary Chat has no saved transcript.

**Proposed workflow.** Select the categories, review the contents, protect the export with a separate passphrase and use the [Android file picker](https://developer.android.com/training/data-storage/shared/documents-files) to save it. Keep a copy under the user's control away from the phone. Mythen has no hosted recovery service. Warn that private content pasted into a selected chat may appear in the archive.

**Replacement phone.** Verify and decrypt the complete file before changing any local record. Preview conflicts. Preserve existing records by default. Restore selected conversations offline and mark imported profiles as disconnected. Require a fresh host check and authentication. Never apply a saved approval or resume a task from an archive.

**Proposed checks.** Exercise all seven nonempty selections of three categories. Verify a wrong passphrase, a truncated file, an interrupted import and a repeated restore leave existing records intact. Test an upgrade to a fresh device without the original phone. Inspect the archive payload with synthetic credentials to verify that credential fields and access grants are absent.

### Recovery on the server

**On the VPS.** Keep provider authentication under the intended user account. Process environments, CLI history, scrollback and configuration files can hold sensitive data. Restrict access and explain which records survive a local profile deletion. Separate terminals under the same OS account share its privileges.

**If a phone is lost.** Revoke device grants for each affected workspace and terminate active access. For personal hosts, use an independent console to revoke the phone’s SSH key. Revoke associated VPN access. Review provider sessions and rotate exposed credentials. Enroll a replacement phone with a new key. Test that the former phone cannot regain access.

**Terminal content.** Treat output as untrusted. Avoid automatic opening of links, clipboard modification or command execution from escape sequences. Show a paste preview for multiline input and identify its target session before submission.

## Proposed verification cases

Run two distinct sessions with recognizable markers. Change networks, lock the device, close the app, disconnect every SSH login and reconnect. Repeat with a rebooted VPS, a replaced host key, an expired provider login and a revoked phone key.

Record whether the correct session returned, whether a duplicate request occurred, what the user saw and what remained unverified. Count any wrong-session input, silent host-key replacement, leaked credential or replayed approval as a failed safety check.

**[UNTESTED]** These cases describe future checks. No device, VPS, notification delivery or credential flow has been exercised.
