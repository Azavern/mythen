---
type: added
refs: [FR-011, FR-012, FR-013, UI-05, UI-06, SEC-004, SEC-007]
date: 2026-12-24
breaking: false
phase: 04
---
Added multi-session SSH PTY terminals (`UI-05`) with isolated bounded buffers, untrusted output sanitization (`OSC 52`/`OSC 8`/`CSI`/`DCS`), special-key controls, paste preview with frozen-on-switch safety, read-only disconnected views, explicit disconnect confirmation, and a persisted 3-layout session switcher (`UI-06`: grouped panel, quick tabs, persistent list).
