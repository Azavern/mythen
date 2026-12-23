# DEC-012 · Prefer persistent Terminal and Agent sessions

Accepted · Recorded 2026-12-23 · Owner direction during discovery

## 1. Context

A long task may still be running when a phone loses its connection, locks or stops Mythen. Users need to know whether they can return to the same work and whether a disconnected process may continue to consume resources.

## 2. Options and trade-offs

| Approach | Consequence |
| --- | --- |
| Use each CLI's default | Little setup, but users cannot predict which tasks survive a disconnect |
| Require persistence everywhere | Excludes otherwise usable hosts and tools |
| Ask on every launch | Offers control but adds a repeated decision |
| Prefer persistence where supported | Preserves long-running work on capable hosts and keeps a temporary option |

## 3. Decision

Select persistent mode by default for new Terminal and Agent sessions when the selected host and tool support it. Let users choose a temporary session. A connection or tool without verified persistence remains available in temporary mode with its limitations explained.

## 4. Consequences

Persistence depends on a surviving remote process. Phone lock, network loss and Android process death must not trigger a stop request. A host reboot, remote termination or revoked access may prevent resumption. Preserve [single-controller ownership](DEC-004-sessions.md) and require a fresh check of pending actions. [Chat history](DEC-008-chat-history.md) is independent of process lifetime.

The owner has not selected a specific persistence mechanism. Existing terminal multiplexers and native agent reattachment are candidates. Follow [setup consent](DEC-003-setup.md) before changing the VPS. No persistent Mythen helper is required for ordinary personal use.

[Decision index](README.md) · [Recovery design](../planning/BLUEPRINT.md) · [Connection research](../research/connections.md)
