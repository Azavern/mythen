# Phase 15 · On-device Android Chat

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Run a compatible model offline on the phone and reject unsupported workloads safely.

**Prerequisites.** [11](11-personal.md)

**Delivery targets.** FR-034

## 1. Build in order

1. Evaluate supported Android runtimes with a small user-selected model and a reproducible offline prompt. Record OS, ABI, memory, free and staging space, model format, integrity source, license, runtime, hardware acceleration, power and thermal behavior. Keep models out of the application package.
2. Add an explicit on-device route in UI-09 and UI-08. Separate installation or user import from generating a reply. Explain download size, network cost, available storage, data location and removal. Require consent per step. Refuse unsupported models and insufficient capacity before changing storage.
3. Use the tool-free CHAT interface. Bind both execution and model processing to the phone. No implicit cloud fallback, commands, Agent control or VPS login. For a phone without a VPS, propose explicit selection of local history or temporary Chat before first use. Keep existing VPS conversation locations unchanged.
4. Handle interrupted acquisition, model verification, cancellation, backgrounding, process death and memory pressure. Preserve confirmed state and mark incomplete text. Make model removal separate from transcript cleanup. Exclude model weights from the personal backup categories.

## 2. Exit checks

- FR-034 and SEC-010. With a model already available, disable all network interfaces, enable airplane mode and request a fresh response. Verify a complete answer from the local runtime and zero remote requests. Remove or stop the runtime and confirm an explicit failure without rerouting.
- SEC-006 and SEC-016. Exercise an unsupported device, insufficient space, interrupted download, invalid model, thermal or memory pressure and user cancellation. Check that an incomplete artifact is never listed as ready. Measure startup, first text, completion, memory, battery and sustained operation.
- Run device-only and temporary paths in both languages. Inspect storage after process death. No temporary draft or answer survives. Switch back to a VPS conversation and verify no local prompt was queued. Repeat physical-device session and accessibility checks with the runtime active.

## 3. Handoff and recovery

Record supported device and model combinations with measured limits. Disable an incompatible runtime while preserving existing VPS routes and user data. Offer removal only of user-selected artifacts with an ownership check. Apply the [release plan](../RELEASE.md) to each supported package. No iOS release or universal hardware promise follows from this experiment.
