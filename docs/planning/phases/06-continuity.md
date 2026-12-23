# Phase 06 · Session continuity and control

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Rejoin only a verified surviving task. Distinguish disconnect, stop and loss of a reply.

**Prerequisites.** [05](05-agents.md)

**Delivery targets.** FR-014, FR-015, FR-045, FR-046, FR-047, NFR-001, NFR-002, NFR-003

## 1. Build in order

1. Integrate the successful trial's SESSION rules across Terminal and Agent. Model transport, process lifetime, task status, controller authority and action delivery independently. Verify the principal and project even on an already trusted connection. A second view is read-only. Transfer only at verified idle after explicit release by the current controller.
2. Probe supported lifetime by account, host and tool. Evaluate tmux for Terminal only with actual logout and reconnect evidence. Test the agent's own protocol separately. Default to persistence only for a verified route. Offer temporary, cancel or a separate setup preview on unsupported or failed creation. Respect explicit temporary selection.
3. On an unanswered create, send or stop, reconcile the original operation. Never replay uncertain bytes. On unlock or reconnect, verify server, account, workspace, host lifetime, process instance, policy and controller. Refresh pending intent and expiry before enabling action. A reboot or reused name must not create an attachment.
4. Provide distinct Disconnect and End actions. Disconnect sends no termination. End targets one verified instance and requires remote confirmation. Explain unknown outcomes and surviving child tasks. For managed edits, isolate writers or validate file revisions. Warn about concurrent writes in unrestricted shells.
5. Keep personal SSH independent. If an optional helper adds a verified capability, implement the [helper lifecycle](../BLUEPRINT.md#82-optional-service-and-collaboration-lifecycle) behind explicit consent. Inspect package, scope, version, storage, privileges and removal. Stage and health-check an account-scoped process through SSH. Use no public listener. Refuse unsafe upgrades during live work.

## 2. Exit checks

- Replay [PRD section 8.3](../PRD.md) with the same Build label on A and B. Run `expired_request_after_reconnect` for a surviving request, expiry, a changed controller, an ended task and a reboot. SEC-002, SEC-004, SEC-005, SEC-008 and SEC-020 must hold together. A fresh refusal on the original request is recorded once.
- Repeat the Phase 01 receiver counts in the product. Use 100 selections per measured run with 1 MiB of output, 20 interruptions over four boundaries and explicit process termination. Report p95, worst selection and failures separately. Reject misrouting, duplicate effects, automatic approvals or stale attachments.
- Override persistent mode, fail a detach, lose a stop acknowledgment, change a file between preview and apply, and revoke permission mid-action. Check both live sessions and file contents. Exercise a host with no helper, an incompatible upgrade, a failed health check and a cancelled removal.

## 3. Handoff and recovery

Return affected sessions to read-only until verified. Keep previous compatible helper software and protected state when staging fails. Separate removal of the helper from data removal, revocation and stopping a task. Record support by exact host and tool combination for 08 and 10. A surviving shell supplies no proof of a live Agent controller.
