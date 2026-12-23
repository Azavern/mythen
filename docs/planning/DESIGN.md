# Mythen · Interaction and visual design

| Version | Date | Status | Owner |
| --- | --- | --- | --- |
| 0.8 | 2026-12-23 | Approved at revision `5271fce` against [blueprint 0.8](BLUEPRINT.md) | Product owner |

## 1. Principles and tone

Keep the execution target visible, including while the keyboard is open. Separate the action, destination and consequence. Use plain language for uncertainty and reversible choices. The interface must never present an unobserved result as a success. This document proposes the starting visual system for review.

## 2. People and context

Use the [PRD personas](PRD.md). A beginner needs explanations before paying for a VPS. A developer needs fast switching with one hand. A workspace member needs clear boundaries on who can read data. Preserve the original tool output while translating application guidance.

**Review path.** Begin on a phone with no accounts, then repeat on a populated phone with two hosts whose sessions are both named Build. Cover a successful setup, a deliberate refusal and a lost result. Check the cost, execution location, model destination and history choice before sending real data. All screen descriptions are [UNTESTED] proposals.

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

**Color use.** Use foreground, accent, warning and danger on the background or surface of the same theme. Pair an icon with a text label for lock, offline, pending, stale and failed states. Use surface text on a filled accent control only after checking the actual pairing. Avoid relying on a faint surface change as the only focus indicator. The terminal can render user-selected colors. Offer a readable text view without changing the original bytes.

**Typography and density.** Keep navigation and consent text in scalable system type. Reserve monospace for commands, fingerprints and output. Allow wrapping or accessible horizontal inspection of long opaque values. A shortened address must have an in-place way to reveal and compare the entire target. Never truncate away the only distinguishing part of a destination.

## 4. Components and states

| Component | Default | Hover or focus | Disabled | Error | Loading | Empty |
| --- | --- | --- | --- | --- | --- | --- |
| Host selector | Host, account and status | Visible outline and spoken name | Locked | Explain failed trust | Previous status with timestamp | Add host |
| Session row | Tool, host and task state | Announce full target | Read-only during recovery | Show uncertainty | Reconnecting | Open session |
| Setup action | Purpose, effect, target and masked preview | Focus on action label | Prerequisite missing | Correct one step | Disable double-submit | Choose a route |
| Approval card | Origin, action and scope | Separate approve and deny | Stale or revoked | Refresh live state | Await confirmation | No pending actions |
| Composer | Target and draft | Caret and target announced | No write authority | Retain draft safely | Show cancellation state | Describe permitted input |
| Share sheet | Recipients and exact content | Identify selected recipient | Empty selection | Preserve safe selection | Send once | No members available |
| Destination summary | Execution host, account, mode and lifetime | Read the full target and freshness | No verified connection | Block changed identity | Show last observation | Choose a host |
| History selector | Current location and effect | Announce the selected store | Existing thread has a fixed location | Offer safe save recovery | Check access | Choose before sending |
| Notification route | Host and generic event categories | Explain who receives alerts | No verified source | Show pending deactivation | Await server confirmation | Offer optional pairing |
| Destructive action | Name the exact object and effect | Return focus to the safe choice | Stale target or missing authority | Report what remains unknown | Disable repeat submission | Hide when nothing qualifies |

Hover is supplementary on desktop. Mobile must expose every operation through touch and assistive navigation. Do not disable the explanation of a disabled control.

## 5. Layout and responsive behavior

| Available width | Proposal | Keyboard behavior |
| --- | --- | --- |
| Below 600 dp | One full-height session, grouped sheet as initial proposal | Keep host label and special-key row visible. Resize the PTY after layout settles |
| 600 to 839 dp | Optional persistent list with a flexible content pane | Collapse secondary detail first |
| 840 dp or wider | Session list, active content and optional task detail | Preserve keyboard focus and controller identity |

