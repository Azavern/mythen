---
type: added
refs: [FR-006, FR-015, SEC-002, SEC-004]
date: 2026-12-24
breaking: false
phase: 01
---
A separate Android lab can open two SSH connections to isolated fixtures on the development PC over USB. The lab checks pinned host keys, keeps each transcript separate and blocks new commands after an uncertain send until the user reviews the result.
