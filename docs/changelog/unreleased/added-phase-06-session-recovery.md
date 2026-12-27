---
type: added
refs: [FR-014, FR-015, FR-045, FR-046, FR-047, SEC-020]
date: 2026-12-27
breaking: false
phase: 06
---
Mythen checks for tmux and a host boot identity before offering persistent shells. Disconnect leaves the remote task running, while End requests termination of the selected instance. Temporary sessions remain available.
