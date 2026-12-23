# Phase 08 · Provider guides and first response

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Go from no server to a confirmed model response, including the path without a resident helper.

**Prerequisites.** [06](06-continuity.md), [07](07-chat.md)

**Delivery targets.** FR-004, FR-010, FR-020, FR-022

## 1. Build in order

1. Connect the live tutorial from UI-01 through UI-02, UI-03, UI-04 and UI-09 to the selected work surface. Provide independent paths for a new VPS, a prepared VPS and an existing CLI or runtime. The user obtains the VPS directly. Resume after external signup by checking current state. Practice remains repeatable and can skip any part.
2. Extend the Phase 07 request contract with presets for OpenAI, Anthropic, Gemini and Ollama. Keep the custom profile. Require a separate scoped credential or supported login where needed. Check each adapter against its official version before enabling a recipe. Add examples, cancellation and recovery to the guide in both languages.
3. For a VPS model, inspect CPU architecture, memory, free disk, staging space, runtime, intended model, download and service impact. Explain terms and possible costs. Separate runtime installation, service changes, model download and one test into independently approved steps. Reuse a compatible installation. Decline a poor fit before starting a download.
4. Verify destination and result. Distinguish a CLI user confirming output manually, an operational Agent channel and a complete model response on the intended route. Never infer identity from generated text. Display an unknown serving model honestly. Keep login success separate from reply verification.

## 2. Exit checks

Apply [PRD sections 8.1–8.4](../PRD.md) and [provider research](../../research/providers.md). These are test fixtures to revalidate against the selected version. Require the current request, a matching route, usable assistant text, a normal finish and no reported failure or refusal.

| Route | Positive specimen | Rejection specimen |
| --- | --- | --- |
| OpenAI | Responses completion event and text | Text part followed by disconnect |
| Anthropic | Text ending with end_turn | Token limit or tool request only |
| Gemini | Usable selected candidate with STOP | Blocked or empty candidate |
| Custom compatible | Text with a normal stop from the approved origin | Redirect, error body or unexpected model |
| Ollama | Installed model, complete local text and normal stop | Partial stream, different model or unavailable runtime |

- For every route, cancel before the test and observe zero calls. Allow once and correlate one request. Cut a response midstream. Preserve incomplete state under the chosen history policy, warn of possible charges and require explicit new work. Check SEC-003, SEC-005, SEC-010 and SEC-011.
- Test a clean VPS and a prepared one. The latter needs no reinstall, redownload or unexpected restart. Interrupt a download and inspect the partial result before offering another approved action. With outbound inference disabled, observe a fresh local answer and evidence of execution on that host. Stop the test runtime and observe zero fallback calls.
- **Helper declined throughout.** On a prepared host open two terminals, supervise a supported Agent decision, get a Chat reply and retrieve its confirmed VPS history. Test a surviving session where supported. Remove each prerequisite separately, including the safe writer. Repeat with only a shell. Expect no hidden service, installation, public model port or Mythen relay. Optional external alerts require an independent sender.

## 3. Handoff and recovery

Prepare a route ledger with version, official source and check date, prerequisites, installation effects, effective capabilities, scope, observed completion, cost, limitations, recovery and removal. Reuse it at qualification. A simulated response can test the walkthrough. Leave real service support unverified until separately observed. On failure preserve existing installations and show the precise failed step.
