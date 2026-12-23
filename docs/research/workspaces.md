# Shared workspaces on a user’s VPS

[Documentation](../README.md) · Discovery notes · 2026-12-23 · [UNTESTED] product behavior

Use these examples to review the second Android milestone. The proposed data locations and enforcement method still need review. See the [decision index](../decisions/README.md) for the scope of owner choices.

Ayu keeps two VPS connections open. She uses one for personal projects and hosts the Studio workspace on the other. Bima and Citra join Studio and use the same configured model. Each has an independent session, conversation and set of pending actions.

## Confirmed behavior

- **Release order.** Collaboration follows stable personal use on Android. Plan for distinct identities and private data from the start. Invitations, membership management and conversation sharing become available in the collaboration stage.
- **Multiple active hosts.** One person can keep several VPS connections active and switch among their sessions. Each VPS has its own address, identity, connection state, settings, credentials and sessions.
- **Workspace hosting.** The owner can configure a connection to a workspace on their own VPS and invite other people. The owner supplies the infrastructure. The design must work without a Mythen account service, directory, relay or notification server.
- **Shared AI access.** Members can use services the owner has made available to them. An invited member starts a separate instance. Each member's input, active task, conversation and approval state stay independent.
- **Permissions per member.** Chat only is the proposed starting grant. The owner can enable or disable Chat, Agent and Terminal separately and select the allowed models, project folders, usage limits and expiration for each person.
- **Private by default, sharing by choice.** Only an author can open their own conversations by default in Mythen. The author can share specific conversations voluntarily. Owners get usage totals and operational activity by default. Administrative permissions alone cannot open private message content.

## Example of the access boundary

**Example before sharing.** Ayu enables an Ollama model in Studio after checking its license. Bima and Citra start with Chat only. Each person sees their own conversation. Ayu can see usage totals and operational activity without reading either member's messages.

| Person | Personal VPS | Studio VPS | History visible in the app |
| --- | --- | --- | --- |
| Ayu, owner | Her personal sessions | Manage membership and offered services | Her own conversations plus operational usage totals |
| Bima, member | No access | His assigned services and sessions | His own conversations |
| Citra, member | No access | Her assigned services and sessions | Her own conversations |

**One service, separate instances.** A host can reuse a running model across requests. Allocate separate conversation contexts, file access, execution identities and limits. Never reuse a provider thread, working directory, CLI login or terminal input channel across members just because the selected model is the same.

## Proposed permission controls

**Example after an invitation.** Ayu lets Bima use Agent in the mobile project for one week. She keeps Citra on Chat. Bima's agent may work only inside its assigned environment. It cannot read Citra's files, open Ayu's shell or use a model excluded by the workspace. At expiration, the VPS must refuse new actions even if Bima's phone stayed open.

| Owner control | Proposed behavior on the VPS |
| --- | --- |
| Chat, Agent and Terminal | Check each mode independently. Chat grants no file or command access. An Agent grant may allow controlled tool actions without an interactive shell. |
| Allowed services and models | Check the approved provider, model and billing identity on each request. Exclude other members’ credentials. No fallback to another model without permission. |
| Project folders | Assign specific projects and, where enforceable, read or edit rights. Isolate working areas, temporary files and process permissions. No project access by default. |
| Usage | Define the unit, period and reset time. Start with a request allowance and a concurrency limit. Show remaining capacity before starting a task. |
| Access duration | Use the server clock. Display the exact end time in the member's time zone. Disable expired sessions and require a new grant to resume. |

**Effective access.** Allow an action only when the current membership, enabled mode, selected model, project permissions, remaining allowance, agent policy and host restrictions all permit it. The server checks the request even if the app already hid the control. Any missing permission blocks the action.

**Interactive shells need stronger isolation.** A general shell could start its own client or read secrets available to its operating system account. Keep the owner's API credentials outside the member environment. Separate network and filesystem access as needed. If the VPS cannot enforce the selected limits, keep that grant unavailable and explain why. Personal SSH access remains independent.

**Applying a change.** Show the affected sessions before saving. Recheck access when a connection resumes, a queued task starts or a pending operation seeks approval. On a restriction, cancel stale approvals and disconnect access that no longer qualifies. Report any operation already submitted to a provider. Never redirect an active task to a different model, project or payer.

