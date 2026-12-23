# Phase 10 · Activity, Android alerts and Telegram

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Receive verified status without transferring control or requiring an external recipient.

**Prerequisites.** [06](06-continuity.md)

**Delivery targets.** FR-025, FR-048, FR-049, FR-050

## 1. Build in order

1. Populate UI-11 Activity from verified tool events. Show observation time, pending refresh and unknown status. Emit generic Android notifications only with permission and a reliable observation. Opening an alert requires unlock and a fresh lookup in the original context. Offer no approval button.
2. Keep optional Telegram off until the user chooses it in UI-16. Check for an eligible tool hook or user-hosted sender. Without either, explain availability while preserving Activity. Preview every required host change. The bot belongs to the user and its credential remains on that VPS.
3. Bind a one-use challenge to the principal, server and intended private recipient. Show the matched recipient and exact generic test. Obtain a separate decision for that test, confirmation of receipt inside Mythen and a selection of events before enabling delivery.
4. At the VPS validate source, session, event identity, route revision, freshness and current permission. Send a fixed localized message to the verified route. Exclude names, hosts, raw text, logs and commands. Separate queued, accepted, uncertain and observed receipt. Bound retries and suppress stale or duplicate work.
5. Invalidate unsent work on revocation. While offline, show pending deactivation and explain independent token revocation. Confirm off only on VPS acknowledgment. Stopping alerts leaves active tasks and Activity intact.

## 2. Exit checks

- Use a local bot substitute with paid broadcasts disabled under SEC-012 and SEC-021. With Android permission denied expect zero system alerts and unchanged Activity. With permission granted observe one generic alert. Resolve the request elsewhere and reopen the stale notification. No pending choice appears.
- Reject a group, wrong recipient, expired or replayed challenge. Cancel each pairing step independently. No routine message may leave the host until confirmed. Inspect logs, exports and lock-screen content for private markers. Reject incoming commands and approvals.
- Run `revoked_alert_route` with duplicates, a stale decision, a rate limit, an uncertain send and offline disablement. No fresh dispatch starts after confirmed revocation, including queued events. Previously delivered copies may remain outside Mythen.
- With separate permission for the destination, close Mythen and trigger one supported event on a verified VPS sender. Check private recipient receipt independently of service acceptance. Keep real delivery untested until observed. The routine suite requires no recipient, bot, paid call or Mythen service.

## 3. Handoff and recovery

On mismatch suspend only the affected route. Re-pair after recipient or principal changes. Recover saved configuration without replaying alerts. Report unsupported event sources, notification permission limitations and residual pending deactivation. Document how to remove an optional sender safely.
