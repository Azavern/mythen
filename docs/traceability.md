# Mythen traceability matrix

This is the only requirement status register. The [PRD](planning/PRD.md) defines acceptance. Cross-check the [components](planning/BLUEPRINT.md), [screens](planning/DESIGN.md) and [controls](planning/SECURITY.md). Each test entry gives the test family and the primary scenario ID in PRD section 6 or 7. Trailing numbers identify additional PRD sections to exercise for that same ID. A planned test has no execution evidence.

**Read each row from left to right.** The first component, screen and control retain the primary assignments at `ab5a192`. Additional comma-separated IDs identify collaborating components, screens to exercise and related safeguards. Every action remains bound to its original destination and permissions. Use the [reverse lookup](README.md#5-check-the-documentation) to find requirements by component, screen or control.

**Quality targets.** The listed screens and controls are review points. Measure accessibility, translation coverage and cost across the scope in PRD sections 7 and 7.1. For example, inspecting a notification under SEC-012 cannot establish the zero-spend target in NFR-008. See the [audit findings](_meta/audits/2026-12-23-consistency.md) for the evidence still needed.

**Plan** links to the proposed delivery target in the [implementation sequence](planning/ROADMAP.md). The first feasibility trial exercises requirements without delivering them. **Phase** stays empty until implementation is authorized. Link the [actual record](implementation/README.md) there when evidence exists. The plan link alone never changes delivery status.

Use PLANNED before work, IMPLEMENTED after a linked change and VERIFIED only with dated evidence. Record DEFERRED or DROPPED with a reason and the applicable [change request](change-requests/README.md) for a changed baseline.

| ID | Requirement | Component | Screen | Control | Test | Plan | Phase | Status |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| FR-001 | First launch | SETUP, APP | UI-01, UI-06 | SEC-001, SEC-003 | UI · FR-001 · 8.1 | [02](planning/phases/02-foundation.md) | [02](implementation/phase-02-foundation.md) | VERIFIED |
| FR-002 | Practice | SETUP, APP | UI-01, UI-04, UI-09 | SEC-001 | Isolation · FR-002 · 8.1 | [02](planning/phases/02-foundation.md) | [02](implementation/phase-02-foundation.md) | VERIFIED |
| FR-003 | Replay | SETUP, APP, SESSION | UI-12, UI-01, UI-06, UI-04 | SEC-001, SEC-004 | Regression · FR-003 · 8.1 | [02](planning/phases/02-foundation.md) | [02](implementation/phase-02-foundation.md) | VERIFIED |
| FR-004 | First VPS | SETUP, LINK, HOST, TERM, AGENT, CHAT | UI-02, UI-03, UI-04, UI-09, UI-05, UI-07, UI-08 | SEC-002, SEC-003, SEC-005, SEC-010 | Journey · FR-004 · 8.1, 8.2 | [08](planning/phases/08-providers.md) |  | PLANNED |
| FR-005 | Linux setup | SETUP, HOST, LINK | UI-02, UI-03, UI-04, UI-05 | SEC-003, SEC-002, SEC-006 | Compatibility · FR-005 · 8.1 | [03](planning/phases/03-ssh.md) | [03](implementation/phase-03-ssh.md) | IMPLEMENTED |
| FR-006 | Connection profiles | LINK, SESSION, STORE | UI-03, UI-06 | SEC-004, SEC-002, SEC-005 | Integration · FR-006 · 5.1, 8.3 | [03](planning/phases/03-ssh.md) | [03](implementation/phase-03-ssh.md) | IMPLEMENTED |
| FR-007 | Host trust | LINK, STORE | UI-03 | SEC-002, SEC-005 | Security · FR-007 · 5.1, 6.1 | [03](planning/phases/03-ssh.md) | [03](implementation/phase-03-ssh.md) | IMPLEMENTED |
| FR-008 | SSH login | LINK, STORE | UI-03, UI-10 | SEC-005, SEC-002 | Security · FR-008 · 5.1, 6.1 | [03](planning/phases/03-ssh.md) | [03](implementation/phase-03-ssh.md) | IMPLEMENTED |
| FR-009 | Setup consent | SETUP, HOST, LINK | UI-04, UI-03, UI-09 | SEC-003, SEC-002, SEC-005 | Consent · FR-009 · 8.1 | [02](planning/phases/02-foundation.md) | [02](implementation/phase-02-foundation.md) | VERIFIED |
| FR-010 | Optional helper | HOST, SETUP, LINK, TERM, AGENT, CHAT, STORE | UI-04, UI-05, UI-07, UI-08 | SEC-006, SEC-003, SEC-004, SEC-008, SEC-010, SEC-016 | Integration · FR-010 · 5.1 | [08](planning/phases/08-providers.md) |  | PLANNED |
| FR-011 | Terminal | TERM, SESSION, LINK | UI-05, UI-06 | SEC-004, SEC-007 | Routing · FR-011 · 8.3 | [04](planning/phases/04-terminal.md) | [04](implementation/phase-04-terminal.md) | IMPLEMENTED |
| FR-012 | Mobile input | TERM, SESSION | UI-05, UI-06 | SEC-007, SEC-004 | Device · FR-012 · 8.3 | [04](planning/phases/04-terminal.md) | [04](implementation/phase-04-terminal.md) | IMPLEMENTED |
| FR-013 | Session switcher | SESSION, APP | UI-06, UI-05, UI-07, UI-12 | SEC-004, SEC-008 | Device · FR-013 · 8.3 | [04](planning/phases/04-terminal.md) | [04](implementation/phase-04-terminal.md) | IMPLEMENTED |
| FR-014 | Single controller | SESSION, AGENT, TERM | UI-06, UI-07, UI-05 | SEC-008, SEC-004, SEC-020 | Concurrency · FR-014 · 8.3 | [06](planning/phases/06-continuity.md) |  | PLANNED |
| FR-015 | Recovery | SESSION, LINK, TERM, AGENT, APP | UI-06, UI-03, UI-05, UI-07, UI-10 | SEC-008, SEC-002, SEC-004, SEC-020, SEC-005 | Fault · FR-015 · 8.3 | [06](planning/phases/06-continuity.md) |  | PLANNED |
| FR-016 | Agent mode | AGENT, SESSION, HOST | UI-07, UI-05, UI-06 | SEC-008, SEC-007, SEC-009, SEC-020 | Contract · FR-016 · 8.3 | [05](planning/phases/05-agents.md) | [05](implementation/phase-05-agents.md) | IMPLEMENTED |
| FR-017 | Autonomy | AGENT, POLICY, SETUP, HOST | UI-07, UI-04 | SEC-009, SEC-003, SEC-008 | Policy · FR-017 · 8.3 | [05](planning/phases/05-agents.md) | [05](implementation/phase-05-agents.md) | IMPLEMENTED |
| FR-018 | Chat | CHAT, HOST, STORE | UI-08, UI-09, UI-12 | SEC-010, SEC-007, SEC-011, SEC-016 | Isolation · FR-018 · 6.1, 8.2 | [07](planning/phases/07-chat.md) |  | PLANNED |
| FR-019 | CLI guides | SETUP, TERM, HOST, AGENT | UI-09, UI-04, UI-05, UI-07 | SEC-005, SEC-003, SEC-010 | Contract · FR-019 · 8.2 | [05](planning/phases/05-agents.md) | [05](implementation/phase-05-agents.md) | IMPLEMENTED |
| FR-020 | API presets | CHAT, SETUP, HOST | UI-09, UI-04, UI-08 | SEC-010, SEC-003, SEC-005, SEC-011 | Contract · FR-020 · 8.2 | [08](planning/phases/08-providers.md) |  | PLANNED |
| FR-021 | Custom endpoint | CHAT, HOST, STORE, SETUP | UI-09, UI-08, UI-04 | SEC-011, SEC-005, SEC-010, SEC-003 | Security · FR-021 · 8.2 | [07](planning/phases/07-chat.md) |  | PLANNED |
| FR-022 | Self-hosted model | SETUP, HOST, CHAT | UI-09, UI-04, UI-08 | SEC-003, SEC-006, SEC-010 | Capacity · FR-022 · 8.4 | [08](planning/phases/08-providers.md) |  | PLANNED |
| FR-023 | App lock | APP, STORE, SESSION | UI-10, UI-06, UI-07, UI-12 | SEC-005, SEC-008, SEC-020 | Device · FR-023 · 6.1 | [02](planning/phases/02-foundation.md) | [02](implementation/phase-02-foundation.md) | VERIFIED |
| FR-024 | Languages | APP, TERM, SETUP | UI-12, UI-01, UI-04, UI-05 | SEC-007, SEC-004 | Localization · FR-024 · 8.1 | [11](planning/phases/11-personal.md) |  | PLANNED |
| FR-025 | Status alerts | NOTIFY, APP, SESSION | UI-11, UI-16 | SEC-012, SEC-008 | Lifecycle · FR-025 · 8.5 | [10](planning/phases/10-alerts.md) |  | PLANNED |
| FR-026 | Cost transparency | SETUP, CHAT, HOST, TERM, AGENT | UI-09, UI-04, UI-08, UI-05, UI-07 | SEC-010, SEC-003, SEC-011 | Consent · FR-026 · 8.2 | [05](planning/phases/05-agents.md) | [05](implementation/phase-05-agents.md) | IMPLEMENTED |
| FR-027 | Free access | APP, SETUP | UI-12, UI-01 | SEC-013 | Product · FR-027 · 8.1 | [02](planning/phases/02-foundation.md) | [02](implementation/phase-02-foundation.md) | VERIFIED |
| FR-028 | Workspace invitations | INVITE, POLICY, HOST | UI-13, UI-03 | SEC-014, SEC-002, SEC-009 | Membership · FR-028 · 6.1 | [12](planning/phases/12-membership.md) |  | PLANNED |
| FR-029 | Member policy | POLICY, HOST, SESSION, CHAT | UI-13, UI-05, UI-07, UI-08 | SEC-009, SEC-015, SEC-020 | Authorization · FR-029 · 6.1 | [12](planning/phases/12-membership.md) |  | PLANNED |
| FR-030 | Independent instances | HOST, POLICY, SESSION, STORE, AGENT, CHAT | UI-13, UI-06, UI-08, UI-05, UI-07 | SEC-015, SEC-004, SEC-009 | Isolation · FR-030 · 6.1 | [12](planning/phases/12-membership.md) |  | PLANNED |
| FR-031 | Private history | STORE, POLICY | UI-14, UI-08, UI-13 | SEC-015, SEC-016 | Privacy · FR-031 · 6.1 | [12](planning/phases/12-membership.md) |  | PLANNED |
| FR-032 | Explicit sharing | POLICY, STORE | UI-14, UI-08, UI-13 | SEC-015, SEC-009 | Authorization · FR-032 · 6.1 | [13](planning/phases/13-sharing.md) |  | PLANNED |
| FR-033 | Windows desktop | HOST, LINK, TERM | UI-03, UI-05 | SEC-006, SEC-002, SEC-005 | Desktop · FR-033 · 10 | [14](planning/phases/14-windows.md) |  | PLANNED |
| FR-034 | Android local model | HOST, CHAT | UI-08, UI-09 | SEC-010, SEC-006, SEC-016 | Offline · FR-034 · 10 | [15](planning/phases/15-device.md) |  | PLANNED |
| FR-035 | History selection | APP, STORE | UI-12, UI-08 | SEC-016, SEC-015 | Preference · FR-035 · 6.1 | [07](planning/phases/07-chat.md) |  | PLANNED |
| FR-036 | History storage boundaries | STORE, CHAT, APP | UI-08, UI-12 | SEC-016, SEC-015 | Persistence · FR-036 · 6.1 | [07](planning/phases/07-chat.md) |  | PLANNED |
| FR-037 | Replacement phone history | STORE, LINK, POLICY, CHAT | UI-08, UI-03 | SEC-015, SEC-002, SEC-005, SEC-016 | Recovery · FR-037 · 6.1 | [07](planning/phases/07-chat.md) |  | PLANNED |
| FR-038 | Independent retention settings | APP, STORE | UI-12 | SEC-017, SEC-016 | Preference · FR-038 · 6.1 | [09](planning/phases/09-recovery.md) |  | PLANNED |
| FR-039 | Personal retention evaluation | STORE, APP | UI-12 | SEC-017, SEC-016 | Boundary · FR-039 · 6.1 | [09](planning/phases/09-recovery.md) |  | PLANNED |
| FR-040 | Confirm each cleanup | APP, STORE | UI-12 | SEC-017, SEC-016 | Consent · FR-040 · 6.1 | [09](planning/phases/09-recovery.md) |  | PLANNED |
| FR-041 | Enable and revoke automatic cleanup | STORE, APP | UI-12 | SEC-017, SEC-016, SEC-019 | Revocation · FR-041 · 6.1 | [09](planning/phases/09-recovery.md) |  | PLANNED |
| FR-042 | Selective encrypted backup | STORE, APP | UI-15, UI-12 | SEC-018, SEC-016, SEC-019 | Round trip · FR-042 · 6.1 | [09](planning/phases/09-recovery.md) |  | PLANNED |
| FR-043 | Credential and approval exclusion | STORE, LINK | UI-15, UI-03 | SEC-018, SEC-002, SEC-005, SEC-019, SEC-021 | Isolation · FR-043 · 6.1 | [09](planning/phases/09-recovery.md) |  | PLANNED |
| FR-044 | Safe restore and conflict handling | STORE, APP | UI-15, UI-03 | SEC-019, SEC-017, SEC-018 | Recovery · FR-044 · 6.1 | [09](planning/phases/09-recovery.md) |  | PLANNED |
| FR-045 | Persistent sessions by default | SESSION, HOST, TERM, AGENT | UI-06, UI-05, UI-07 | SEC-020, SEC-004, SEC-008 | Continuity · FR-045 · 7.1, 8.3 | [06](planning/phases/06-continuity.md) |  | PLANNED |
| FR-046 | Temporary selection and fallback | SESSION, HOST, SETUP, TERM, AGENT | UI-06, UI-04, UI-05, UI-07 | SEC-003, SEC-020 | Capability · FR-046 · 7.1, 8.3 | [06](planning/phases/06-continuity.md) |  | PLANNED |
| FR-047 | Disconnect and end session | SESSION, HOST, TERM, AGENT, LINK | UI-06, UI-05, UI-07 | SEC-020, SEC-004, SEC-008 | Lifecycle · FR-047 · 7.1, 8.3 | [06](planning/phases/06-continuity.md) |  | PLANNED |
| FR-048 | Optional Telegram setup | SETUP, NOTIFY, HOST, STORE | UI-16, UI-04, UI-11 | SEC-021, SEC-003, SEC-012, SEC-005 | Pairing · FR-048 · 8.5 | [10](planning/phases/10-alerts.md) |  | PLANNED |
| FR-049 | Minimal VPS alerts | NOTIFY, HOST, AGENT | UI-11, UI-16 | SEC-012, SEC-008, SEC-021 | Delivery · FR-049 · 8.5 | [10](planning/phases/10-alerts.md) |  | PLANNED |
| FR-050 | Deactivate Telegram alerts | NOTIFY, HOST, STORE | UI-16, UI-11 | SEC-021, SEC-012, SEC-005 | Revocation · FR-050 · 8.5 | [10](planning/phases/10-alerts.md) |  | PLANNED |
| NFR-001 | Routing accuracy | SESSION, LINK, TERM, AGENT | UI-06, UI-05, UI-07 | SEC-004, SEC-008, SEC-020 | Stress · NFR-001 · 7.1 | [06](planning/phases/06-continuity.md) |  | PLANNED |
| NFR-002 | Interruption safety | SESSION, LINK, TERM, AGENT | UI-06, UI-05, UI-07 | SEC-008, SEC-004, SEC-020 | Fault · NFR-002 · 7.1 | [06](planning/phases/06-continuity.md) |  | PLANNED |
| NFR-003 | UI response | APP, SESSION, TERM | UI-06, UI-05 | SEC-004 | Performance · NFR-003 · 7.1 | [06](planning/phases/06-continuity.md) |  | PLANNED |
| NFR-004 | Isolation under failure | LINK, SESSION, TERM | UI-03, UI-05, UI-06 | SEC-004, SEC-002 | Integration · NFR-004 · 7.1 | [03](planning/phases/03-ssh.md) | [03](implementation/phase-03-ssh.md) | IMPLEMENTED |
| NFR-005 | Secret exposure | STORE, LINK, NOTIFY | UI-10, UI-03, UI-11, UI-16 | SEC-005, SEC-012, SEC-018, SEC-021 | Inspection · NFR-005 · 7.1 | [11](planning/phases/11-personal.md) |  | PLANNED |
| NFR-006 | Accessibility | APP, SETUP, SESSION, AGENT, LINK | UI-04, UI-06, UI-07, UI-03 | SEC-007, SEC-003, SEC-008, SEC-002 | Accessibility · NFR-006 · 7.1 | [11](planning/phases/11-personal.md) |  | PLANNED |
| NFR-007 | Language coverage | APP, TERM, SETUP | UI-12, UI-01, UI-04, UI-05 | SEC-007, SEC-003 | Catalog · NFR-007 · 7.1 | [11](planning/phases/11-personal.md) |  | PLANNED |
| NFR-008 | Development budget | NOTIFY, SETUP, HOST | UI-11, UI-04, UI-09, UI-16 | SEC-012, SEC-013, SEC-021 | Budget · NFR-008 · 7.1 | [11](planning/phases/11-personal.md) |  | PLANNED |
| NFR-009 | Unattended setup | SETUP, LINK, HOST | UI-04, UI-03, UI-09 | SEC-003, SEC-002 | Negative · NFR-009 · 7.1 | [02](planning/phases/02-foundation.md) | [02](implementation/phase-02-foundation.md) | VERIFIED |
| NFR-010 | Session endurance | SESSION, APP, LINK, TERM, AGENT | UI-06, UI-05, UI-07, UI-10 | SEC-008, SEC-004, SEC-005, SEC-020 | Endurance · NFR-010 · 7.1 | [11](planning/phases/11-personal.md) |  | PLANNED |