**Cost expectations.** Distinguish a warning from an enforced usage limit. [OpenAI project controls](https://help.openai.com/en/articles/9186755-managing-projects-in-the-api-platform) distinguish spend alerts from enforcement and describe possible delays. Keep the workspace allowance separate from the provider invoice. Do not promise an exact monetary ceiling where final cost is unknown.

**Owner and member views.** Show the owner a preview of what this member can do. Show members their allowed models, projects, remaining allowance, payer and expiration. Provide a reason when an option is unavailable. In ordinary audit events, record the acting identity, policy change, time and outcome without message contents.

### Proposed conversation sharing flow

**Example.** Bima wants Citra to review an explanation from a Chat session. He selects **Share**, chooses Citra and reviews the exact content. After he confirms, she can read that copy. Ayu receives no copy simply because she owns Studio.

**Before sending.** Show the source workspace, named recipients, message range and proposed expiration. Offer a way to omit sensitive text and review the result. Exclude hidden instructions, credentials, tool traces, attachments and terminal output by default. Canceling creates no grant. Do not publish an anonymous link.

**What the recipient gets.** Offer a read-only snapshot with a clear author and time. Keep later messages, files, command input, approval controls and provider credentials outside the share. Do not let a recipient resume the author’s agent or use their quota. Commands in the shared text stay inert.

**Access checks.** Verify the author's right to share and the recipient's current membership on the VPS. If either changes while the preview is open, pause and ask for review. Recheck the grant on every read. A conversation identifier or forwarded link alone cannot confer access.

**After sharing.** Let the author review and revoke recipients. Block new reads when the grant expires or either member leaves. Remove cached copies on compliant clients when they next connect. Explain that Mythen cannot retract screenshots or copies already made. Clarify the effect on shared copies before deleting an original.

**Owner dashboard.** Show usage totals, timing, status and access changes. Keep private titles, prompts, replies, file paths, raw commands and search snippets out of dashboards, notifications and ordinary logs. Apply the same boundary to support exports and search results.

## Proposed invitation flow

1. **Create a workspace.** From a verified VPS profile, choose a name, service address, network route and allowed AI services. Check whether the host can enforce member access. Show what will run on this VPS. Approval is required before each live change.
2. **Choose permissions.** Start with Chat only. Let the owner select allowed modes, models, folders, limits and expiration per member. Preview effective access and explain whose usage is billed. Verify that the host can enforce each chosen grant.
3. **Invite.** Generate an expiring, single-use invitation on that VPS. Offer a QR code or a copyable invitation for the owner to deliver through a trusted channel. Exclude personal SSH keys, provider keys, account tokens and reusable passwords. Keep the invitation out of logs, analytics and untrusted link previews.
4. **Join from another device.** The recipient selects **Join workspace** without renting a server. Show who operates the host, how to check its identity independently, the network or VPN requirement, data retention, costs and allowed actions. A preview cannot consume the invitation. The recipient confirms the host and creates a separate device identity.
5. **Confirm and connect.** Bind the request to the workspace and device. Ask the owner to confirm the intended recipient before granting access. Redeem the invitation once, atomically. Give the member a revocable identity confined to the permitted workspace. Offer an approved first response from a permitted model.
6. **Revoke or leave.** Invalidate unused invitations, member grants and authenticated channels on the VPS. Refuse new requests, queued launches and pending approvals for the revoked identity. Stop or isolate its running tasks as supported and report unresolved work. Recheck permissions on reconnect. Leave every other member's sessions untouched.

**Failure handling.** Treat a changed host key, expired invitation, reused invitation, unreachable private network and revoked membership as different outcomes. Offer a safe next action. Joining cannot open a firewall port, launch a public relay or silently create a second paid server.

## Chat history and privacy

**History and device replacement.** The workspace VPS is the default for Mythen Chat history. A verified replacement phone can retrieve still-retained conversations for the same authorized identity. Device-only history stays on the original device. Temporary mode keeps no saved Mythen conversation. These choices do not change the execution host or who processes a request. See [DEC-008](../decisions/DEC-008-chat-history.md).

| Data | Proposed location | Access and retention |
| --- | --- | --- |
| Workspace policy, grants and revocations | Workspace VPS | Server enforces access on every operation. Restrict administration to designated roles. |
| Mythen Chat history | VPS by default, current device or temporary | Keep each author separate. Decide retention, export and deletion independently of provider records. |
| Terminal and Agent | Execution host and the relevant CLI | Keep separate working areas. Avoid copying entire terminal logs. A saved transcript cannot resume a dead process. |
| Personal Windows session | User's PC for local execution | Keep independent of the VPS workspace. Do not upload local history when switching hosts. |
| Android and desktop clients | Device-protected connection references | Avoid persistent copies of shared messages by default. Clear transient content on sign-out. A cache cannot be remotely erased while a device is offline. |
| Hosted AI request | Selected provider | Explain submitted data and applicable provider controls before sending. |
| Audit records | Workspace VPS | Record membership changes, decisions, usage totals and event identifiers. Exclude prompts, raw input and secrets. |

**State the privacy limit before joining.** Application permissions can hide messages from other members and the owner interface. A privileged VPS administrator may still access ordinary files, process data, logs and backups. [Linux privileges](https://man7.org/linux/man-pages/man7/capabilities.7.html) illustrate the host trust boundary. Do not promise secrecy from the administrator or end-to-end encryption.

**Independent copies.** [Claude Code](https://code.claude.com/docs/en/how-claude-code-works) writes local session records. [Codex](https://developers.openai.com/codex/config-reference/) has its own history settings. A provider may retain data under separate rules, as described in [OpenAI API data controls](https://developers.openai.com/api/docs/guides/your-data/). Distinguish deleting Mythen history, CLI records, backups and provider data.

## Which AI access may be shared

**A model on the owner's VPS.** Review the license of the installed model and the intended use. [Ollama's local API](https://docs.ollama.com/api/authentication) requires no authentication by default. Keep it private behind the workspace's authorization checks. Prevent direct access from member shells that would bypass usage limits.

**A provider project.** Use a permitted application or organization arrangement with the appropriate seats, policies and spending controls. Keep project credentials under the service identity, outside a member's environment. The [OpenAI Services Agreement](https://openai.com/policies/services-agreement/) distinguishes applications serving end users from sharing login credentials. Recheck each agreement and territory before enabling a route.

**An individual account.** Offer each member their own supported authorization if the route requires it. Keep their credentials and home directory separate. Never attach guests to an owner's signed-in terminal. An invite alone cannot confer the owner's personal subscription.

- [OpenAI terms](https://openai.com/policies/row-terms-of-use/) restrict making a personal account available to others. Check the specific account type and applicable region.
- [Claude Code integration terms](https://code.claude.com/docs/en/legal-and-compliance) distinguish the user's official sign-in from authorized API credentials. Mythen must not collect or relay the user's Claude.ai session tokens.
- [Google Antigravity's FAQ](https://antigravity.google/docs/faq/) restricts pooling individual entitlements and turning the official runtime into an external inference proxy.

**Cost controls.** Show the payer, approved models, concurrency allowance and usage limit before a member starts a task. Enforce limits on the server, reserve capacity before concurrent starts, reconcile actual usage and disclose when a provider cannot guarantee a hard spending cap. Do not silently fall back to the owner's credentials or a paid service.

## Proposed implementation boundaries

**Personal use stays independent.** Direct SSH and existing tools remain available without a persistent Mythen process. Keep a personal VPS connection and a workspace membership as separate profiles even if both point to the same server.

**Managed invitations need enforcement on the owner's VPS.** Evaluate an optional workspace module in the VPS helper or an equivalent compatible service the owner operates. It would handle membership, policy, model requests, quotas and history. If unavailable, keep direct personal access and explain which team features require setup. Do not silently grant shell access as a workaround.

**Manual SSH alternative.** An administrator can provision distinct OS accounts and device keys. [OpenSSH key restrictions](https://man.openbsd.org/sshd#AUTHORIZED_KEYS_FILE_FORMAT) can limit a key to a specific operation. A shared Unix account with different session names cannot enforce per-member file access. Individual SSH logins alone do not implement invitations, API metering or history permissions.

**Enforce every request on the VPS.** Derive identity from an authenticated grant and authorize the workspace, member, session, model and requested action. Apply the same checks to streams, cached results, file access, notification destinations and exports. Use [OWASP authorization guidance](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html) and [isolation guidance](https://cheatsheetseries.owasp.org/cheatsheets/Multi_Tenant_Security_Cheat_Sheet.html).

**If Agent or Terminal is enabled.** Isolate each member's execution identity, project files, processes, service credentials, model traffic and network access. A folder picker alone cannot enforce this. A member's agent cannot exceed their role, even in Automatic mode. Do not offer these capabilities where isolation cannot be verified.

## Proposed acceptance checks

1. Keep two VPS hosts active with identical session names. Disconnect one and confirm the other still streams output. Switch repeatedly and count wrong destinations, cross-host credential reuse and duplicate requests. All three counts must be zero.
2. Invite two members to Studio. Confirm each gets a distinct session with the same model and can resume only their own history. Changing a conversation ID or workspace in a request must not reveal another member's data or existence.
3. Decline or expire an invitation, try a second redemption, and request access from a different device. No unauthorized device gains a grant. After a revoked member reconnects, no cached approval is accepted.
4. Start simultaneous requests near the configured allowance. Enforce the limit without double charging or routing through a different provider. Test with a simulated provider before using any billable route.
5. Revoke a member with an active stream. Verify server-side denial of access and status disclosure for any remote task that could not be stopped. Preserve the owner's personal session and the other member's conversation.
6. Restore a backup in isolation. Ensure revoked identities and spent invitations do not regain access. Distinguish restored history from lost live processes.
7. Give Bima Agent access to one project with no Terminal grant. Confirm that Citra stays on Chat. Deny access to another project and to an unapproved model. Expire Bima's grant during an outstanding approval. Confirm the old approval cannot authorize work after a renewal.
8. Reduce a member's usage allowance or remove Terminal access while two devices are connected. Verify that the VPS applies the same restrictions on both. A stale device must not launch new work.
9. Share Bima's selected snapshot with Citra. Confirm that she sees only the approved version and cannot submit an approval, open his project, view a later message or access his credentials. Ayu's owner dashboard reveals no private content. Cancel an unfinished share and confirm no recipient gains access.
10. Revoke the share during use, remove a recipient, then reconnect an offline device. Confirm that a fresh read is refused, the original remains private and unrelated grants are unchanged. Keep any retained offline copies visible as a privacy limitation.

**[UNDECIDED]** Choose retention, deletion and export rules for originals and shared snapshots, workspace service requirements, member identity recovery, quota units and group size targets. No server, credential, conversation or real share has been created.
