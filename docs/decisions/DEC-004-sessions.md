# DEC-004 · Keep an active session under one controller

Accepted · Recorded 2026-12-23 · Engineering choice under owner delegation

## 1. Context

The owner delegated session conflict prevention to engineering. View changes must preserve active work.

## 2. Options and trade-offs

Driving the same stream from two screens can duplicate input. Separate streams are safer when the CLI has no supported transfer protocol. A verified handoff can improve continuity at idle.

## 3. Decision

Use Terminal, Agent and Chat. Bind each running session and pending action to its original controller. Only one controller may send input. Allow transfer only at verified idle when the integration supports it. Otherwise keep sessions independent. Users choose the session switcher and agent autonomy.

## 4. Consequences

This is the engineering baseline under delegated authority. A raw terminal cannot promise structured approvals. Work in different sessions may still affect the same files. The architecture must address concurrent edits separately.

[Decision index](README.md) · [Requirements](../planning/PRD.md)
