# DEC-001 · Run services on user infrastructure

Accepted · Recorded 2026-12-23 · Owner direction during discovery

## 1. Context

Developers want multiple simultaneous connections without a service operated by Mythen.

## 2. Options and trade-offs

A central relay could simplify discovery but needs an operator. Direct SSH keeps connection details with the user. A user-managed VPN may solve reachability. A persistent service can enforce richer controls but adds installation and maintenance.

## 3. Decision

Keep personal access available over SSH with separate credentials, configuration and status for each VPS. Prefer SSH keys and allow password sign-in. Users may opt into a guided helper on their VPS. Mythen provides no VPS, relay, model, AI subscription or hosted backend.

## 4. Consequences

Validate server identity and reachability. A workspace owner can supply the remote host for members. The helper protocol, persistence mechanism and managed sharing requirements still need review.

[Decision index](README.md) · [Requirements](../planning/PRD.md)
