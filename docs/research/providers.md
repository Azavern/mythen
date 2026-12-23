# Provider access and first response

[Documentation](../README.md) · Discovery notes · 2026-12-23 · [UNTESTED] product behavior

Use these branches when drafting the setup screens. Check the installed version and the provider's current rules before offering each path. See the [decision index](../decisions/README.md) for the scope of owner choices.

The first Android release runs Terminal, Agent and Chat through the selected VPS. Collaboration adds invited access to a workspace on its owner's VPS. Windows adds local execution. A later Android release adds local Chat on compatible phones. Check the tool, destination and permissions for each route.

## How the three modes use provider access

The same provider may offer a CLI, an agent integration and a separate model API. Make the tool, model, destination and billing method visible where available. Never assume that signing into a vendor CLI authorizes independent API calls for Chat.

**Invited members.** A shared service configuration can point to a model running on the owner's VPS or a provider project that permits the intended use. Keep each member's individual login and history separate. Never give a member control of the owner’s authenticated CLI. See the [shared workspace design](workspaces.md) for access checks and provider restrictions.

### Terminal

Run an installed command-line interface (CLI) on the selected host. Use the original tool’s own account or key flow. A developer can also install a generic client for compatible endpoints. A guided recipe for every third-party client remains optional.

The [LLM client](https://llm.datasette.io/en/stable/other-models.html) supports a request to a custom endpoint using a named key. Its one-off endpoint command avoids logging the prompt and response in LLM. [Other LLM commands](https://llm.datasette.io/en/stable/logging.html) have different logging behavior. Check the installed version before showing a guide.

Support only the operations tested for that endpoint. A text reply alone says nothing about tool execution, streaming, image inputs, history or permission prompts.

### Agent

The developer selects an existing agent and workspace on the selected host. A supported integration supplies structured messages, tool activity, changes and approval requests. Show the capabilities actually available. If a tool only exposes a terminal, offer Terminal and explain which Agent features are unavailable. Reading arbitrary terminal output cannot establish a trustworthy approval request.

#### Agent autonomy

**Decision.** Users choose an autonomy level the connected agent can enforce. Strict, Balanced and Automatic are example labels. Balanced is a proposed starting point where risky actions can require confirmation. Each installation step still needs its own approval. The setting leaves Chat and commands typed in Terminal unchanged.

**Shared workspaces.** The proposed initial grant is Chat only. Agent requires a separate grant. The selected autonomy level cannot expand the member's model list, project access, usage limit or access period. A member who can supervise an agent does not automatically receive an interactive shell.

**Proposed behavior.** A user asks the agent to fix a failing test. Before the task begins, show the workspace, active agent, effective permission level and which actions might proceed without further questions.

| Level | Example behavior for the same repair |
| --- | --- |
| Strict | Ask before editing a file or running a command. Explain any additional prompts for reading files. |
| Balanced · proposed default | Allow routine work within verified project boundaries. Ask before risky changes such as deleting project data or sending private code to a new destination. |
| Automatic | Use the agent’s supported automation for eligible work within the displayed limits. Required safety checks and outstanding permission requests still apply. |

**Availability.** Treat each level as a promise about what the user will experience. Verify the provider, version, account restrictions, sandbox and applicable rules. If the requested behavior cannot be enforced, explain the limitation and offer a verified stricter option. Do not silently grant broader permissions or use a bypass flag to simulate Automatic.

**Provider differences.** [Codex](https://developers.openai.com/codex/agent-approvals-security) separates technical restrictions on execution from when approval is requested. [Claude Code](https://code.claude.com/docs/en/permission-modes) distinguishes permission modes, including automated review. [Antigravity ACP](https://antigravity.google/docs/ide/extensions/acp/) exposes session modes subject to runtime availability. Check its [tool permissions](https://antigravity.google/docs/permissions/) as well. Similar names alone do not establish equivalent protections.

**Pending decisions and disconnects.** Keep the original request tied to its agent, project and session. A change of level cannot authorize a pending action retroactively. On disconnect, leave the action pending if the agent permits it, or report expiry or denial. Never treat silence as consent. Revalidate the request before enabling an answer after reconnecting.

**[UNTESTED]** Exercise each supported level with an isolated sample project. Include allowed and denied edits, an action outside the workspace, existing permission rules, unsupported modes, cancellation and an interrupted approval. Verify that changing one session never expands permissions on another.

### Chat

The user selects a configured model and sends a message in Mythen. Use the selected host and authorized model endpoint. Keep Chat free of shell, file and agent tools. A model’s suggested command is ordinary text. Sending it to a terminal would require a separate user action.

**Decision.** Provide interactive Chat setup for OpenAI, Anthropic, Google Gemini and Ollama. Also let experienced users configure an OpenAI-compatible API. A working CLI sign-in does not prove that a separate Chat API is available or paid for.

**Custom connection.** Let the user enter a service address, model name and credentials if required. Display where the request starts. A loopback address on the VPS refers to that VPS even when the user is holding a phone. In a Windows session using **This PC**, it refers to that PC. A model running inside Android will have a separate local choice.

**Proposed safeguard.** Show the destination before saving a custom address or sending a test. Use credentials assigned to that destination only. Do not reuse a CLI login or forward an existing key after a destination change. If the test fails, leave the current profile intact.

**Proposed separation.** Opening Chat from an agent workspace starts with no project files, terminal output or agent history attached. If a user shares a selection, preview the exact text and recipient before sending. Keep credential references tied to the chosen provider and endpoint. The personal Chat retention controls apply to saved Mythen history. Separate provider and CLI records remain outside those controls. Transfer between modes remains open.

#### Proposed guided setup for Chat

1. **Select a host and route.** Show the VPS or PC name, then the four guided choices and **Custom API**. Explain who processes the prompt and who may charge for it. Keep the user's existing profiles available.
2. **Connect the selected service.** For a hosted provider, open its official setup instructions, explain the required API access and let the user select a credential on the execution host. For Ollama, offer an existing runtime or the installation guide below. Never request an unrelated cloud login.
3. **Choose a model.** List accessible models when the service supports listing. Otherwise, accept a model identifier and explain where to find it. Do not send snippets, files or conversation history as part of discovery.
4. **Confirm a single test.** Preview a harmless text prompt, model, destination and possible charge. Request approval before sending. A skipped test leaves the profile unverified. A successful test requires a complete response from the intended connection. Opening Chat must not resend it.
5. **Explain failures.** Distinguish an unreachable host, invalid credential, unauthorized model, incompatible response, rate limit and interrupted stream. Offer a targeted correction. Never retry a request with a different provider on the user's behalf.

#### Proposed interfaces to validate

- **OpenAI.** Use [Responses](https://developers.openai.com/api/docs/guides/text) for a text request. Confirm that the chosen API project can use the selected model independently of Codex.
- **Anthropic.** Use [Messages](https://platform.claude.com/docs/en/api/messages/create). Verify API access and any usage limits separately from Claude Code.
- **Google Gemini.** Follow [Gemini text generation](https://ai.google.dev/gemini-api/docs/text-generation). Show the chosen API project and model where available. Keep Antigravity account login separate.
- **Ollama.** Use the installed runtime’s [Chat API](https://docs.ollama.com/api/chat). Verify an installed local model and local processing before describing the route as self-hosted.
- **Custom API.** Start with the [Chat Completions](https://developers.openai.com/api/reference/resources/chat/subresources/completions/methods/create) text format. Preview the final request address to catch duplicated path segments. Verify streaming and cancellation independently. [Ollama](https://docs.ollama.com/api/openai-compatibility) and [Anthropic](https://platform.claude.com/docs/en/cli-sdks-libraries/libraries/openai-sdk) document compatibility limits.

**Proposed destination checks.** Require HTTPS with certificate validation for external services. Keep explicitly selected local runtimes separate from arbitrary remote URLs. Reject embedded credentials, unapproved destinations and redirects. Review [OWASP guidance on validating destinations](https://cheatsheetseries.owasp.org/cheatsheets/Server_Side_Request_Forgery_Prevention_Cheat_Sheet.html) before implementing custom connections.

**[UNTESTED]** Test all five routes with simulated responses first. Include a host change during setup, a rejected key, a failed stream, a working text-only service and a redirect to a different origin. Confirm that no existing key, approval or message reaches the changed destination. Record live results separately under the development budget.

## First launch and replay

**Agreed behavior.** On first launch, let the user choose a path before entering credentials. Both guided paths advance through taps on relevant controls and allow skipping at any step. Offer the tutorial automatically only at the beginning. Keep replay available after completion or dismissal. Restarting the tutorial changes only the tutorial step.

- **Start setup.** Configure a VPS in the first Android release. Choose an AI tool, a hosted model or a model running on the VPS. Collaboration adds **Join a workspace**. Windows adds **This PC**. On-device Chat will come to compatible Android devices later. Verify a real response separately from tutorial completion.
- **Try simulation.** Let the user practice with a fictional VPS, provider and response. This path requires no infrastructure, account or payment. Keep the simulation visibly labeled throughout.
- **Skip.** Open the normal workspace immediately. Keep all setup controls accessible and preserve any changes the user already made.

### Proposed interaction

Highlight one task at a time. After **Start setup** on Android, offer **I need a VPS** and **I already have a VPS**. Add **Join a workspace** in the collaboration release. That branch skips rental and server administration. Verify the host, membership, cost and privacy notice before connecting. Keep the same choices available outside the tutorial.

During a manual replay, use a practice copy of the screens with clearly labeled sample values. Preserve the underlying view, selection, draft and running sessions. Never reuse real secrets, run a command, start authentication or submit a paid request when replay starts. Let the user leave practice before making a real change.

Keep the first-launch decision separate from setup progress. A skipped tutorial tells the app to stop offering automatic guidance. It does not mark the VPS as reachable, the tool as installed or the provider as verified. Returning from a browser sign-in should return to the same pending step if it remains valid.

### Mobile interaction and accessibility

Follow [Android onboarding guidance](https://developer.android.com/design/ui/mobile/guides/patterns/onboarding) and review the [Apple onboarding guidelines](https://developer.apple.com/design/human-interface-guidelines/onboarding). Keep Skip reachable on every step. State what will be kept when the user leaves. Make the highlighted target reachable with a screen reader and announce progress and errors without reading sensitive values. See [WCAG status messages](https://www.w3.org/WAI/WCAG22/Understanding/status-messages.html).

When a browser temporarily takes focus, preserve only the step and opaque references needed to find the pending session. Avoid saving authorization URLs, codes, keys, tokens or terminal output as tutorial progress. Check restoration on [Android](https://developer.android.com/topic/libraries/architecture/saving-states) and [iOS](https://developer.apple.com/documentation/uikit/restoring-your-app-s-state) after process termination.

### Proposed acceptance checks

| Given | When | Then |
| --- | --- | --- |
| A fresh installation | Mythen opens | Start setup, Try simulation and Skip are available before connection or sign-in. |
| A user chooses Start setup | They tap a highlighted control | Guide the corresponding real setup action. Verify each result independently. |
| A user chooses Try simulation offline | They complete all steps | Use only examples. Issue no network requests and leave real provider access unverified. |
| A user chooses Skip immediately | They open the app again | Show the normal workspace with manual setup available. |
| A user finishes practice | They choose to start real setup | Request real details explicitly. Carry over no demo host, credential or success status. |
| A partially configured VPS | The user skips, closes and reopens Mythen | Saved choices remain. The guide stays closed and unfinished checks stay unverified. |
| The user finished or skipped the guide | They select Replay tutorial | The first interactive step appears without starting a real connection. |
| Two active sessions and a draft | The user exits or finishes a replay twice | The same sessions, draft and selected view remain available. No real provider request is issued. |
| A real sign-in is interrupted | The user returns to Mythen | Recover the matching session or explain how to restart sign-in. Do not replay an old authorization code. |

**Proposed handoff.** At the end of practice, offer **Start setup** and **Open workspace**. Clear sample state on exit. Require a deliberate choice before entering live setup. Never treat a simulated success as a real connection or carry sample values into live settings.

## Approval for each live setup step

**Agreed behavior.** Mythen explains each guided step and displays the proposed command and its effect before the user presses **Run**. Approval covers only the step shown. The user handles sign-in and credentials. Starting setup, completing a previous step or skipping the tutorial cannot authorize later commands.

### Example with a missing Codex CLI

1. **Check the VPS.** Preview which prerequisites the check reads. After approval, report which checks succeeded and whether the CLI was found.
2. **Install Codex.** If the CLI is absent, show the source, destination, requested privileges and expected changes. Wait for a separate approval. If the user declines, leave the VPS unchanged by this step and keep manual setup available.
3. **Verify installation.** Show the result of the installer. If verification needs another command, offer it separately. Do not start login on the user's behalf.
4. **Sign in.** Let the user choose the method and explicitly start the official flow. Do not expose a key or a browser code in the preview or logs.
5. **Test the model.** Show the selected provider, sample message and potential charge. Send only after explicit approval for this request. A declined test leaves model access unverified.

### Proposed safeguards and acceptance checks

- **No approval.** Given a displayed step, when the user waits, leaves, skips or cancels before execution, no command is sent. The guide retains previously completed changes.
- **One action.** Given an approved step, when the user taps Run twice, send it once. Disable submission while its outcome is pending. Never bundle an unrelated installation, permission change or paid test into the step.
- **Changed target.** If the host, account, command, privilege or destination changes, discard pending consent and show a new preview.
- **Lost connection.** If the phone disconnects after submission, show an unknown outcome. Reconnect to the intended host, inspect available evidence and offer a separately approved status check if needed. Never replay the install automatically. If installation is already complete, offer the next step. If another attempt is needed, request fresh approval.
- **Scope.** These checks govern live setup only. Setup always requires step-by-step approval, including when Agent autonomy is Automatic. The Agent autonomy settings above govern work inside an agent session.

## Proposed setup journey

**Host choice on Windows.** Offer **This PC**, **VPS** and **Join a workspace**. For **This PC**, skip rental and SSH. For a shared workspace, follow the [invitation flow](workspaces.md). Show the host, workspace and model destination. Keep the same approval and verification rules. See [Windows compatibility and desktop tests](platforms.md).

1. **Prepare a host.** Guide a first-time user through [choosing and preparing a VPS](connections.md). If they already have a VPS, skip the purchase steps. Show the host, account and trust check before asking for provider access.
2. **Check prerequisites.** With permission, inspect the system, architecture, available memory, installed command and version. Match the tested guide for Ubuntu LTS or Debian Stable. For another Linux distribution or an unknown image, offer manual setup through SSH. A user may skip detection. Never print secret environment values.
3. **Select a tool.** Show the vendor source and intended installation location. Reuse a compatible installation. If missing, explain the changes, permissions and rollback, then wait for the user to approve that installation step.
4. **Identify where the request goes.** Show the runtime, model, destination and potential costs. For an external provider, confirm the active billing method. For self-hosted inference, show which VPS will run the model. Never switch routes silently.
5. **Authenticate when required.** Use the official flow for the selected tool or model repository. Return to the original session after browser login. For a public model running entirely on the VPS, skip unrelated cloud account prompts.
6. **Test with permission.** Preview a short synthetic prompt such as “Reply with READY.” Explain that this can incur charges. Use an empty workspace with no project context and no tool permissions where supported. Allow the user to skip the request.
7. **Show what succeeded.** Distinguish an installed binary, configured credentials and a model response. A skipped or inconclusive check stays unverified. Offer to open that session or start an independent one.

**Proposed success condition.** A first-time user can explain who runs the model, identify potential costs, select a reachable VPS and obtain a real answer on the intended route after approving the test. Track simulated, skipped and inconclusive results separately. Record provider sign-up delays separately from time spent in Mythen.

## Vendor-specific branches

### OpenAI Codex CLI

Check the [Linux installation](https://developers.openai.com/codex/cli) first. The [Codex authentication guide](https://developers.openai.com/codex/auth) documents device-code login with `codex login --device-auth`. The beta flow may require account or workspace settings. If unavailable, show the documented alternative or offer a different credential path the user chooses.

API key login uses `codex login --with-api-key` with the secret provided through standard input. Usage is charged to the API account. Tell the user where the CLI stores credentials and treat any file-backed token as sensitive. A signed-in CLI alone cannot confirm access to a selected model.

### Anthropic Claude Code

Check the [platform requirements](https://code.claude.com/docs/en/setup), including the documented 4 GB RAM minimum. Use the [official sign-in flow](https://code.claude.com/docs/en/authentication) from the interactive CLI. If the browser displays a code, return it to the correct terminal. For an API key, check whether `ANTHROPIC_API_KEY` is available without showing its value, then follow the CLI prompt and organization policy.

Keep the published binary intact and its authentication choices available. Anthropic restricts third-party Claude.ai login and routing requests through a user's subscription. Review the [current terms for integrating Claude Code](https://code.claude.com/docs/en/legal-and-compliance) before distributing guided installation or deeper integration.

### Google Antigravity CLI

Use the [CLI installation instructions](https://antigravity.google/docs/getting-started/?tab=cli) for `agy`. On a host without a browser, [Google documents](https://antigravity.google/docs/install/?tab=cli) `agy login --no-browser` to obtain a URL and return the authorization code to that CLI. Use a separate `agy login --status` check for account login.

For the [Gemini API path](https://antigravity.google/docs/gemini-api/), the CLI needs `modelProvider` set to `gemini` and `GEMINI_API_KEY` available. Supplying the variable alone leaves the default sign-in mode active. In key mode, signing out does not unset the key. Explain how to remove the configuration and revoke the key separately.

Google permits supported interfaces to its unmodified CLI. The [Antigravity FAQ](https://antigravity.google/docs/faq/) restricts token use outside the runtime, entitlement sharing and conversion of the harness into a raw model proxy.

## Running a model on the user’s VPS

**Agreed scope.** Starting with a VPS that has no model software installed, guide the user through a capacity check, runtime installation, model selection, download and a first response generated on the selected machine. Support an existing installation without overwriting it. Each live step requires the user’s approval.

### Guided installation with Ollama

1. **Check capacity before downloading.** Inspect the OS, architecture, available RAM, disk space, running workloads and any [supported GPU and drivers](https://docs.ollama.com/gpu). Check GPU memory separately. Evaluate a CPU path where feasible. Explain uncertainty when a model is close to the available limits.
2. **Check for an existing runtime.** Confirm the running version, installed models and whether other sessions use the service. If it is missing, use the [official Linux installation guide](https://docs.ollama.com/linux). Preview software sources, privileged changes and service startup behavior. Do not restart a busy service automatically.
3. **Keep the endpoint private.** The [local API](https://docs.ollama.com/api/authentication) generally requires no authentication. Keep it on VPS loopback and reach it through an authenticated private connection. Never instruct a beginner to open the model port to the internet. A shared host requires an additional local access review.
4. **Check where inference runs.** For the local-only path, use the [Ollama cloud setting](https://docs.ollama.com/faq) and verify its effect. If the user needs a change to an existing service, explain its impact on other users, cloud models and web search before asking for approval. Never silently route a failed local prompt to a provider.
5. **Choose a model.** Show the publisher, model name and exact variant, license, download size, intended use and estimated capacity. Explain why a smaller model may be preferable. Distinguish disk space from working memory and leave headroom for the OS and other sessions.
6. **Approve the download.** Display the source and potential storage or traffic costs. Report [download progress](https://docs.ollama.com/api/pull). After an interruption, inspect local state first. Confirm [model identity](https://docs.ollama.com/api/tags) and [model details](https://docs.ollama.com/api-reference/show-model-details) before proceeding.
7. **Ask for one test response.** Send a short approved prompt through the [Chat API](https://docs.ollama.com/api/chat) without project data or tools. Check for a completed, nonempty response, the intended model and matching local runtime activity using the [running models API](https://docs.ollama.com/api/ps). If evidence is incomplete, say which check failed.
8. **Open Chat.** Show the selected VPS and model. A user may change models deliberately. Do not overwrite existing provider profiles or treat successful text generation as approval to run tools.

### Worked example and boundaries

For a small Chat test, [Qwen3 0.6B](https://ollama.com/library/qwen3:0.6b) is one candidate. The listing shows a 523 MB download. This figure is not a RAM requirement. Longer [context](https://docs.ollama.com/context-length) and [concurrent requests](https://docs.ollama.com/faq) can increase memory demand. Recheck the exact model variant and license before offering a download.

A working Chat model may still be unsuitable for Agent. Verify [tool calling](https://docs.ollama.com/capabilities/tool-calling), the installed agent’s supported connection, context needs and permissions separately. The [Codex integration](https://docs.ollama.com/integrations/codex) is a candidate for evaluation. Installation downloads and external agent tools can use the network even when model inference stays on the VPS.

### Proposed acceptance checks

- **Insufficient disk or memory.** Explain the limiting resource. Offer a smaller compatible variant, a lower workload or a return to model selection. Do not purchase capacity, remove other models or switch to a paid provider automatically.
- **Runtime already serving another session.** Preserve its configuration and workload. Defer disruptive changes until the operator can review them.
- **Interrupted download.** Show the observed state on reconnect. An unfinished model never receives a ready label. Require a fresh decision before trying again.
- **Local-only verification.** In a controlled test after downloading the model, block outbound model-service traffic while preserving the phone connection. Require a successful local reply. Verify that a failed local request produces no remote retry.
- **Separate agent check.** A model without verified agent support remains available for Chat. Explain the missing capability before enabling Agent.

**[UNTESTED]** These are proposed checks. Hardware compatibility, actual memory needs, response time, deployment on both mobile platforms and end-to-end privacy still require live testing.

## Recovery and verification proposals

- **Expired browser code.** Restart the official flow for the same host and CLI. Discard stale codes and offer a way back to the terminal.
- **Key rejected or access denied.** Separate an invalid key, missing model entitlement and organization policy. Never switch to a different account automatically.
- **Rate or budget limit.** Explain the provider response and give the user control of the next request. A retry may incur costs.
- **VPS disconnected during a request.** Reconcile the remote session first. Show an unknown result if delivery cannot be confirmed. Avoid automatically resending a prompt.
- **Provider changed.** Reconfirm the destination before attaching a credential. Never reuse a key for a new host or endpoint by default.
- **Remove access.** Explain the separate effects of forgetting a phone profile, clearing a VPS credential and revoking a key or account session at the provider.

Use aliases and masked input. Keep secrets out of command arguments, history, terminal transcripts, analytics and diagnostic exports. The [OpenAI guidance on key safety](https://help.openai.com/en/articles/5112595-best-practices-for-api-key-safety) warns against deploying keys in mobile clients. Disclose that a provider may still receive prompts, project context and tool output from the user's own CLI.

**[UNTESTED]** Verify Android with a real VPS first. Test the Windows desktop against a VPS and with local tools separately. Collect independent iOS evidence when available. Capture client version, authentication mode, redacted result, interrupted-login recovery and evidence of the intended billing path. Never record a real key, code or token.
