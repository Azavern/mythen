# Phase 01 · Android feasibility trial

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Measure safe routing and recovery on the same phone. Recommend a stack or document why none qualifies.

**Prerequisites.** Gate 3 planning baseline

**Delivery targets.** Feasibility only. No requirement changes delivery status in this phase.

## 1. Smallest first change

Start with a reproducible failing case for a misdirected paste, using no accounts, Android build, model, network or package install. The first proposed change is a portable set of fixtures in `tests/fixtures/` and a thin offline runner. Keep the fixtures independent of UI frameworks and usable by both candidates. A local Node runner is an option on the current PC. It would be test tooling only.

1. Define synthetic identities, receiver journals, a deterministic clock and an explicit list of expected effects. Derive the examples from [Blueprint sections 4–7](../BLUEPRINT.md) and [Guidelines section 6.1](../GUIDELINES.md#61-common-fixtures-for-all-client-candidates). Keep fixture generation deterministic and log the fixture revision.
2. On host A start terminal A1 named Build and agent A2. On host B start terminal B1 also named Build. Distinguish address, account, workspace, session, remote instance, host lifetime and controller generation. Give each action its own ID and each screen its own draft.
3. Demonstrate a successful send to B1, then open a paste preview there. Deliver an alert from A2, rotate and cancel. Assert that the draft, selection and focus belong to B1, no receiver gained a paste and no decision occurred.
4. Deliberately alter a receiver trace to include a wrong destination, a duplicate effect or a lost action on an uninterrupted path. The test oracle must reject all three. Record the exact command and observed failures before relying on that oracle.

This first change can proceed after an implementation request even with no connected phone. It produces the input for the architecture comparison. It makes no production framework commitment.

## 2. Workstation preflight

Read-only inventory on Windows, 23 December 2026. Recheck before building. These observations establish file or command discovery only.

| Observation | Next check |
| --- | --- |
| Git 2.53.0.windows.2, Node.js v24.22.1 and SSH discoverable | Run the repository checks. Keep project code and synthetic data separate from personal credentials. |
| Android Studio, bundled Java and Java compiler present. Its runtime release file reports 25.0.4. Java and its compiler were absent from PATH | Check the selected build plugin and wrapper against the available runtime before choosing a JDK. Prefer a project-specific configuration. |
| ADB available. Standard SDK folders include platforms 35, 36, 36.1 and 37.0 and multiple build tools | Check actual SDK packages, phone availability and compatible build tools. The folder inventory establishes no minimum OS. Keep device serials private. |
| No SDK command tools, NDK or CMake at the default location. No Rust or Cargo on PATH (Flutter and Dart were also absent and are excluded per [DEC-014](../../decisions/DEC-014-exclude-flutter.md)) | Inspect alternative configured locations before proposing additions. Record prerequisites, license review, size and setup effort for each candidate. |
| Docker and WSL commands discoverable | Verify a usable isolated runtime before relying on it. If unavailable, continue with in-memory tests. A local simulation leaves SSH and device evidence open. |

Reproduce discovery with `Get-Command` for executables, `Test-Path` for the IDE and SDK, and `Get-ChildItem` for SDK package folders. Avoid machine paths in evidence. No device was queried, no runtime started and no build validated in this inventory.

## 3. Compare candidates with the same receiver

Use the [candidate table](../BLUEPRINT.md#31-android-shortlist) as a shortlist. Build only enough UI to verify host trust, lock, session selection, Terminal input, one structured Agent request and a consent preview. Reuse the same fixture outputs, expected decisions and workloads. Start with Kotlin to measure the native baseline, then compare Tauri. Flutter and Dart are excluded under [DEC-014](../../decisions/DEC-014-exclude-flutter.md) and [CR-001](../../change-requests/CR-001-exclude-flutter-from-shortlist.md). Keep each prototype replaceable.

| Candidate | Vertical slice | Specific uncertainty to resolve |
| --- | --- | --- |
| Android Kotlin | Native UI, one terminal renderer, SSH adapter, protected key operation | IME composition, accessible selection and copy, key compatibility, renderer license. Try the isolated web renderer if the native option is blocked. |
| Tauri and Rust | Local terminal document, narrow message bridge, Rust routing and SSH | Can ordered output, isolation from terminal data, input focus and recovery survive WebView recreation? |

For each candidate, record pinned versions, source, licensing and dependency concerns. Use the same device, keyboard, input texts, geometry, build mode, host state and network. Start with simulated events, then two isolated test SSH endpoints with separate identities. Exercise UI-03 through UI-07 and UI-10 in both languages. Keep test-only surfaces separate from a distributable build. Do not route live credentials or install anything on a personal VPS.

## 4. Test order and exit criteria

Use [PRD section 7.1](../PRD.md#71-repeatable-measurement-conditions). Workload values are evaluation proposals. A safety failure stops qualification at any sample size. Record a positive control before each rejection.

| Order and IDs | Procedure | Required observation |
| --- | --- | --- |
| 1 · SEC-002, SEC-005, NFR-005 | Verify the host, then replace its key before login. Lock during an approval. Search exports for all markers of three synthetic secrets | Zero credentials sent to the changed host, zero lock bypasses and zero secret markers |
| 2 · NFR-001, NFR-003 | Warm the phone. Stream 1 MiB of terminal output. Make 100 selections with a unique marker each. Capture tap to first selected-label frame | Zero wrong targets or lost selections. Sort all 100 samples. Report sample 95, maximum, drops, peak memory and battery method. Compare p95 to the proposed 200 ms |
| 3 · NFR-002, SEC-008, SEC-020 | Interrupt before send, after send before acknowledgment, before decision and after decision before result. Repeat each five times | Zero duplicate effects and zero automatic decisions. Preserve uncertainty, then demonstrate a fresh allowed action after recovery |
| 4 · NFR-004, NFR-009 | Hold A down for 60 seconds while sending ten independent commands to B. Separately expire ten pending setup previews | Ten acknowledgments on B. Zero setup effects after reconnect without fresh consent |
| 5 · NFR-006, NFR-007 | Use TalkBack, 200% text, a long host name and both languages for setup, reconnect and approval | Reach all actions with stable focus. Compare fixture keys and executable samples. Repeat against the entire product in 11 |
| 6 · NFR-010 | Run three sessions for 30 minutes with rotation, lock and reconnect. Repeat process death, remote reboot, controller replacement and explicit stop separately | No crash, lost confirmed profile or silent loss of a retained draft. No automatic attachment by name, including after a host restart |
| 7 · NFR-008 | Inspect routine tooling, dependencies, external traffic and a fake notification receiver | Zero new required spend and zero billed calls. Measure time and resource requirements separately |

## 5. Decision and recovery

Write one row per candidate in the eventual phase record. Include identical test revision, command, device class, result per workload, missing evidence, setup effort, performance distribution, failure reproduction, maintenance, license constraints and Windows reuse. A missing toolchain is a blocked trial. It does not imply a candidate failed a test.

Eliminate unsafe routing, implicit trust, unintended execution, secret exposure, inaccessible critical paths, incompatible distribution terms and required spending first. Among eligible choices, prefer reliable Android behavior, then operational simplicity and measured responsiveness, then desktop reuse. Present an architecture recommendation with observed trade-offs and residual risks. Record the selected stack in an indexed decision after review. If none qualifies, isolate the failing contract and repeat the smallest experiment.

Keep disposable test projects, controlled identities and ephemeral data separable. Stop only the fixtures created for the trial. Retain sanitized measurements and regression cases. Keep real device settings, existing servers and application folders untouched by teardown. Do not carry prototype credentials or background services into Phase 02.