Support grouped panel, quick tabs and persistent list at all sizes. A narrow persistent list can use a compact scrollable strip. Keep a reachable overflow control. Truncate long names visually only when the user can inspect the full identity. New alerts must never steal selection.

**Terminal input.** Offer Esc, Ctrl, Alt, Tab, arrows and a hardware keyboard path. Keep modifier state scoped to one session and announce sticky keys. Support selection, explicit copy, buffered scrollback and jump to latest output. Preview multiline paste with the full target. Confirm delivery separately from adding a final newline. Resize without a process restart.

**Responsive checks.** Use [Android window size classes](https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes) as a starting point. Check 599, 600, 839 and 840 dp of usable width, a short landscape window, split screen, a long host name, 200 percent text and an open input method. Reserve room for system bars and the keyboard. When space runs out, collapse secondary panels and let details scroll. Keep the active destination and a path to cancel reachable. Changing layout never changes the writer or starts another session.

### 5.1 Compact phone example

The diagram shows the reading order for a synthetic example. Session names collide deliberately. The waiting request on A is an indicator only.

```text
Sessions      B / developer      Connected
Build         Terminal           Persistent
────────────────────────────────────────────
Last observed output from B
… earlier output available …

A / Build · Agent needs input        Review
────────────────────────────────────────────
Esc   Ctrl   Alt   Tab   ←   ↑   ↓   →   …
System keyboard for B
```

**Review** opens A without forwarding B's keystrokes or paste buffer. Show the request in a dedicated panel with project, intended effect, destination and freshness. If space is limited, keep the title and safe exit visible and make the complete proposal scrollable. A keyboard submission or notification tap cannot approve. After dismissal restore focus to the previous session only if the original target remains valid.

## 6. Screen map and journeys

```mermaid
flowchart TD
  U01[UI-01 Welcome] -->|Live| U02[UI-02 VPS guide]
  U01 -->|Skip| U06[UI-06 Sessions]
  U01 -->|Practice| P[Isolated walkthrough]
  P -->|First practice ends| U06
  P -->|Replay ends| R[Restore previous view and draft]
  U06 -->|Add host| U02
  U02 --> U03[UI-03 Host and trust]
  U03 --> U04[UI-04 Setup step]
  U04 -->|Inspect result| U09[UI-09 Provider]
  U09 -->|Review a live step| U04
  U04 -->|Decline or pause| U06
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
  U06 -. later .-> U13[UI-13 Workspace]
  U13 --> U14[UI-14 Sharing]
  U06 -->|Lock from any protected view| U10[UI-10 Lock]
  U10 -->|Unlock and recheck| R
  R -->|Unavailable or revoked| U06
```

The two label columns contain proposed Android string test values. Run each case once with English resources and once with Indonesian resources. Verify equivalent effects, screen-reader names and disabled explanations. UI-13 and UI-14 remain later work.

