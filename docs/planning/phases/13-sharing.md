# Phase 13 · Explicit sharing and collaboration qualification

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Share exactly the selected content, verify revocation and repeat the personal suite.

**Prerequisites.** [12](12-membership.md)

**Delivery targets.** FR-032

## 1. Build in order

1. Review the [workspace alternatives](../../research/workspaces.md) with the Phase 12 identity and retention decisions. Compare a reference to selected content with a read-only snapshot. A reference permits rechecking access but needs the source. A snapshot can outlive source edits and requires separate deletion rules. Resolve which is permitted, who can export and what survives before enabling real sharing.
2. In UI-14 let the verified author select an eligible source, exact content, workspace and named recipients. Preview the exact content and exclusions. Cancel without creating a grant. Bind confirmation to the selected revision. Never include future messages, attachments, other threads or members unless explicitly in the reviewed scope.
3. Apply SEC-009 and SEC-015 at the server. Recheck author rights, recipient, membership, scope and expiry for each new access. Invalidate pending grants after a policy change. Keep viewing separate from control, editing and use of the author's model entitlement.
4. Explain removal, revocation, expiry and external copies. Do not silently upload device-only or temporary conversations. Keep personal retention and backups independent of shared records. Limit the first supported sources to those with reviewed storage and sharing rules.

## 2. Exit checks

- Owner plus two members. One member authors a conversation and selects only the other member. Before confirmation nobody else can read it. After confirmation only the intended selection is readable. A later reply and an unrelated conversation remain private. Repeat with a different recipient.
- Edit after preview, cancel, duplicate confirmation, expire the recipient and revoke membership during a read in separate runs. Deny stale access at the server. Check search, notifications, exports, deep links, a replacement phone and owner usage views for leaked content.
- Complete `revoked_member` and rerun all five collaboration requirements with the personal suite. Include a service whose sharing rights are unavailable. The service must remain excluded. Verify populated upgrade and private data recovery.

## 3. Handoff and recovery

Suspend new sharing on policy or storage failure. Reconcile committed grants before allowing retries. Restore software only with a current revocation history. Report which copies can still exist and who is responsible for removal. Submit the collaboration evidence and any residual risks for a separate [release review](../RELEASE.md).
