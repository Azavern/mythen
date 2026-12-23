# Phase 14 · Windows desktop with local and remote execution

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Run the same task on the PC and a VPS while keeping credentials and execution targets separate.

**Prerequisites.** [11](11-personal.md)

**Delivery targets.** FR-033

## 1. Build in order

1. Reuse validated contracts and fixtures. Compare desktop integration costs for the selected mobile stack with a separate Windows shell. Decide from evidence on process lifetime, keyboard, local secret handling, terminal rendering, accessibility and maintenance. No Android regression may be hidden by reuse.
2. Offer **This PC** and **VPS** before setup in UI-03. A local-only user can select a project and installed tool without an SSH profile. Display execution host, working directory, external model destination, credential scope, possible cost and selected history location separately.
3. Build a Windows host adapter for a scoped local process, terminal, cancellation and exit status. Test ordinary permissions, quoted paths, Unicode, spaces, resizing and agent channels separately. Never silently elevate or substitute WSL, another tool or a remote execution path. Treat optional WSL as a distinct future target.
4. Reuse the remote SSH path independently. Scope credentials, trust, session handles, settings and cleanup to the selected target. For a PC-only profile propose an explicit choice of device storage or temporary Chat before the first message. Review that default separately. Preserve the VPS default on VPS profiles.
5. Adapt guide, navigation, input and lock to keyboard, mouse, high scaling, multiple windows, sleep and user switching. Show which unmanaged processes can survive a closed window. Preserve one controller for each managed session.

## 2. Exit checks

- FR-033 and SEC-006. With no VPS profile launch an existing local CLI on a disposable project, then use the same task by SSH. Compare receiver identity and file effects. A PC command using a hosted API must disclose that external route. Missing credentials never trigger cross-target fallback.
- SEC-002, SEC-004 and SEC-005. Use identical terminal labels and conflicting local and remote paths. Test paste, focus, network loss, app restart, revocation and access from a second window. No credential, draft, approval or stop may cross targets.
- For each advertised mode verify an installed version and the actual operation. Confirm keyboard-only and screen-reader paths in both languages. Test upgrade, selective restore and uninstall without removing an existing tool, workspace or server state. Rerun affected Android and shared contracts.

## 3. Handoff and recovery

Record supported Windows versions, runtime dependencies, process and storage behavior, release packaging and limitations. Disable a failed local adapter independently of remote work. Reconcile surviving tasks before cleanup. Phone access to the PC, WSL support and automatic cross-device sync remain outside this target.