| ID | Screen and essential behavior | Failure or exit | Sample label · en | Sample label · id | Walkthrough in both locales |
| --- | --- | --- | --- | --- | --- |
| UI-01 | Choose Start setup, Try simulation or Skip before any sign-in | Do not reopen automatically after completion or dismissal | `Skip` | `Lewati` | Skip once. Relaunch with the tutorial dismissed. No credential request or new host |
| UI-02 | Explain VPS purpose, plan cost, account security and recovery console. Accept an existing server | Leave and resume after an external purchase without buying twice | `Use an existing VPS` | `Gunakan VPS yang ada` | Leave procurement, then return with an existing host. No repeat purchase |
| UI-03 | Select host, key or password, port and account. Verify fingerprint before login | Block a changed identity. On Windows also offer This PC | `Verify server identity` | `Verifikasi identitas server` | Change the fingerprint. No key or password is sent. Focus moves to the comparison |
| UI-04 | Present one proposed action, target, effect, masked input, risk and recovery | Decline stops progression. Unknown results require inspection | `Approve this step` | `Setujui langkah ini` | Decline the next step, change its target and return. A new preview is required |
| UI-05 | Use the interactive shell with visible host and session | Show read-only or disconnected state. Never feed a draft to another session | `Review paste` | `Tinjau teks yang ditempel` | Rotate with a paste preview, then cancel. No clipboard content reaches either host |
| UI-06 | Choose Terminal or Agent session lifetime and see it in every switcher layout | Preserve selection and drafts. Revalidate pending approvals before enabling input | `Check session` | `Periksa sesi` | Switch all layouts with two Build labels. The full host and controller remain distinguishable |
| UI-07 | Show real agent progress, available autonomy, changes and pending requests | For terminal-only tools explain missing features and offer Terminal | `Review request` | `Tinjau permintaan` | Refresh an expired request. No decision can be submitted for it |
| UI-08 | Select a model. Show the processing destination and the history location separately. Keep Chat tool-free | Distinguish interrupted replies from failed saves. Retrying a save must not send the prompt again | `Retry save` | `Coba simpan lagi` | Fail a history write after receiving text. Only the original store is retried, never the model |
| UI-09 | Configure CLI, API, custom endpoint or self-hosted model. Verify a reply | Show prerequisite, account, quota, compatibility or capacity errors separately | `Test connection to model` | `Uji koneksi ke model` | Cancel a potentially billed test. No request starts. A partial reply never marks setup complete |
| UI-10 | Lock and resume a verified context | Unlock must never send input, sign in or accept a pending action | `Unlock Mythen` | `Buka kunci Mythen` | Unlock from a waiting approval. No input, sign-in or decision occurs |
| UI-11 | Show verified activity, event time, connection state and notification settings | Remain usable without notification permission. Recheck stale events before showing any session action | `Last observed` | `Terakhir terpantau` | Open a resolved alert. Show the refreshed outcome without an approval button |
| UI-12 | Language, appearance, session layout, Chat history location and limits, backup, app lock, help and replay | Replay preserves the return location. Donating never affects access | `Replay tutorial` | `Ulangi panduan` | Open practice during a draft, change a sample control and exit. Preserve the original draft and location |
| UI-13 | Create workspace, invite, edit permissions, expire and revoke | Show only server-enforced options and warn about administrator access | `Review member access` | `Tinjau akses anggota` | Later workspace. Revoke a mode while open. The server rejects the next affected operation |
| UI-14 | Preview a private conversation and choose exactly what to share and with whom | No recipient preselected. Cancel without publishing anything | `Review recipients` | `Tinjau penerima` | Later workspace. Preview a single recipient and cancel. Nobody receives access |
| UI-15 | Create an encrypted backup or restore a selection. Preview counts, exclusions and conflicts | Cancel safely. On failure keep existing data intact and explain the recovery path | `Review restore` | `Tinjau pemulihan` | Try a damaged archive, then a valid partial restore. Existing data stays protected and no account connects automatically |
| UI-16 | Manage Android alerts and optional Telegram setup separately | Show disabled, setup incomplete, test sent, verified, unavailable or deactivation pending. Keep Activity accessible | `Confirm receipt` | `Konfirmasi penerimaan` | Pair a private destination and confirm one approved test. Revoke offline and inspect pending deactivation |

### 6.1 Interactive onboarding

1. Let a user choose the real guide, simulation or direct entry. Label practice throughout.
2. Explain one highlighted control at a time and let the person operate it. Keep Back, Skip and an accessible description available. Move focus to the current action.
3. For a live action, show the exact target and masked preview. Wait for approval. Render the observed result before offering the next step.
4. Show a first model response with route and billing context. In simulation, label it as a sample.
5. Offer **Help → Replay tutorial** as a proposed entry. Use a practice copy on replay, then let the person explicitly switch to live setup. Leaving practice restores the previous view and draft.

#### From an empty workspace to the first answer

