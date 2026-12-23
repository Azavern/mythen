# Phase 09 · Personal cleanup, backup and restore

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Preview cleanup, revoke automation and restore an encrypted selection on a replacement device.

**Prerequisites.** [07](07-chat.md)

**Delivery targets.** FR-038, FR-039, FR-040, FR-041, FR-042, FR-043, FR-044

## 1. Build in order

1. In UI-12 give saved personal Chat independent age and byte limits per store. Propose both off initially. Reject invalid inputs. Preview affected closed conversations and projected remaining space in deterministic order. Keep active work, other principals, other stores, temporary Chat, audit records and shared data out.
2. Start with confirmation for each batch. Apply SEC-017 in the authority that commits each removal. Bind the preview to author, workspace, store, policy, IDs and revisions. Opt in to automation explicitly for a specific scope. Invalidate pending authority after edits, restore or withdrawal. Refuse automated removal if another client's activity or unsaved work cannot be checked.
3. For UI-15 create an allowlist for settings, VPS profiles and device-only history. Compare the maintained archive options in [Blueprint section 10](../BLUEPRINT.md) for portability, authenticated completion, resource limits, recovery and licensing. Review the library and unlocking method before use. Protect the whole payload, including the manifest. Never stage plaintext exports.
4. Require unlock and show category counts, exclusions and sensitive-text warning. Validate a bounded complete archive before offering an import preview. Handle collisions explicitly, preserve existing items by default and commit selected changes atomically. Keep imported profiles inactive. Require independent host trust and fresh credentials. Never restore approval, automation, pairing, lock bypass or access grants.

## 2. Exit checks

- Both stores. For the [120 MB example](../BLUEPRINT.md#52-personal-history-limits), test neither limit, age only, size only and both. The proposed 30-day and 100 MB combination selects the same 25 MB once. A tighter 80 MB target adds 15 MB. Test equality, invalid size, unreliable timestamps, an oversized active thread and a host offline.
- Run `changed_cleanup_batch`. Add a message after preview, change account, cancel, expire or disconnect. Then revoke automatic mode after the first of two removals. Verify the second survives until fresh confirmation. Report confirmed, retained and unknown counts separately.
- Under SEC-018 and SEC-019 run `restore_untrusted_profile` for each of seven nonempty selections. Reject empty selection, wrong passphrase, tampering, truncation, unsupported version and oversized input. Test partial export, full disk, cancellation, identical reimport, conflict and restore of one category from a complete file onto a populated device.
- Restore just local chats on a replacement device without a VPS profile. Reconnect separately for retained remote history. Confirm the former device's independently revoked key stays blocked. Inspect restored data for credentials, trust, bot tokens, session handles and pending decisions.

## 3. Handoff and recovery

Keep the original store unchanged after failed validation or an interrupted import. Show partial external files without declaring a successful backup. Reconcile committed cleanup before another preview. A rollback cannot recreate already removed records. Explain lost passphrase and absent backup outcomes. Record the newest recoverable write and measured recovery time for each store.
