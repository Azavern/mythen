# Phase 03 · Personal SSH and host identity

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Connect two independent accounts and reject a changed host before sign-in.

**Prerequisites.** [02](02-foundation.md)

**Delivery targets.** FR-005, FR-006, FR-007, FR-008, NFR-004

## 1. Build in order

1. Implement UI-02 for an existing host or independent procurement. Explain Linux image, plan cost, storage, memory, SSH reachability, key enrollment and recovery console. The user chooses and pays any outside supplier. Resume setup without repeating procurement.
2. Add independent LINK profiles keyed by an opaque identity and scoped account. Support custom host, port and user-managed private routes. Keep transport state, retry limits and queues separate. Separate unreachable host, identity mismatch, denied account, shell denial and unsupported setup.
3. On UI-03 compare the SSH fingerprint through an independent trusted channel before sign-in. Persist trust separately from user credentials. Block unexpected changes before authentication. Require independent verification for replacement, including an address reused by another server.
4. Prefer per-device generated or imported SSH keys. Evaluate protected signing and import on the selected phone. Support a transient interactive password. Never use a password automatically after a key failure. Reacquire authorization when a key operation expires.
5. With one preview per guided operation, inspect account, selected Linux image and available capabilities. Test candidate Ubuntu LTS and Debian Stable images from [Blueprint section 8.1](../BLUEPRINT.md#81-proposed-compatibility-matrix). Record version, architecture, login policy, usable shell and file support. Other Linux setups keep manual SSH. Do not change firewall rules or install packages on discovery.

## 2. Exit checks

- SEC-002 and SEC-005. Exercise a fresh pin, a trusted reconnect, changed key, denied key, encrypted import, password cancellation, revoked phone and missing recovery console. Count zero credentials sent before verified trust. Ensure failures and exports contain no fixture markers.
- SEC-004. Open two isolated hosts with the same account label. Disconnect A for 60 seconds. Expect all ten independent acknowledgments from B. Repeat with two accounts on one address. Dropping one profile cannot redirect the other.
- SEC-003 and SEC-006. Decline inspection, deny package access, disable file transfer and provide a shell-only host in separate runs. Report only the missing capabilities. Repeat key and password flows on authorized isolated images. No service or public listener is created.

## 3. Handoff and recovery

Deliver a verified connection handle, a revocable credential reference and a capability report scoped to a particular host and account. Clear stale handles on identity change. For lost access, guide independent revocation of old keys, sessions and grants. Never restore trust from a backup or reset other connections. Rerun the outage with actual terminals in 04.
