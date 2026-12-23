# Mythen · Security and privacy

| Version | Date | Status | Owner |
| --- | --- | --- | --- |
| 0.7 | 2026-12-23 | Draft for review | Product owner |

## 1. Purpose and data classes

Protect the device, each execution host, provider accounts and member boundaries. This is a proposed control set. No control has been tested on a Mythen build. The [PRD](PRD.md) defines the product terms.

| Class | Examples | Proposed handling |
| --- | --- | --- |
| Secret | SSH private keys, passphrases, API keys, tokens, invitation grants | No logs, analytics, screenshots in support tickets or general backups. Use scoped references |
| Private content | Conversations, output, project paths, files, approval payloads | Author access by default. Explicit sharing. Minimize copies |
| Restricted metadata | Address, account, membership, usage, fingerprints, timestamps | Isolate by host and identity. Disclose owner visibility before joining |
| Public | Published guides, reviewed templates, sample data | Review provenance, accuracy and licensing before publication |

## 2. Threat model

| Threat | Actor and asset | Example | Impact | Controls |
| --- | --- | --- | --- | --- |
| Spoofing | False endpoint, login secret | Address reused by a different server | Critical | SEC-002, SEC-011 |
| Tampering | Untrusted repository or terminal | Output requests native actions | High | SEC-003, SEC-007, SEC-010 |
| Repudiation | Stale client, disputed approval | Reconnect presents an obsolete request | High | SEC-008, SEC-012 |
| Disclosure | Lost phone, administrator, another member | Saved history or key appears in an export | Critical | SEC-005, SEC-015 |
| Denial of service | Noisy host or expensive model | Output floods every view or drains a quota | High | SEC-004, SEC-009 |
| Elevation of privilege | Restricted member or dependent package | An unrestricted shell bypasses application rules | Critical | SEC-006, SEC-009, SEC-013, SEC-014 |

The VPS administrator controls the operating system, backups and potentially running processes. Application privacy cannot guarantee secrecy from that administrator. Provider-side data handling depends on the selected service. Explain both boundaries before sending content.

## 3. Controls and verification

