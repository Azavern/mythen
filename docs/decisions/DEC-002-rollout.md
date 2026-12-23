# DEC-002 · Stabilize personal Android before collaboration

Accepted · Recorded 2026-12-23 · Owner direction during discovery

## 1. Context

The development environment consists of a Windows PC and an Android phone. The initial concept also mentions iOS.

## 2. Options and trade-offs

Parallel platform releases broaden coverage but require additional tools and hardware. A personal release first isolates session and recovery failures before introducing multiple identities.

## 3. Decision

Deliver personal Android first and add Android collaboration after the personal stability review. Expand to a Windows desktop client with both VPS and native local execution after Android is stable. Plan on-device Android models as a later capability.

## 4. Consequences

Keep execution location separate from model location. iOS remains a candidate from the outline. Exact ordering between later platforms, dates, supported versions and hardware are open.

[Decision index](README.md) · [Requirements](../planning/PRD.md)