| Step | What the person can do | What ends the step |
| --- | --- | --- |
| UI-01 · Choose | **Start setup**, **Practice** or **Skip**. Selecting a sample animates only the relevant control when motion is enabled. Each highlight has an accessible name, instruction, progress and exit | The person operates the highlighted control. A timer never advances a step. Dismissal suppresses automatic replay |
| UI-02 · Get a host | Compare an existing VPS with obtaining one independently. Explain storage, memory, recurring charges and the recovery console before the person leaves the app | Return with the address and account. Preserve a safe checkpoint on cancellation. No Mythen checkout or provisioning |
| UI-03 · Connect | Select account, key or interactive password. Expand the full fingerprint and compare it outside this connection | Trust, authentication and permission are shown separately. If identity differs, explain the mismatch and stop before login |
| UI-04 · Prepare | Inspect a single privileged action with its target, consequences, required permissions, masked data, expected result and recovery. A user may decline the optional helper | Show completed, failed or uncertain. If declined, list each capability still available on the host. Do not repeat completed work after returning |
| UI-09 · Choose access | Show separate cards for an installed CLI, hosted model API, custom API and a model on this VPS. Each states where requests go, who supplies access and potential charges | Sign-in, model readiness and verified response are separate states. Give a specific next action for missing permissions, storage, credentials or connectivity |
| UI-05, UI-07 or UI-08 · Try it | Preview a sample input. In live mode the person approves one request. In practice the response remains visibly labeled as sample data | Mark an unstructured CLI observation as user-confirmed. Show verified completion only for a matching structured result. Incomplete text keeps the test open |

**Branch details.** For Codex, Claude Code or Antigravity, keep the provider's own sign-in in its original tool. Explain when only Terminal is available. For a hosted or custom API show the exact destination and the model name before asking for access. For Ollama distinguish reusing an existing installation from a new install, a download and the test. Offer a smaller model when capacity is insufficient. Never assume a user with a CLI login also has a funded API account.

**Replay during work.** Keep the real session outside the sample state. A real event may update its own Activity count but cannot advance a practice step. Back closes only the current overlay first. Exiting practice restores selection, scroll, draft and focus if still authorized. On revocation return to Sessions with a reason. A switch into live setup asks the user to choose a real host and inspect the next action anew.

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

#### A decision on A while typing on B

1. Select B, type a draft and leave the keyboard open. When A requests approval, show a waiting indicator and announce it once without reading the proposed command. Do not transfer focus, paste state or sticky modifiers.
2. Open A explicitly. Place focus on a summary of host, project, operation and last observation. Explain the effective autonomy level. Show unsupported levels with reasons. Provide distinct **Deny** and **Approve once** actions with no preselected decision. Allow **Back** without submitting either.
3. If the connection is lost, replace actionable controls with a timestamp and **Check session**. Reconnect B first. A remains stale until its own controller and current request are verified. A second view can only return to the controlling view.
4. Reopen a still-current request and deny it once. Disable duplicate taps until the result is known. Show **Decision recorded** only after acknowledgment. Confirmed task completion is a separate status. If the process was replaced, offer **Start a new session** separately.
5. Repeat with a split view and a hardware keyboard. Confirm that rotation and switching layouts never answer a permission prompt, submit a draft or start another process.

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

### 6.7 Later workspace access

UI-13 previews owner, host identity, allowed modes, services, folders, limits, expiry and administrator visibility before joining. No control claims a right the server cannot enforce. A denied or expired invitation reveals no private data. Changing rights shows affected sessions and waits for host confirmation. When revoked, block further input and hide restricted content immediately on observation.

UI-14 starts with no selected recipient. Show the author, exact content, selected recipients and scope in a preview. A workspace owner has no automatic transcript access through the app. Keep sharing disabled until an explicit selection is valid. Cancellation sends nothing. [UNDECIDED] Define expiration, treatment of copied content and revocation before displaying those promises.

## 7. Accessibility

