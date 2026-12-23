# DEC-005 · Separate membership from conversation access

Accepted · Recorded 2026-12-23 · Owner direction during discovery

## 1. Context

Several people may use an AI service set up by a workspace owner. They must retain independent sessions and private histories.

## 2. Options and trade-offs

Sharing an operating system login makes accountability and isolation difficult. Member identities with server enforcement add setup work but allow independent rights.

## 3. Decision

Let the owner invite members and configure permissions by member. Keep instances and conversation histories separate. Show a conversation to others only when its author chooses to share it.

## 4. Consequences

Do not distribute a personal login. Verify applicable account and model permissions before enabling shared use. Host administrators may have access outside Mythen. See [DEC-008](DEC-008-chat-history.md) for Chat storage. Retention, sharing format and enforcement mechanism remain open.

[Decision index](README.md) · [Requirements](../planning/PRD.md)
