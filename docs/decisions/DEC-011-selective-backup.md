# DEC-011 · Let users choose what to back up and restore

Accepted · Recorded 2026-12-23 · Owner direction during discovery

## 1. Context

After a phone change, signing in to a verified VPS can recover retained server history. It cannot recreate preferences or retrieve chats saved only on the old device. A user may want to move connection details without moving private messages.

## 2. Options and trade-offs

| Option | Benefit | Cost |
| --- | --- | --- |
| Reconfigure from scratch | No archive to protect | Device-only data cannot move |
| Settings and profiles only | Shorter setup on the new phone | Leaves all local conversations behind |
| Selective encrypted backup | The user controls which categories move | Requires a readable backup and fresh authentication |
| Include credentials | Fewer sign-in steps for transferable secrets | A leaked archive could grant account or server access |

## 3. Decision

Provide encrypted personal backup and restore. Let the user select app settings, VPS connection profiles and device-only Mythen Chat history independently. Exclude sensitive credentials. The user sets up the required credentials again on the destination device.

## 4. Consequences

An imported profile identifies a destination. It grants no trust, login or membership. Use [DEC-008](DEC-008-chat-history.md) to distinguish local content from VPS history and temporary conversations. Never restore active controllers, pending approvals or permission to run [automatic cleanup](DEC-010-cleanup-consent.md).

[ASSUMPTION] Offer a user-managed file protected by a separate backup passphrase. Preview conflicts, preserve existing records and validate the entire archive before import. Mythen operates no online vault or password reset service. The file format, key protection method and platform compatibility require validation.

[Decision index](README.md) · [User flow](../planning/DESIGN.md) · [Security](../planning/SECURITY.md)