Reference families include [OWASP MASVS](https://mas.owasp.org/MASVS/), [Android Keystore](https://developer.android.com/privacy-and-security/keystore) and the [NIST SSDF](https://csrc.nist.gov/pubs/sp/800/218/final). Mappings guide review without asserting certification. The listed owner is a proposed implementation responsibility.

| ID | Required protection | Basis | Owner | Negative test |
| --- | --- | --- | --- | --- |
| SEC-001 | Restrict practice to synthetic state and a transport with no live capabilities | MASVS Platform | SETUP | Replay with populated profiles. Compare state and network counts |
| SEC-002 | Verify server identity independently on first use and block unexpected changes | OpenSSH | LINK | Replace a test pin. Observe zero credentials sent |
| SEC-003 | Bind one consent to host, account, specific change, arguments and expiry | MASVS Auth | SETUP | Decline, change host or change arguments. Require a new preview |
| SEC-004 | Isolate handles, buffers and quotas per connection and session | MASVS Code | SESSION | Flood one simulated host while typing into another |
| SEC-005 | Keep passwords transient, protect key references and require lock checks | Android Keystore | STORE | Inspect logs, backups and locked recents for fixture secrets |
| SEC-006 | Require opt-in, reviewed software, least privilege and a removal path for helper and local execution | SSDF | HOST | Decline installation and test a failed upgrade |
| SEC-007 | Treat all terminal and model output as inert untrusted content | MASVS Platform | TERM | Render link, paste and clipboard fixtures without external effects |
| SEC-008 | Check controller, current request, action scope and freshness before approval | MASVS Auth | AGENT | Deliver a stale or duplicated event and count side effects |
| SEC-009 | Recheck modes, expiry, project boundaries and quotas on the host | MASVS Auth | POLICY | Revoke during execution and deny the next operation |
| SEC-010 | Separate Chat from execution tools and bind credentials to selected routes | MASVS Privacy | CHAT | Return tool-shaped text and inspect process calls |
| SEC-011 | Verify external HTTPS origins and deny arbitrary redirects or address changes | MASVS Network | CHAT | Change the origin after entry. Observe zero credential forwarding |
| SEC-012 | Minimize event data in notifications and diagnostics | MASVS Privacy | NOTIFY | Inspect lock screen and exported events for private content |
| SEC-013 | Review dependencies, builds and any donation links. Keep payment outside authorization | SSDF | Release reviewer | Block a mismatched artifact and exercise every feature without payment |
| SEC-014 | Use revocable, short-lived, one-use invitations bound to intended workspace and recipient | MASVS Auth | INVITE | Race two redemptions and reject the second |
| SEC-015 | Separate member contexts, storage and explicitly granted shares | MASVS Storage | POLICY | Request a different author's thread, draft and attachment. Deny all three |
| SEC-016 | Restrict Mythen history to the chosen store. Prevent persistent copies of temporary chats | MASVS Storage | STORE | Search both stores, backups, recent items, previews and diagnostic exports for a temporary marker after closing Chat |
| SEC-017 | Bind retention to the authorized owner, personal workspace, store and current rule. Reject stale or unauthorized removal | MASVS Storage | STORE | Change the active profile, disable the rule or append a message after preview. Verify no stale deletion crosses an identity or store boundary |
| SEC-018 | Encrypt selected portable data and omit credentials, trust grants, unselected content and approvals | MASVS Storage | STORE | Use distinct synthetic markers for secrets, categories and grants. Inspect decrypted test records and temporary files for forbidden fields |
| SEC-019 | Authenticate and validate the entire archive before committing selected changes. Treat restored data as inactive | MASVS Crypto and Code | STORE | Try a truncated archive, wrong passphrase, unsupported version and cancelled restore. Verify unchanged data, zero connections and zero granted actions |
| SEC-020 | Verify principal, host lifetime, remote instance, access policy and controller before reattachment, input or stop | MASVS Auth | SESSION | Reuse a display name after restart, revoke access or change controllers. Reject stale input, approvals and stop requests |
| SEC-021 | Bind opt-in Telegram delivery to a verified private recipient and current principal. Protect the bot token and invalidate revoked routes | MASVS Privacy and Auth | NOTIFY | Reject a group, mismatched recipient, expired challenge or disabled route. Inspect logs, URLs in diagnostics and exported profiles for token exposure |

## 4. Authentication, authorization and sessions

1. Display server address, port, account and full fingerprint. Compare with an independent console or trusted operator. On mismatch, stop before authentication. Replacing a pin requires a fresh check and confirmation.
2. Prefer a distinct key per device. Permit supported imports with clear protection limits. Use passwords only during sign-in. Never auto-save them or transmit a private SSH key to the VPS.
3. Propose immediate lock on device lock and a configurable one-minute background delay. Hide sensitive previews. Device unlock restores local UI access only. Require a separate decision for setup and pending actions.
4. Check user, workspace, service, folder, capability, quota and credential scope on the VPS. Deny by default. Apply stricter host rules even when the selected agent mode permits more.
5. On revocation, invalidate grants, interrupt affected streams, deny queued requests and remove access to credentials. Distinguish a failed stop from a confirmed stop. A shared OS account cannot safely enforce unrelated member roles.

**Lost phone.** From an independent console revoke the device key, active sessions, VPN access and workspace grants. Rotate exposed provider credentials, then enroll a fresh device. Verify that the previous credentials no longer grant access. A local profile deletion cannot revoke a server-side key.

### 4.1 Persistent session boundaries

Under [DEC-012](../decisions/DEC-012-session-persistence.md), remote work can continue while Mythen is locked or disconnected. Revalidate permissions before exposing output or restoring control. A session reference is a locator only. Never accept a matching name, restored profile or old notification as proof of authority. A terminal multiplexer is not an isolation boundary for members using the same OS account.

On revocation, prevent further access from the revoked identity and check whether the host actually stopped affected work. When the result is unknown, warn the operator that the process may still be running. Never signal a replacement process based on a reused name or process number.

## 5. Data protection and deletion

| Location | Proposed default | Deletion and recovery |
| --- | --- | --- |
| Android | Platform-protected references, minimal preference data, memory-only secrets where feasible | Remove local cache and references on profile removal. Test backup exclusions, imported-key behavior and key invalidation |
| VPS | Official per-account login and private per-author Chat history by default | Distinguish deleting a thread, revoking access, deleting a server account and deleting backups |
| This device | Explicit local history choice for Mythen Chat, protected on the selected device | Exclude from automatic device transfer and show the effect of uninstalling. Do not claim an offline device can be remotely erased |
| Temporary Chat | No durable Mythen conversation, local or remote | Discard the active context at conversation end. Do not create searchable titles, transcripts, restore files or notification previews |
| External service | Only selected content for the selected request | Show whose terms apply. Never promise deletion from an external system without evidence |
| Shared copy | Preview recipients and exact content, excluding future messages and controls by default | [UNDECIDED] Define expiry, removal, export and treatment of previously downloaded copies |

Use authenticated SSH for remote transport and verified HTTPS for external providers. A local-only runtime on a selected host needs a separate explicit connection type. Use maintained platform protection mechanisms. Verify each algorithm and hardware-backed key path on the target phone. No silent fallback to plaintext storage.

### 5.1 Personal cleanup boundaries

Only saved personal Chat records are eligible under [DEC-009](../decisions/DEC-009-personal-retention.md). Limit cleanup to verified, owned records. A transcript must never supply a deletion path. Never delete unrelated project files, backups, provider records, shared copies or another user's data to free space. Explain that removing a Mythen record cannot prove erasure elsewhere.

Under [DEC-010](../decisions/DEC-010-cleanup-consent.md), SEC-017 requires an explicit confirmation for the current batch unless the user chose automatic cleanup for that personal history. One confirmation must never authorize a later batch. Switching back to confirmation revokes permission for further automatic removals. Check for a changed record, revoked grant or unavailable target before each removal. Stop if the check fails. Report partial outcomes without recording message content.

Test both modes on a VPS and on the device. Dismiss a preview, reuse an old confirmation, revoke automation while cleanup is queued and reopen a candidate in another session. Verify zero unapproved removals. A failed cleanup must never change the provider, repeat a request or silently switch history stores.

### 5.2 Personal backup boundaries

Follow [DEC-011](../decisions/DEC-011-selective-backup.md). Encrypt user content and metadata using a maintained library with authenticated encryption. Require a portable unlock path. Do not embed the unlocking secret in the file or send it to Mythen. A device-bound key alone cannot serve as the proposed recovery mechanism. The library and archive format remain [UNDECIDED]. See the [OWASP storage guidance](https://cheatsheetseries.owasp.org/cheatsheets/Cryptographic_Storage_Cheat_Sheet.html).

Exclude credential fields by design. Free text inside an explicitly selected chat may contain a secret the author pasted. Warn the author and allow exclusion before export. Do not promise perfect secret detection. Keep unprotected content out of staging files, logs, analytics and error details. Review [Android backup rules](https://developer.android.com/identity/data/autobackup) separately from the user-initiated export.

Prevent import from weakening device protection or granting access to the original host. Verify the host independently and require the necessary sign-in again. A user-created backup can outlive the source conversation. Explain that personal cleanup does not delete user-held archives and that lost-device access must be revoked separately.

### 5.3 Notification privacy

Keep Android permission and external delivery consent independent. Before pairing, explain that Telegram can observe delivery metadata, timing and the generic alert. Never include prompt content, task titles, file paths, host addresses, terminal output, action links or credentials in notifications. Telegram is a third-party destination selected by the user.

Use a dedicated user-controlled bot where possible. Check event ownership on the VPS. Bind a short-lived pairing challenge to the initiating profile and require confirmation of the private destination. A bot token authorizes use of the bot and cannot establish the intended human recipient on its own.

Protect the token on the user's VPS with restricted access. The [Bot API](https://core.telegram.org/bots/api) includes the token in request URLs. Redact the full URL before logging, tracing or displaying transport errors. Exclude tokens, pairing challenges and active delivery grants from backups. Require new confirmation after a destination change.

Do not accept instructions from inbound Telegram messages. A pairing response can establish a candidate destination only. On suspected disclosure, disable delivery, revoke the bot token through BotFather and pair again. Do not claim an already delivered message has been erased.

## 6. Application safety

- Validate typed host, port, model, path and size fields. Do not interpolate prompts, filenames or credentials into shell commands. Keep secret input out of command history and process arguments.
- Allow only approved origins. Re-evaluate resolved addresses and redirects before connecting. Keep a local model profile separate from arbitrary custom API URLs. Managed members cannot freely choose private network destinations.
- Escape untrusted markup and restrict native bridges. Use parameterized data access. If a future HTTP surface uses browser credentials, require origin and anti-CSRF checks. Avoid exposing a public listener by default.
- Bound input, queue and output sizes. Apply per-principal rate and concurrency limits before dispatch. Never automatically retry an ambiguous billable request.
- Pin reviewed dependencies, inspect updates and verify provenance. Run untrusted contributions without release secrets. A partner's subscription cannot be redistributed just because its CLI supports login.

## 7. Audit

Proposed cadence is before each public release, after material changes to trust boundaries and quarterly during active maintenance. Assign a reviewer other than the change author.

1. Inventory data flows, third-party changes, privileges, storage and known exceptions.
2. Run control tests with synthetic identities and inspect the minimum evidence needed to reproduce results.
3. Record scope, version, methods, findings, severity, responsible reviewer and retest plan in a single `docs/security/audits/AUD-YYYY-MM-slug.md` when an audit occurs.
4. Track remediation and preserve redacted closure evidence. Keep sensitive evidence outside public Git history.

- [ ] Verify pin replacement, data deletion, backup behavior and lost-device revocation.
- [ ] Test interrupted approvals, helper removal, token scope and member separation.
- [ ] Inspect exports, notification payloads, crash reports and release dependencies.

For each sensitive event log only time, opaque identity, action class, scoped target identifier, policy version and result. Restrict changes and access on the host. [UNDECIDED] Select retention and rotation periods before enabling persistent logs. Never capture prompts, screen contents, keys or full command lines by default.

## 8. Responsible disclosure

[UNDECIDED] A private reporting channel, named responder and response times need confirmation before public support is offered. Do not post credentials or vulnerability details to a public issue.

1. Receive a minimal redacted description, affected version, impact and a safe reproduction using synthetic data.
2. Acknowledge privately, assess severity and agree on a communication schedule. Escalate suspected active harm immediately.
3. Reproduce in an isolated test environment, prepare a fix and arrange independent verification.
4. Coordinate release, notify affected operators safely and publish a sanitized advisory when appropriate.

## 9. Incident response

| Severity | Signal | First containment action |
| --- | --- | --- |
| Critical | Exposed key, unauthorized execution or cross-member disclosure | Suspend affected access, isolate the flow and notify the responsible operator |
| High | Confirmed control failure with limited exposure | Disable the affected path and preserve restricted evidence |
| Moderate | Bounded issue with a safe workaround | Document mitigation, assign an owner and schedule a fix |
| Low | Minor hardening opportunity | Record and prioritize with normal review |

1. Detect and bound the affected versions, hosts and time interval. Preserve only necessary evidence.
2. Classify severity and identify the operator with containment authority. Mythen cannot remotely administer a user's VPS.
3. Revoke compromised grants, rotate exposed credentials, remove the cause and verify the patch.
4. Restore from trusted state, rerun relevant checks and monitor for recurrence. Assess user and authority notifications against applicable obligations.
5. Record the redacted timeline, impact, cause, remediation and follow-up in `docs/security/incidents/INC-YYYY-MM-DD-slug.md`. Do not place raw incident data in a public repository.

## 10. Secure development

Review boundaries before coding. Add negative tests with each change. Use static analysis, dependency and secret checks on trusted builds. Exercise dynamic tests only against isolated authorized fixtures. Triage updates, prioritize exposed controls and retest the affected contract before release. Require independent review for authorization, build and release changes.

## 11. Compliance questions

| Area | Verification needed before distribution | Related controls |
| --- | --- | --- |
| Personal data | Identify jurisdictions, data roles, purposes, notices, rights, retention and incident duties for the actual configuration | SEC-005, SEC-012, SEC-015 |
| Store policies | Review remote execution, user-controlled code, disclosure and voluntary giving for each chosen channel | SEC-006, SEC-013 |
| Provider and model terms | Verify permitted access, automation, account sharing, redistribution and license notices per version | SEC-009, SEC-010, SEC-013 |

[NEEDS VERIFICATION] Target markets and roles remain open. Indonesian language support alone cannot establish legal scope. Review current primary rules before making specific compliance claims.

## 12. Change History

| Version | Date | Change |
| --- | --- | --- |
| 0.1 | 2026-12-23 | Mapped proposed controls to threats, operations and negative tests. |
| 0.2 | 2026-12-23 | Added SEC-016 and checks for unintended persistence in each history mode. |
| 0.3 | 2026-12-23 | Added SEC-017 for personal retention and stale cleanup requests. |
| 0.4 | 2026-12-23 | Defined one-time consent and revocation checks for automatic personal cleanup. |
| 0.5 | 2026-12-23 | Added SEC-018 and SEC-019 for encrypted export and safe restore. |
| 0.6 | 2026-12-23 | Added SEC-020 for verified reattachment and scoped termination. |
| 0.7 | 2026-12-23 | Added SEC-021, recipient verification, token protection and delivery revocation. |

## 13. References

- [OWASP MASVS](https://mas.owasp.org/MASVS/) and [NIST SP 800-218](https://csrc.nist.gov/pubs/sp/800/218/final)
- [Android Keystore](https://developer.android.com/privacy-and-security/keystore) and [OpenSSH](https://man.openbsd.org/ssh)
- [Workspace scenarios](../research/workspaces.md), [provider terms and setup](../research/providers.md) and [control mapping](../traceability.md)
