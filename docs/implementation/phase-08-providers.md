# Phase 08 · Provider guides and first response

| Period | Status | Commit range or PR | Planning versions |
| --- | --- | --- | --- |
| 2026-12-27 review | Partial | `6610181..fba8bc8` and integration changes | Roadmap 0.2, Blueprint 0.9, Guidelines 0.3, PRD, Security and Design 0.8 |

## 1. Goal and scope

[Phase 08 plan](../planning/phases/08-providers.md) · [Matrix](../traceability.md) · [Candidate verification](phase-11-personal.md)

Guide first use from host choice to a verified response (FR-004). Keep personal use independent of an installed Mythen helper (FR-010), offer Chat presets (FR-020) and plan a model on the VPS (FR-022).

## 2. What was built

| Component | Source | Behavior under review | Requirement | Evidence |
| --- | --- | --- | --- | --- |
| SETUP / LINK | `MainActivity.kt`, `ui/SshScreens.kt` | Users can bring an existing host, verify its identity and open a work surface. SSH supplies the transport. | FR-004, FR-010 | UI-02, UI-03 and UI-09 source review |
| CHAT | `chat/ProviderClients.kt`, `chat/AndroidChatController.kt` | Checks the requested origin, model, approval and completion state for a one-off test. | FR-020, SEC-003 | `ChatAndProvidersTest` |
| HOST | `chat/VpsModelPlanner.kt`, `chat/ChatScreens.kt` | Inspects architecture, memory, free disk and Ollama state. Offers separate download and reply steps on a prepared host. | FR-022, SEC-006 | Planner capacity and reuse fixtures |

## 3. Deviations

Runtime installation and service administration are manual. The controller requires a new inspection before allowing the current pending model step. A manual CLI observation is separate from a completed Chat response or a verified Agent channel.

## 4. Reproduction

From the repository root on Windows, use the cached [Android toolchain](../../AGENTS.md) and Gradle wrapper. To isolate the synthetic cases, run the following selection.

```powershell
.\gradlew.bat :core:test --offline --no-daemon --tests "*ChatAndProvidersTest" --tests "*LiveSshAgentRunnerTest"
```

## 5. Verification evidence

The 2026-12-27 01:24 UTC JUnit reports contain 11 shared Chat cases and 5 SSH Agent cases with no failures, errors or skips. The [Phase 07](phase-07-chat.md) totals include the same Chat suite. The following table describes fixture contracts. It supplies no evidence of current provider availability.

| Route in `ProviderClients.kt` | Expected evidence | Reject or leave incomplete |
| --- | --- | --- |
| OpenAI Responses | Completed response with text | Interrupted output |
| Anthropic Messages | Text with `end_turn` | Limit or tool-only response |
| Gemini `generateContent` | Selected candidate with text and `STOP` | Blocked or empty result |
| Custom compatible Chat | Approved origin and model, normal stop | Redirect or mismatch |
| Ollama `/api/chat` | Local completion for the selected model | Missing runtime or partial reply |

[UNTESTED] Repeat on a fresh and a prepared VPS without a helper. Record the actual version, signed-in account scope, credential source, observed serving model if known, removal procedure and charge boundary for each authorized test. See the [provider research](../research/providers.md) for references to revalidate.

## 6. Security checks

SEC-002, SEC-003, SEC-005, SEC-006, SEC-010 and SEC-011 apply. Cancel a test before approval and count requests at the receiver. Changing the account or destination must invalidate the old preview. For local inference, stop the runtime and verify that no external request replaces it.

## 7. Known issues and debt

| Issue | Impact | Next check |
| --- | --- | --- |
| Installation and service lifecycle lack qualification | A novice may need help preparing the VPS. | Review exact installer, privileges, effects, version checks and removal steps. |
| End-to-end no-helper path unverified | A working terminal does not establish Agent or Chat compatibility. | Check one approved decision and one saved reply. Remove each prerequisite separately. |

## 8. Configuration, schema and API changes

The preset clients resolve credentials on the selected VPS. CLI login state stays separate. The local-model route uses `127.0.0.1:11434` on that VPS. No profile migration is required for the preset list. After an interrupted download, inspect existing files and available space before a new approval. Keep earlier installations intact. Remove only the artifacts the owner elects to remove.

## 9. Changelog entries

[provider checks](../changelog/unreleased/added-phase-08-provider-checks.md) · [vps model plan](../changelog/unreleased/added-phase-08-vps-model-plan.md)

## 10. Next steps

Engineering should validate the guide in both locales and record actual completion metadata. The owner controls each external setup or test, including any potentially billed request.
