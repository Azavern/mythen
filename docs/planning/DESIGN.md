# Mythen · Interaction and visual design

| Version | Date | Status | Owner |
| --- | --- | --- | --- |
| 0.7 | 2026-12-23 | Draft for review | Product owner |

## 1. Principles and tone

Keep the execution target visible, including while the keyboard is open. Separate the action, destination and consequence. Use plain language for uncertainty and reversible choices. The interface must never present an unobserved result as a success. This document proposes the starting visual system for review.

## 2. People and context

Use the [PRD personas](PRD.md). A beginner needs explanations before paying for a VPS. A developer needs fast switching with one hand. A workspace member needs clear boundaries on who can read data. Preserve the original tool output while translating application guidance.

## 3. Proposed design tokens

[ASSUMPTION] Start with the system theme and a manual choice. Test contrast, focus and readability on the target phone before freezing colors.

| Role | Light | Dark | Use |
| --- | --- | --- | --- |
| Background | #F7F9FC | #10151D | Page |
| Surface | #FFFFFF | #192332 | Panels and sheets |
| Foreground | #172333 | #F1F5FA | Main text |
| Accent | #005A69 | #83E4EC | Focus, selected host and links |
| Warning | #884000 | #FFCA82 | Unknown result or cost |
| Danger | #AE1638 | #FFB3C1 | Revoke or remove |
| Type | 16 sp body, 20 sp title | Same | System font and scalable monospace terminal |
| Spacing and radius | 4, 8, 12, 16, 24 dp | Same | 12 dp sheet radius, 0 dp terminal edges |
| Elevation and motion | 0 and 4 dp, 160 ms | Same | Overlays only. Remove transitions with reduced motion |

```json
{"spacingDp":[4,8,12,16,24],"minimumTouchDp":48,"bodySp":16,"terminalSp":14,"transitionMs":160}
```

## 4. Components and states

| Component | Default | Hover or focus | Disabled | Error | Loading | Empty |
| --- | --- | --- | --- | --- | --- | --- |
| Host selector | Host, account and status | Visible outline and spoken name | Locked | Explain failed trust | Previous status with timestamp | Add host |
| Session row | Tool, host and task state | Announce full target | Read-only during recovery | Show uncertainty | Reconnecting | Open session |
| Setup action | Purpose, effect, target and masked preview | Focus on action label | Prerequisite missing | Correct one step | Disable double-submit | Choose a route |
| Approval card | Origin, action and scope | Separate approve and deny | Stale or revoked | Refresh live state | Await confirmation | No pending actions |
| Composer | Target and draft | Caret and target announced | No write authority | Retain draft safely | Show cancellation state | Describe permitted input |
| Share sheet | Recipients and exact content | Identify selected recipient | Empty selection | Preserve safe selection | Send once | No members available |

Hover is supplementary on desktop. Mobile must expose every operation through touch and assistive navigation. Do not disable the explanation of a disabled control.

## 5. Layout and responsive behavior

| Available width | Proposal | Keyboard behavior |
| --- | --- | --- |
| Below 600 dp | One full-height session, grouped sheet as initial proposal | Keep host label and special-key row visible. Resize the PTY after layout settles |
| 600 to 839 dp | Optional persistent list with a flexible content pane | Collapse secondary detail first |
| 840 dp or wider | Session list, active content and optional task detail | Preserve keyboard focus and controller identity |

Support grouped panel, quick tabs and persistent list at all sizes. A narrow persistent list can use a compact scrollable strip. Keep a reachable overflow control. Truncate long names visually only when the user can inspect the full identity. New alerts must never steal selection.

**Terminal input.** Offer Esc, Ctrl, Alt, Tab, arrows and a hardware keyboard path. Keep modifier state scoped to one session and announce sticky keys. Support selection, explicit copy, buffered scrollback and jump to latest output. Preview multiline paste with the full target. Confirm delivery separately from adding a final newline. Resize without a process restart.

## 6. Screen map and journeys

