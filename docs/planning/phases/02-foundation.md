# Phase 02 · App lock, practice and consent

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Open a locked, bilingual app. Practice, skip or replay without contacting a host.

**Prerequisites.** [01](01-trial.md)

**Delivery targets.** FR-001, FR-002, FR-003, FR-009, FR-023, FR-027, NFR-009

## 1. Build in order

1. After the architecture decision, create only the selected Android entry point, core contracts and fixture boundaries from [Blueprint section 12](../BLUEPRINT.md#12-proposed-repository-layout). Verify install, run, lint, test, debug build and cleanup commands from a clean Windows workspace. Document commands, versions, required network and output locations in the engineering guide and agent instructions.
2. Establish APP, STORE and SETUP boundaries. Separate installation preferences, credential references, active authority, tutorial state and operation progress. Version the schema from the start. Test initial creation, reopening, interrupted migration and unavailable protected storage. Limit diagnostics to redacted local events.
3. Implement UI-10 with the lock enabled by default and configurable. Mask sensitive content and block input on lock. Recheck context on return. A proposed timeout requires device evidence. Build English and Indonesian catalogs, screen reader semantics and scalable layout primitives now.
4. Implement UI-01, the empty workspace and Help in UI-12. Offer live setup, practice and skip before any credential. Replay opens a separate synthetic space using the real controls with a transport incapable of live work. Preserve all prior setup progress and the selected session. Returning to live work always requires an explicit choice.
5. Build the reusable UI-04 preview. Display host, account, tool or model destination, effect, privilege, cost, recovery and masked arguments. Bind one decision to that operation and its expiry. Persist what was observed separately from authority to act. Give Cancel, Refuse, Expired, Failed and Unknown distinct recovery actions.
6. Implement the free feature path without a payment dependency. Keep any future donation link separate from entitlement. Extend the practice journey with each later screen. Keep unreleased routes clearly unavailable.

## 2. Exit checks

- Under SEC-001, compare a populated fixture before and after first use, replay, rotation, leaving mid-step and reopening. Expect zero live network, credential, filesystem or setup side effects from simulated work. Skip reaches an empty workspace in one action and survives restart.
- Under SEC-003, approve a specific synthetic action once. Change its arguments, destination and account in separate runs. Refuse step two. Reconnect with ten expired previews. Count zero inherited effects and require a fresh preview after uncertainty.
- Under SEC-005, lock while a request is pending. Cancel unlock, then unlock successfully. No hidden content or resumed decision appears. Verify accessible actions in both languages. Under SEC-013 simulate an unavailable donation site with zero change in access.

## 3. Handoff and recovery

Record the contract for navigation, store versions, lock events, sample-only transport, approval identity and cost previews. Restore the previous compatible store on failure. Keep access locked if protected state is unavailable. Route-specific replay, complete translation coverage and free access are exercised again in 11.
