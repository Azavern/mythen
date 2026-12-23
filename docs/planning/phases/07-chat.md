# Phase 07 · History stores and text Chat

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Send text through the selected VPS and recover a failed save without repeating inference.

**Prerequisites.** [03](03-ssh.md)

**Delivery targets.** FR-018, FR-021, FR-035, FR-036, FR-037

## 1. Build in order

1. Define STORE before live inference. Scope each conversation by principal, workspace, chosen store and immutable ID. Default new VPS conversations to their selected VPS. Offer device-only and temporary alternatives. Show both storage location and processing destination in UI-08 and UI-12. Propose applying a changed preference only to future conversations. Never relocate existing data silently.
2. Implement a private device store and a separate volatile mode with no persistent drafts, previews, sync or backup. Test process death. Device-only still sends model input via the chosen VPS. Explain independent provider retention.
3. Implement a transactional VPS store over an authorized non-PTY channel. Trial an existing Python and SQLite client with fixed invocation, bounded input, private storage and bound parameters as in [Blueprint section 5.4](../BLUEPRINT.md#54-storage-choices-and-concurrent-writes). Check support before use. Keep unsafe file-only paths read-only. A resident service is optional.
4. Verify scoped read, append, revision conflict and same-message retry in the store before connecting CHAT. When a writer is unavailable, disclose the failure. Offer repair or a separately chosen location for a new conversation. Never silently cache a remote conversation on the phone.
5. Add a VPS request adapter and a text-only custom profile with HTTPS destination, model and optional credential. Restrict credential use to the approved origin and version. Recheck origin, resolved destination and TLS before sending. Reject unexpected redirects or destination changes. Separate a user-hosted local model adapter from a custom external endpoint.
6. Keep streamed text, generation result, cancellation certainty and save result independent. Render provider output inertly. After a lost save acknowledgment query the original message and revision. Retry a missing write only. Never resend the inference to recover a save.

## 2. Exit checks

- SEC-010, SEC-011 and SEC-016. Run authenticated and credential-free local substitutes. Reject a wrong host, redirect, unsupported schema, tool-only reply, model mismatch and incomplete stream. Assert zero unexpected destinations or file and command effects. No streaming claim before fragment and final-state tests.
- Run `reply_then_failed_save` on both durable stores. Simulate a full disk, write denial, lost reply after commit, two simultaneous writers and a lock conflict. Verify one inference, at most one committed message per ID, visible incomplete state and no hidden fallback copy. Disconnecting the stream leaves remote cancellation unconfirmed unless observed.
- SEC-002, SEC-005 and SEC-015. Reconnect from a replacement phone. Return retained VPS messages only to a verified identity. Repeat with a revoked account and a matching display name in another context. Expect no device-only or temporary data to reappear. Inspect diagnostics, notifications and exports for fixture markers.

## 3. Handoff and recovery

Publish the store adapter contract, a schema migration fixture, message identity tests and the provider result states. Keep unresolved save attempts bound to the original store. Disable affected writes on incompatible versions without dropping or moving data. Let unrelated conversations and hosts continue.