Target WCAG 2.2 AA where applicable and Android accessibility guidance. Validate the complete experience on the reference phone.

- [ ] All interactive controls have a name, role, state and logical focus order. Test with TalkBack and a hardware keyboard.
- [ ] Aim for at least 48 dp touch targets, 4.5 to 1 normal text contrast and 3 to 1 for large text and key graphical indicators.
- [ ] Review critical tasks at 200 percent text. Preserve escape, confirmation and recovery actions.
- [ ] Provide a navigable text alternative for terminal content. Group output announcements and let users pause them.
- [ ] Verify both locales, color-independent statuses and reduced motion. Check every transition between layouts.

**Palette check.** Calculate relative luminance for each opaque color and compare the four foreground roles with both background roles in the same theme using the [WCAG contrast method](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html). At the proposed values the lowest ratio is 6.70 to 1 in light mode and 9.39 to 1 in dark mode. These values cover the 16 specified combinations only. Recheck composited overlays, disabled styling, text selection, focus rings, terminal palettes and physical displays separately.

**Device walkthrough.** Follow [Android accessibility testing guidance](https://developer.android.com/guide/topics/ui/accessibility/testing). Traverse each screen in reading order, then reverse it. Announce meaningful changes once. On dialog close restore focus to the opener when safe. With 200 percent text and TalkBack, complete setup, recovery and denial without dragging or relying on a color, a timeout or a gesture alone. A terminal text alternative must let a reader pause new output, review history and resume without sending input.

## 8. Content and feedback

| Situation | Example English copy | Primary action |
| --- | --- | --- |
| Empty workspace | Connect your first server or try a practice session. | Add server |
| Command outcome unknown | The connection ended before this server confirmed the command. Check the session before trying again. | Check session |
| Fingerprint changed | The server identity changed. Compare the fingerprint with your server console before signing in. | Review identity |
| Replay | Practice from the beginning. Your connections and existing work will stay as they are. | Start practice |
| No API access | This model needs separate API access. Your CLI session is still available. | Review options |

Start with the supported device language and allow a manual choice. Evaluate [Android language preferences](https://developer.android.com/guide/topics/resources/app-languages) for the selected API levels. Use separate strings for actions and explanations. Translate guidance while preserving raw commands, flags, output and provider names. Review Indonesian and English for equal meaning around cost, consent and destructive operations.

| Meaning | English test value | Indonesian test value |
| --- | --- | --- |
| Uncertain send | `Delivery is unknown. Check the session before sending again.` | `Status pengiriman belum diketahui. Periksa sesi sebelum mengirim lagi.` |
| Possible charge | `Your provider may charge for this test.` | `Penyedia layanan dapat mengenakan biaya untuk pengujian ini.` |
| Failed history write | `Reply received. Saving failed. Retry saving only.` | `Jawaban diterima. Riwayat gagal disimpan. Coba simpan ulang saja.` |
| Waiting for revocation | `The VPS has not confirmed this change. Alerts may continue.` | `VPS belum mengonfirmasi perubahan ini. Notifikasi mungkin masih terkirim.` |
| Practice | `Practice uses sample data. Your VPS stays unchanged.` | `Latihan memakai data contoh. VPS Anda tidak berubah.` |

Place user-supplied names in isolated, individually labeled fields. Do not concatenate translated sentences around a command. Use locale-aware time, quantities and plurals for app content. A language switch preserves identifiers, sample commands, provider output, input focus and unfinished work.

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
| 0.8 | 2026-12-23 | Added two-locale walkthroughs for all 16 screens, distinct replay exits, first-reply branches, safe focus across hosts, shared access and contrast checks. |

## 11. References

- [Android accessibility guidance](https://developer.android.com/guide/topics/ui/accessibility/apps) and [WCAG 2.2](https://www.w3.org/TR/WCAG22/)
- [Layout and device research](../research/platforms.md), [setup branches](../research/providers.md) and [traceability](../traceability.md)