```mermaid
flowchart TD
  U01[UI-01 Welcome] -->|Live| U02[UI-02 VPS guide]
  U01 -->|Skip| U06[UI-06 Sessions]
  U01 -->|Practice| P[Isolated walkthrough]
  P --> U06
  U02 --> U03[UI-03 Host and trust]
  U03 --> U04[UI-04 Setup step]
  U04 --> U09[UI-09 Provider]
  U09 --> U06
  U06 --> U05[UI-05 Terminal]
  U06 --> U07[UI-07 Agent]
  U06 --> U08[UI-08 Chat]
  U06 --> U11[UI-11 Activity]
  U11 --> U16[UI-16 Notifications]
  U12 --> U16
  U06 --> U12[UI-12 Settings and help]
  U12 -->|Replay| P
  U12 --> U15[UI-15 Backup and restore]
  U15 -->|Review imported profiles| U03
  U06 --> U13[UI-13 Workspace]
  U13 --> U14[UI-14 Sharing]
  U10[UI-10 Lock] -->|Unlock and recheck| U06
```

| ID | Screen and essential behavior | Failure or exit |
| --- | --- | --- |
| UI-01 | Choose Start setup, Try simulation or Skip before any sign-in | Do not reopen automatically after completion or dismissal |
| UI-02 | Explain VPS purpose, plan cost, account security and recovery console. Accept an existing server | Leave and resume after an external purchase without buying twice |
| UI-03 | Select host, key or password, port and account. Verify fingerprint before login | Block a changed identity. On Windows also offer This PC |
| UI-04 | Present one proposed action, target, effect, masked input, risk and recovery | Decline stops progression. Unknown results require inspection |
| UI-05 | Use the interactive shell with visible host and session | Show read-only or disconnected state. Never feed a draft to another session |
| UI-06 | Choose Terminal or Agent session lifetime and see it in every switcher layout | Preserve selection and drafts. Revalidate pending approvals before enabling input |
| UI-07 | Show real agent progress, available autonomy, changes and pending requests | For terminal-only tools explain missing features and offer Terminal |
| UI-08 | Select a model. Show the processing destination and the history location separately. Keep Chat tool-free | Distinguish interrupted replies from failed saves. Retrying a save must not send the prompt again |
| UI-09 | Configure CLI, API, custom endpoint or self-hosted model. Verify a reply | Show prerequisite, account, quota, compatibility or capacity errors separately |
| UI-10 | Lock and resume a verified context | Unlock must never send input, sign in or accept a pending action |
| UI-11 | Show verified activity, event time, connection state and notification settings | Remain usable without notification permission. Recheck stale events before showing any session action |
| UI-12 | Language, appearance, session layout, Chat history location and limits, backup, app lock, help and replay | Replay preserves the return location. Donating never affects access |
| UI-13 | Create workspace, invite, edit permissions, expire and revoke | Show only server-enforced options and warn about administrator access |
| UI-14 | Preview a private conversation and choose exactly what to share and with whom | No recipient preselected. Cancel without publishing anything |
| UI-15 | Create an encrypted backup or restore a selection. Preview counts, exclusions and conflicts | Cancel safely. On failure keep existing data intact and explain the recovery path |
| UI-16 | Manage Android alerts and optional Telegram setup separately | Show disabled, setup incomplete, test sent, verified, unavailable or deactivation pending. Keep Activity accessible |

### 6.1 Interactive onboarding

1. Let a user choose the real guide, simulation or direct entry. Label practice throughout.
2. Explain one highlighted control at a time and let the person operate it. Keep Back, Skip and an accessible description available. Move focus to the current action.
3. For a live action, show the exact target and masked preview. Wait for approval. Render the observed result before offering the next step.
4. Show a first model response with route and billing context. In simulation, label it as a sample.
5. Offer **Help → Replay tutorial** as a proposed entry. Use a practice copy on replay, then let the person explicitly switch to live setup. Leaving practice restores the previous view and draft.

### 6.2 Switching and recovery

Open two sessions named Build under different hosts. Receive a request in one while editing the other. Highlight the waiting session with text and an icon. Preserve keyboard focus until the user switches. On return from a network loss, verify the request again. Show the last observed time if verification fails.

#### Session lifetime in UI-06

