# Phase 12 · Workspace membership and isolation

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Invite two members on the owner's VPS, isolate their work and revoke a live grant.

**Prerequisites.** [11](11-personal.md)

**Delivery targets.** FR-028, FR-029, FR-030, FR-031

## 1. Build in order

1. Start from a populated, stable personal installation. Add workspace and principal boundaries to a staged copy. Verify private profile counts, ownership and trust. Opt in to a new workspace explicitly. No personal role, credential or conversation becomes shared on upgrade.
2. Compare server-enforced isolation using independent OS accounts and a constrained owner-operated service. Select an approach only after demonstrating enforcement outside member-controlled processes. Name the verified server authority and the owner’s recovery path. Use the existing private route where feasible. No Mythen directory, relay or shared login.
3. In UI-13 guide the owner through prerequisites, service version, policy, storage, maintenance and removal. Keep the personal helper optional. Require server enforcement for shared operations. If that authority is unavailable, leave those operations disabled. Check permission to offer each service. Never distribute a CLI sign-in or provider key to members.
4. Bind an invitation to its owner workspace, intended recipient, expiry and single redemption. Verify the host independently and authenticate each member separately. Require a new grant for replacement devices where applicable. Keep raw invitation secrets out of links in logs and backups.
5. Expose per-member modes, models, projects, directories, usage, expiry and session capabilities. Enforce policy server-side on every use. Revoke live channels and queued work before the next prohibited operation. Deny an unrestricted shell where it could evade policy. Keep per-member controllers, history, quotas and requests separate.
6. Enforce author-only conversation reads by default. Limit owner usage views to permitted operational metadata. Explain host administrator access outside Mythen. Resolve retention, member departure, identity recovery, export and deletion rules before storing real member data.

## 2. Exit checks

- SEC-002, SEC-009 and SEC-014. Using one owner and two members, race two redemptions of one invitation. Only one can succeed. Reject expired, revoked, replayed, wrong-server and wrong-recipient attempts. A direct request without an allowed grant must fail on the host.
- SEC-004, SEC-015 and SEC-020. Use separate markers under the same model, same session label and simultaneous requests. Inspect messages, decisions, credentials, notifications and diagnostics for cross-member exposure. Deny the owner an unshared transcript through Mythen.
- Run the isolation portion of `revoked_member`. Exhaust one quota, revoke one member's Terminal during a run and retry a queued decision under the old policy. Confirm server denial and closure of the affected channel. The other member and personal sessions remain usable.
- Upgrade and roll back a populated fixture. Confirm no personal history is accessible from a workspace. Repeat the Phase 11 personal suite and report any new dependency on the workspace service.

## 3. Handoff and recovery

Keep the workspace unavailable on ambiguous policy, failed migration or incompatible authority. Preserve personal access and member data. Restore compatible software without reviving revoked grants or old invitation tokens. Revalidate policy before allowing another action. Record the chosen isolation mechanism and residual administrator visibility before enabling sharing.
