---
type: changed
refs: [FR-008, FR-011, FR-012, FR-013, UI-03, UI-05, UI-06, SEC-005]
date: 2026-12-24
breaking: false
phase: 04
---
Improved terminal and SSH sign-in ergonomics: real ANSI `clear` (`ESC[2J`, `ESC[3J`, `ESC c`, C1 CSI `2J`) plus a Clear shortcut chip (`Ctrl+L` redraw), prominent `+ New terminal` controls with per-profile numbering (`Terminal #1`, `Terminal #2`), explicit `Disconnect & remove` / `Disconnect only (read-only)` / 1-tap `Remove session` controls across all three `UI-06` layouts, optional encrypted SAF private-key file references (`savedKeyUri`/`savedKeyName`) with transient passphrases (`SEC-005`), a strictly validated ready-to-paste `authorized_keys` command for `Phone key`, a streamlined 1-method-at-a-time 4-option sign-in UI (`Quick sign-in`, `Phone key`, `Attach file` with a Material 3 `Checkbox`, `SSH Password`) switched smoothly via a `Try another way` modal sheet, and debug-only `FLAG_SECURE` relaxation (release builds remain protected under `SEC-005`).