Show the host and tool above **Persistent** and **Temporary** when starting a session. Preselect Persistent when supported. Keep the effective mode visible alongside connection state. When the route cannot reattach, explain the temporary fallback and offer a deliberate choice. Never convert a running session by switching views.

| Situation | Suggested wording or action |
| --- | --- |
| Persistent session | Work can continue on this VPS after you disconnect. Usage charges may continue. |
| Temporary session | A disconnect may end this session. Mythen may be unable to reconnect to it. |
| Disconnect | Leave the remote task running when supported. Explain the risk for temporary sessions |
| End session | Show the specific server and task. Explain the scope of the stop before confirmation |
| Stop status unknown | We lost contact before the server confirmed the stop. Check the session before trying again. |
| Original session missing | The original session is no longer available. Offer a separate action to start a new session |

Use separate labels for session lifetime and Chat history. Choosing a temporary terminal is not a promise that its CLI keeps no logs.

### 6.3 History choices

Before the first send, display a selector in Chat and explain each option. Show the specific host name when VPS storage is selected. Use separate labels for the model provider and history so users can see that a request may leave the device even in temporary mode.

| Option | Example guidance |
| --- | --- |
| VPS · selected by default | You can reopen saved chats from another authorized device. The server administrator may have access. |
| This device | To move this chat to another phone, include it in an encrypted backup and restore it there. |
| Temporary | Mythen discards this chat and its draft when you end it or the app process stops. The provider and server may keep separate records. |

[ASSUMPTION] Offer the preference under Settings → Chat history and a choice for each new thread. When the preference changes, explain that existing conversations remain where they were saved. Show “Reply received. History could not be saved.” separately from “No reply received.” Offer a save retry only if it cannot repeat the model request.

### 6.4 Personal history limits

Offer separate controls for **Time limit** and **Storage limit** under Chat history. Each switch has its own value, unit and enabled state. Let the user turn both off. Identify the current store by device or VPS name. Explain that temporary mode has no saved history to manage.

[ASSUMPTION] Start with both limits off. Display the last measured usage and time of measurement. Provide an accessible summary in text alongside any usage bar.

**Cleanup mode.** In UI-12, select **Ask every time** by default. Show the store, affected conversations and estimated space before each removal. Offer **Cancel** and **Delete selected chats**. Cancelling or leaving the screen keeps the history intact. Confirming once leaves the mode unchanged.

Offer **Automatic cleanup** as a separate choice. Before enabling it, explain which store and limits it covers and that future eligible batches will be removed without another prompt. Keep **Ask every time** available on the same screen. Changing a limit by itself must never turn on automatic cleanup.

| Situation | Proposed guidance |
| --- | --- |
| Both limits off | No history limit is active. Available space still depends on this device or server. |
| Overlap | One conversation is over 30 days old. Removing it would reduce usage from 120 MB to 95 MB, below your 100 MB limit. |
| Selected VPS unavailable | This estimate is out of date. Reconnect to check the affected conversations. |
| Active chat exceeds the limit | An active conversation still takes more space than the limit. Review it after the session ends. |

### 6.5 Backup and restore

Provide two actions in **Settings → Backup and restore**. The following flow is proposed for Android.

1. **Create backup.** Present separate choices for Settings, VPS profiles and Local Chat history. Show counts and the destination. Leave local chats unchecked initially. Disable export when nothing is selected.
2. **Review contents.** Explain that credentials and temporary chats are excluded. Tell users to review messages for private text they may have pasted themselves. Explain how to keep the file and unlocking secret available after losing the phone.
3. **Restore backup.** Open a user-selected file, unlock it and validate it before showing its contents. Let the user choose from the available categories. Show what would be added, kept or skipped. Do not preselect a destructive replacement.
4. **Finish.** Show actual counts. Offer a separate action to verify a host and configure credentials. Opening the result never starts a connection or resends a prompt.

| Situation | Example text |
| --- | --- |
| Wrong passphrase or damaged archive | We could not open this backup. Check the file and passphrase. Your existing data is unchanged. |
| Existing profile | A profile with this name already exists. Review both addresses before continuing. |
| Successful restore | Your profiles are on this phone. Verify each server and set up sign-in before connecting. |

