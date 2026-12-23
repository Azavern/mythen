# Android stability, Windows desktop and iOS support

[Documentation](../README.md) · Discovery notes · Updated 2026-12-24 ([DEC-014](../decisions/DEC-014-exclude-flutter.md)) · [UNTESTED] product behavior

Use the same tasks and device for every candidate. A development environment check does not establish platform support. See the [decision index](../decisions/README.md) for the scope of owner choices.

The first milestone is stable personal use on a physical Android phone. Compare framework candidates on Windows using the same Android tasks. Verify that a user can move between sessions on two hosts while one command is running and another is waiting for input. Collaboration follows personal stability.

## Candidate stacks

### Tauri 2, Rust and a web terminal

A Rust SSH client such as [russh](https://docs.rs/russh/latest/russh/struct.Channel.html) can request a pseudo-terminal, start a shell and send size changes. [Tauri channels](https://v2.tauri.app/develop/calling-frontend/#channels) provide a path for ordered output to the web view. [Mobile plugins](https://v2.tauri.app/develop/plugins/develop-mobile/) can bridge to Swift and Kotlin where platform APIs are required.

Prototype xterm.js touch input and selection before committing. [An upstream issue](https://github.com/xtermjs/xterm.js/issues/5377) reports specific interaction problems. Verify the chosen version and both web views. Limit which native operations terminal content can reach.

### Excluded candidate: Flutter and Dart

Flutter and Dart are permanently excluded from Mythen for both Phase 01 feasibility trials and production builds under [DEC-014](../decisions/DEC-014-exclude-flutter.md) and [CR-001](../change-requests/CR-001-exclude-flutter-from-shortlist.md). Do not prototype, test, or evaluate Flutter or Dart dependencies for this project.

### Swift and Kotlin

Native interfaces give each platform direct control over the text input system, accessibility and lifecycle. They require two UI implementations and a way to keep behavior consistent. [SwiftTerm](https://github.com/migueldeicaza/SwiftTerm) is an iOS candidate. The [Termux terminal view](https://github.com/termux/termux-app/blob/master/terminal-view/src/main/java/com/termux/view/TerminalView.java) is an Android reference. Check [license requirements](https://github.com/termux/termux-app/blob/master/LICENSE.md) for every component before reuse.

## Proposed comparison on identical tasks

Start the comparison on the available Android phone. Use native Kotlin as the reference baseline and compare Tauri 2 on the same input and output sequence. Flutter and Dart are excluded under [DEC-014](../decisions/DEC-014-exclude-flutter.md). Record the phone model, OS, keyboard, web view where applicable, CLI version, network and build type. Repeat relevant checks on each additional platform before claiming support.

1. **Open two sessions.** Show host, workspace and a distinct name for each. Switch while output is streaming. Confirm that a pending paste and key modifiers cannot migrate between sessions.
2. **Type on a small screen.** Compose accented text, emoji and non-Latin input. Test Ctrl+C, Ctrl+D, arrows, Esc, Tab, a hardware keyboard and a multiline paste. Keep the cursor visible as the keyboard appears.
3. **Read long output.** Scroll back, select text, copy a path and return to live output. Test full-screen terminal programs, color changes, long lines and wide characters. Measure memory during sustained output.
4. **Change the viewport.** Rotate the phone and resize the terminal. Confirm that the remote application receives the new dimensions and that the next keystroke lands in the intended prompt.
5. **Use assistive technology.** Test VoiceOver and TalkBack with controls and new output. Give users a way to pause announcements. Check large text, contrast, focus order and states that remain clear without color.
6. **Interrupt the connection.** Switch networks and reopen after app termination. Record how long it takes to resume input once a usable route exists. Separate remote latency from local keyboard response.

Compare observed input latency, dropped bytes, memory growth, battery use, reconnection time and maintenance cost. A single misrouted input or duplicated approval disqualifies a candidate until corrected. Set performance thresholds after measuring a baseline on agreed target devices.

## Switching between sessions on Android

**Decision.** Offer a grouped panel, quick tabs and a persistent list. All three expose the same sessions and preserve controller ownership. The proposed menu path is **Settings → Appearance → Session switcher**. The initial layout remains open.

**Proposed default.** Use the grouped panel on first launch. Remember a manual selection on the current device across restarts. Do not change layouts automatically as hosts connect or disconnect. Always display the active host and session, even if the terminal keyboard covers part of the screen.

**Proposed example.** Jakarta has a test terminal and a Codex session waiting for input. Singapore has a separate terminal for the model runtime. The user must be able to identify the destination of their next keystroke on a small phone, even when the keyboard is visible.

| Layout | How to switch | Main tradeoff |
| --- | --- | --- |
| Grouped picker | Open the session list and select a session under its VPS. | Leaves more space for terminal output and scales to several hosts. Requires an extra tap. |
| Quick tabs | Tap a named session in a row above the terminal. | Fast for a few sessions. Many tabs need an overflow list. |
| Persistent list | Read the host, task and status of each visible session and tap the desired row. | Makes concurrent work easy to monitor but leaves fewer lines for the terminal. |

**Proposed checks.** With the keyboard open, switch to a session that needs input, then return to the first terminal. Preserve the pending request, draft, scroll position and keyboard modifiers separately. Switching views must never send a command or approval. Repeat with identical names on different hosts and a disconnected session.

**Changing a layout while working.** Begin with the grouped panel, switch to quick tabs, then to the persistent list. Keep input bound to the same session identity. Resize the terminal if the available space changes. Preserve unsent text, view position and per-session state. Do not restart the process, select a different host or accept a pending request.

**Proposed acceptance checks.** Exercise all six directed switches among the three layouts in both languages. Include a long server name, many tabs, a disconnected host, a pending paste and a session waiting for approval. Reopen Settings after a restart to verify the last choice. Check that each layout can reach every session with a screen reader.

### Language and accessibility

**Decision.** Release in Indonesian and English. The proposed starting language follows the device where supported, with a manual choice. Keep translatable content separate from executable text. Use the same action identifiers for both languages. A translation must never modify a host name, shell argument, API field, model identifier, user draft, original error or model reply.

**Proposed fallback.** If the device has no supported language, start in English and offer both languages immediately. Let users return to the device preference. Evaluate [Android per-app language preferences](https://developer.android.com/guide/topics/resources/app-languages) and [configuration changes](https://developer.android.com/guide/topics/resources/runtime-changes) with the selected framework.

**Proposed verification.** Switch languages while an agent awaits approval, during a guide and during terminal output. Check that the same host, session, draft, cursor, pending action and step remain selected. Confirm no extra network action or setup command occurs. Check text wrapping, large fonts, screen reader labels, error explanations and long server names. Record the screen and language of any missing translation.

## Where commands and models run

- **The user's Windows PC.** After Android is stable, the desktop app will let the user run tools on that PC or connect to a VPS. A local tool may contact an external provider. A local model can process the request on the PC itself.
- **Another computer on the user's network.** It can be a remote host if the phone can reach it. This shares the VPS connection model but adds network discovery and availability questions.
- **A model on the user's VPS.** This is in scope, including guided installation on a fresh host. Run capacity checks on the server. The phone controls setup and shows results. Evaluate memory, storage, compute and licensing for each model.
- **A model on the Android phone.** This is a later Chat feature. [LiteRT-LM for Android](https://developers.google.com/edge/litert-lm/android) is one candidate for running compatible model files. Validate it on a real phone before selecting an engine. This feature makes no promise that desktop CLIs run on Android.
- **A CLI running inside the phone app.** This requires separate feasibility work. The [Tauri shell plugin](https://v2.tauri.app/plugin/shell/) limits its mobile support to opening URLs. [Android execution restrictions](https://developer.android.com/about/versions/10/behavior-changes-10) and store policies also affect executables downloaded after installation.

**Release decision.** The initial Android experience uses the VPS. Keep on-device Chat out of the first personal release and prepare the architecture for it now. Schedule it after VPS operation is stable. Its order relative to Windows and iOS is open. Accessing a private PC from the phone remains a separate use case.

**Proposed verification.** Use a model the user supplies or explicitly chooses to download. Show its license, size and destination. On a supported phone, test a fresh exchange in airplane mode after setup. Measure memory use, response time, heat, battery use and effects on concurrent sessions. Never forward a local conversation to another host automatically. Check available resources before downloading.

### Preparing for local Chat without adding it to the first release

**Proposed design.** Bind every conversation to its execution location, model, history location and available capabilities. A change of destination requires an explicit user choice. Keep the model runtime and download manager out of the initial Android package. Test the location selector with a simulator during development.

**Example.** A user chats with Ollama on a VPS and loses connectivity. Keep that conversation on the original VPS. In a later release the user could open a new conversation on the phone using an installed model. No previous messages, credentials or paid requests should move automatically. If the phone lacks a compatible model, explain the limitation without initiating a download.

**Proposed privacy controls.** Store device-only history separately from VPS history. Show how to remove a model without losing private messages. Explain the effects of clearing a conversation, deleting a model, reinstalling the app and changing phones before the user takes action.

## Development without new spending

**Decision.** Keep incremental spending at IDR 0 during development. The owner has a Windows PC and an Android phone. Prioritize stability on Android. Revisit store enrollment and publication expenses before a public release.

**Android.** Use [Android Studio on Windows](https://developer.android.com/studio/install) and the [physical phone](https://developer.android.com/studio/run/device) for keyboard, background, power and network tests. Use the [Android Emulator](https://developer.android.com/studio/run/emulator) for additional configurations if available. A single handset cannot establish support across the full Android range.

**iOS.** The project outline still includes iOS. Access to a compatible Mac and iPhone is unconfirmed. Check [Xcode requirements](https://developer.apple.com/xcode/system-requirements) when that hardware becomes available. An [Apple Account with a Personal Team](https://developer.apple.com/help/account/basics/about-your-developer-account/) allows limited personal testing. Keep iOS builds, simulator results and real device results separate and unverified until each test runs.

**Testing boundary.** Use a local test host, synthetic terminal traffic, fake approvals and sample model responses for repeatable checks. Record these separately from real SSH connections, device tests, actual CLI authentication and model inference. Mark unsupported or unavailable live checks as untested. Do not enroll in a trial that can incur charges as a development dependency.

### Windows development environment

**Observed.** A read-only check found Android Studio, its bundled Java compiler, Android SDK platforms, build tools and ADB. Git, Node.js and npm are available from the shell. No software was installed, no phone was queried and no build was run.

**Still to check.** The shell could not locate Rust, Cargo or the SDK manager (Flutter was also absent and is excluded under [DEC-014](../decisions/DEC-014-exclude-flutter.md)). The default Android SDK location did not contain the NDK or command-line tools directories. Check custom locations and the requirements of the selected stack before installing anything. Tool discovery alone does not establish build readiness.

### Proposed Android stability checks

Use a disposable workspace. Start two independent terminal sessions on host A and one on host B. Give one session on each host the same display name. Record the target, test input identifier and number of times each remote process received that input. Keep prompts and secrets out of logs.

1. **Input isolation.** Stream output in A1, keep A2 at a prompt and leave B1 awaiting a decision. Switch views with a paste pending, rotate the phone and dismiss the keyboard. Verify that every input reached its intended session once and B1 received no approval.
2. **Recovery.** Lock the phone, interrupt the network, then reopen the app after termination. Try Wi-Fi and mobile data when the host is reachable from both. Confirm which sessions survived. An unreachable host, an ended process and a pending decision need distinct states.
3. **Uncertain delivery.** Interrupt a request after sending it but before the reply arrives. Reconnect and compare the remote record. Reject any duplicate, automatic consent or unsupported claim of success.
4. **Usable first session.** Try setup, simulation, skip and replay. Check that replay preserves the active workspace. Verify a first model reply separately from tutorial completion and simulated responses.
5. **Loss of one host.** Interrupt host A while B1 remains reachable. Confirm that B1 still accepts input for its own task, both A sessions show their connection state and reconnecting to A does not restart a job or submit a draft.
6. **Recover the right session.** End one remote process while disconnected. Keep another alive. Reopen the app and verify the surviving process by identity, mark the ended process accurately and require a decision before opening a replacement.

**Proposed release rule.** Any crash, wrong destination, duplicate execution, unauthorized approval or lost saved configuration in these cases blocks expansion until fixed and retested. Record device and OS coverage, repetition counts and failures. Agree on a wider test matrix after measuring the first phone.

### Proposed checks before enabling collaboration

Start with an existing personal installation. Record host settings, private conversation identifiers and active session identifiers. Upgrade in a disposable environment. Confirm that no invitation, network listener, workspace membership or history transfer appears until the owner opts in.

Use an owner and two distinct test identities to run the [shared workspace checks](workspaces.md). Repeat the personal scenarios after revocation and after stopping the workspace service. Do not label simulated identities as physical device coverage.

## Windows desktop after Android

**Decision.** Provide both a remote VPS session and local execution on Windows. A desktop user can begin with a project on their own computer without SSH, a VPS purchase or a Mythen account. They supply the CLI, model or provider access and approve each guided setup step.

**Feasibility.** [Tauri](https://v2.tauri.app/start/prerequisites/) documents Android and Windows development, including Rust, C++ build tools and WebView2 for Windows. Native Windows desktop options can also be evaluated alongside Kotlin's Android baseline. Flutter and Dart are excluded under [DEC-014](../decisions/DEC-014-exclude-flutter.md). Android behavior takes priority in the comparison.

**Proposed design.** Share rules for host identity, session state, provider capabilities, setup approvals and recovery. Keep secure storage, terminal input, lifecycle and window management specific to each platform. Validate shortcuts, text selection, resizing, multiple windows and packaging independently on Windows.

**Example.** A coding agent awaits approval on Android. A Windows client could connect to the same VPS with its own key and open a separate session. It must never answer the phone’s request automatically. If the VPS cannot verify exclusive control, keep the sessions independent. Sharing a live task across devices needs a separate design and test.

**Proposed local session.** Select **This PC**, choose a workspace and preview the shell, account, working directory, tool and model destination. Run each setup check only after approval. Keep the host visible in the tab and on every consent prompt. A different target opens a separate session. Pending input, approvals and credentials stay with their original target.

### Windows compatibility to verify

**Native Windows first.** [Codex](https://developers.openai.com/codex/windows/) documents a Windows CLI and sandbox. [Claude Code](https://code.claude.com/docs/en/setup) documents native Windows and Windows Subsystem for Linux (WSL). [Antigravity CLI](https://antigravity.google/docs/getting-started/?tab=cli) provides Windows installation steps. Validate each CLI separately in Terminal and Agent. A successful command line launch establishes no structured approval capability.

**Model on the PC.** [Ollama for Windows](https://docs.ollama.com/windows) is a candidate for local inference. Check available space, memory, GPU compatibility and the selected model before downloading. Verify that the runtime is using an installed model on this PC. A local service address alone does not prove where inference occurs.

**Optional WSL.** Avoid requiring a Linux installation for native tools. If offered, treat each WSL distribution as a separate environment with its own paths and credentials. Show the selected environment before installing or launching anything. Never silently change environments when a tool is missing.

### Proposed desktop tests

1. **Local and remote isolation.** Open identically named workspaces on the PC and VPS. Run an approved test in one, then verify that the other workspace, session and credentials are unchanged.
2. **Connection failure.** While local output continues, disconnect the VPS. Prevent pending remote commands from moving to the PC. If an external provider is unreachable, show that fact without changing the selected model.
3. **Local inference.** After a local model is installed, test a fresh reply with outbound provider access unavailable. Confirm the model ran on the PC. Separate the result from a CLI launched on Windows that uses a cloud model.
4. **Desktop lifecycle.** Close a tab, close the app and restart Windows in separate runs. Warn before stopping an active local task. Record which processes and histories survived. Never infer that an old transcript is a live process.

**[UNTESTED]** These are design checks. Windows terminal input, permissions, storage, CLI sign-in, structured controls and actual model performance require tests on the target system. Desktop use does not require turning the PC into a server for a phone.

## Store review questions

**Apple.** Review [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/) sections 2.1, 2.5.2, 4.2.7, 4.7 and 5.1.2 against the actual feature set. Explain where commands run and what personal data can reach a third-party AI service. Obtain the necessary permissions before sharing. The treatment of a terminal and a client dedicated to specific remote software needs review.

**Google Play.** Check the [executable code policy](https://support.google.com/googleplay/android-developer/answer/16559646?hl=en), [reviewer access](https://support.google.com/googleplay/android-developer/answer/15748846?hl=en) and [AI-generated content rules](https://support.google.com/googleplay/android-developer/answer/13985936?hl=en). If classified as an AI content generator, plan for restricted-content safeguards and in-app reporting. Determine how reports can be received without a Mythen backend.

**Reviewer access.** Explore a full demonstration with synthetic sessions, documented entry steps and no real customer credentials. Confirm each store accepts the proposed review route. Seek prior approval where Apple requires it. A mocked session cannot establish live SSH or provider compatibility.

**[NEEDS VERIFICATION]** Minimum OS versions, additional device coverage, supported local environments, distribution channels and store acceptance remain open. No prototype or submission has been made.
