# DEC-013 · Use app notifications and optional Telegram

Accepted · Recorded 2026-12-23 · Owner direction during discovery

## 1. Context

A user may close the phone app while an agent continues on a VPS. They want to know when a task ends or needs input. Routine development must remain free, and Mythen operates no notification relay.

## 2. Options and trade-offs

| Option | Benefit | Limitation |
| --- | --- | --- |
| App only | No external account or destination | A closed client may not observe an event until reconnection |
| App plus Telegram | An authorized VPS can send a short alert while the phone app is closed | Requires a working server-side event source, user bot and external service |
| Multiple external services | More user choice | Additional delivery contracts, privacy checks and support work |

## 3. Decision

Support notifications in Mythen and optional Telegram delivery. Provide an interactive setup guide. Keep the app usable without Telegram. Users supply their own bot and infrastructure. Send Telegram alerts from the selected VPS directly to the user's private chat without a Mythen relay.

## 4. Consequences

Android notification permission and Telegram consent are independent. A user must be able to decline either and still inspect activity in Mythen. Use only verified events. A notification grants no authority to execute or approve an action.

The [setup guide](../research/connections.md) proposes recipient verification, a test message, a minimal payload and revocation. The [development budget](DEC-007-access.md) applies to this integration. A [persistent session](DEC-012-session-persistence.md) alone cannot guarantee a notification.

[Decision index](README.md) · [Requirements](../planning/PRD.md) · [Security](../planning/SECURITY.md)