In both languages, announce selection counts, validation failures and completion to assistive technology. Keep sensitive entries out of spoken status summaries.

### 6.6 Notifications

Show **Activity** regardless of permission state. Request [Android notification permission](https://developer.android.com/develop/ui/views/notifications/notification-permission) where required when the user chooses device alerts. If denied, explain how to change the setting later without repeatedly interrupting work.

Keep **Telegram** off initially. Under **Settings → Notifications**, show the selected VPS and eligible event types. Provide a practice path using sample messages and a live [step-by-step guide](../research/connections.md). Preview the exact generic message and recipient before sending a test. Only a confirmation in Mythen can complete setup.

| State | Suggested text | Action |
| --- | --- | --- |
| No server event source | This tool cannot report events while Mythen is closed. | Review supported setup |
| Waiting for test | Check your private chat. Did the test message arrive? | Confirm receipt or cancel |
| Recipient changed | Verify the new destination before sending any alerts. | Verify recipient |
| Host offline during deactivation | The server has not confirmed the change. Alerts may continue. | Reconnect or review token revocation |

Do not show approval actions on an Android notification or Telegram message. On return, unlock Mythen and fetch the current session state. If the request has already been resolved, explain that no further decision is needed.

## 7. Accessibility

Target WCAG 2.2 AA where applicable and Android accessibility guidance. Validate the complete experience on the reference phone.

- [ ] All interactive controls have a name, role, state and logical focus order. Test with TalkBack and a hardware keyboard.
- [ ] Aim for at least 48 dp touch targets, 4.5 to 1 normal text contrast and 3 to 1 for large text and key graphical indicators.
- [ ] Review critical tasks at 200 percent text. Preserve escape, confirmation and recovery actions.
- [ ] Provide a navigable text alternative for terminal content. Group output announcements and let users pause them.
- [ ] Verify both locales, color-independent statuses and reduced motion. Check every transition between layouts.

## 8. Content and feedback

| Situation | Example English copy | Primary action |
| --- | --- | --- |
| Empty workspace | Connect your first server or try a practice session. | Add server |
| Command outcome unknown | The connection ended before this server confirmed the command. Check the session before trying again. | Check session |
| Fingerprint changed | The server identity changed. Compare the fingerprint with your server console before signing in. | Review identity |
| Replay | Practice from the beginning. Your connections and existing work will stay as they are. | Start practice |
| No API access | This model needs separate API access. Your CLI session is still available. | Review options |

Start with the supported device language and allow a manual choice. Use separate strings for actions and explanations. Translate guidance while preserving raw commands, flags, output and provider names. Review Indonesian and English for equal meaning around cost, consent and destructive operations.

## 9. Icons, illustrations and assets

Use original or appropriately licensed assets and record provenance. Pair a host icon with its name and a status label. Reserve a lock for local access protection and use a distinct share symbol for recipient selection. No final logo, typeface bundle or provider trademark permission has been chosen.

## 10. Change History

| Version | Date | Change |
| --- | --- | --- |
| 0.1 | 2026-12-23 | Proposed screen inventory, responsive terminal behavior, replay and accessibility checks. |
| 0.2 | 2026-12-23 | Added history choices, privacy guidance and a distinct save error in Chat. |
| 0.3 | 2026-12-23 | Added independent limit controls and proposed usage previews. |
| 0.4 | 2026-12-23 | Separated a one-time cleanup confirmation from the automatic setting. |
| 0.5 | 2026-12-23 | Added UI-15, category selection, conflict preview and post-restore sign-in. |
| 0.6 | 2026-12-23 | Added the session lifetime selector, disconnect and stop copy, and recovery states. |
| 0.7 | 2026-12-23 | Added UI-16 for independent notification controls and guided Telegram verification. |

## 11. References

- [Android accessibility guidance](https://developer.android.com/guide/topics/ui/accessibility/apps) and [WCAG 2.2](https://www.w3.org/TR/WCAG22/)
- [Layout and device research](../research/platforms.md), [setup branches](../research/providers.md) and [traceability](../traceability.md)
