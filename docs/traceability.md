# Mythen traceability matrix

This is the only requirement status register. The [PRD](planning/PRD.md) defines acceptance. Cross-check the [components](planning/BLUEPRINT.md), [screens](planning/DESIGN.md) and [controls](planning/SECURITY.md). Each test entry gives the test family and the primary scenario ID in PRD section 6 or 7. Trailing numbers identify additional PRD sections to exercise for that same ID. A planned test has no execution evidence.

Use PLANNED before work, IMPLEMENTED after a linked change and VERIFIED only with dated evidence in a [phase record](implementation/README.md). Record DEFERRED or DROPPED with a reason and the applicable [change request](change-requests/README.md) for a changed baseline. Later scope stays planned until assigned. Leave the phase empty until authorized.

| ID | Requirement | Component | Screen | Control | Test | Phase | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| FR-001 | First launch | SETUP | UI-01 | SEC-001 | UI · FR-001 · 8.1 | | PLANNED |
| FR-002 | Practice | SETUP | UI-01 | SEC-001 | Isolation · FR-002 · 8.1 | | PLANNED |
| FR-003 | Replay | SETUP | UI-12 | SEC-001 | Regression · FR-003 · 8.1 | | PLANNED |
| FR-004 | First VPS | SETUP | UI-02 | SEC-002 | Journey · FR-004 · 8.1, 8.2 | | PLANNED |
| FR-005 | Linux setup | SETUP | UI-02 | SEC-003 | Compatibility · FR-005 · 8.1 | | PLANNED |
| FR-006 | Connection profiles | LINK | UI-03 | SEC-004 | Integration · FR-006 · 5.1, 8.3 | | PLANNED |
| FR-007 | Host trust | LINK | UI-03 | SEC-002 | Security · FR-007 · 5.1, 6.1 | | PLANNED |
| FR-008 | SSH login | LINK | UI-03 | SEC-005 | Security · FR-008 · 5.1, 6.1 | | PLANNED |
| FR-009 | Setup consent | SETUP | UI-04 | SEC-003 | Consent · FR-009 · 8.1 | | PLANNED |
| FR-010 | Optional helper | HOST | UI-04 | SEC-006 | Integration · FR-010 · 5.1 | | PLANNED |
| FR-011 | Terminal | TERM | UI-05 | SEC-004 | Routing · FR-011 · 8.3 | | PLANNED |
| FR-012 | Mobile input | TERM | UI-05 | SEC-007 | Device · FR-012 · 8.3 | | PLANNED |
| FR-013 | Session switcher | SESSION | UI-06 | SEC-004 | Device · FR-013 · 8.3 | | PLANNED |
| FR-014 | Single controller | SESSION | UI-06 | SEC-008 | Concurrency · FR-014 · 8.3 | | PLANNED |
| FR-015 | Recovery | SESSION | UI-06 | SEC-008 | Fault · FR-015 · 8.3 | | PLANNED |
| FR-016 | Agent mode | AGENT | UI-07 | SEC-008 | Contract · FR-016 · 8.3 | | PLANNED |
| FR-017 | Autonomy | AGENT | UI-07 | SEC-009 | Policy · FR-017 · 8.3 | | PLANNED |
| FR-018 | Chat | CHAT | UI-08 | SEC-010 | Isolation · FR-018 · 6.1, 8.2 | | PLANNED |
| FR-019 | CLI guides | SETUP | UI-09 | SEC-005 | Contract · FR-019 · 8.2 | | PLANNED |
| FR-020 | API presets | CHAT | UI-09 | SEC-010 | Contract · FR-020 · 8.2 | | PLANNED |
| FR-021 | Custom endpoint | CHAT | UI-09 | SEC-011 | Security · FR-021 · 8.2 | | PLANNED |
| FR-022 | Self-hosted model | SETUP | UI-09 | SEC-003 | Capacity · FR-022 · 8.4 | | PLANNED |
| FR-023 | App lock | APP | UI-10 | SEC-005 | Device · FR-023 · 6.1 | | PLANNED |
| FR-024 | Languages | APP | UI-12 | SEC-007 | Localization · FR-024 · 8.1 | | PLANNED |
| FR-025 | Status alerts | NOTIFY | UI-11 | SEC-012 | Lifecycle · FR-025 · 8.5 | | PLANNED |
| FR-026 | Cost transparency | SETUP | UI-09 | SEC-010 | Consent · FR-026 · 8.2 | | PLANNED |
| FR-027 | Free access | APP | UI-12 | SEC-013 | Product · FR-027 · 8.1 | | PLANNED |
| FR-028 | Workspace invitations | INVITE | UI-13 | SEC-014 | Membership · FR-028 · 6.1 | | PLANNED |
| FR-029 | Member policy | POLICY | UI-13 | SEC-009 | Authorization · FR-029 · 6.1 | | PLANNED |
| FR-030 | Independent instances | HOST | UI-13 | SEC-015 | Isolation · FR-030 · 6.1 | | PLANNED |
| FR-031 | Private history | STORE | UI-14 | SEC-015 | Privacy · FR-031 · 6.1 | | PLANNED |
| FR-032 | Explicit sharing | POLICY | UI-14 | SEC-015 | Authorization · FR-032 · 6.1 | | PLANNED |
| FR-033 | Windows desktop | HOST | UI-03 | SEC-006 | Desktop · FR-033 · 10 | | PLANNED |
| FR-034 | Android local model | HOST | UI-08 | SEC-010 | Offline · FR-034 · 10 | | PLANNED |
| FR-035 | History selection | APP | UI-12 | SEC-016 | Preference · FR-035 · 6.1 | | PLANNED |
| FR-036 | History storage boundaries | STORE | UI-08 | SEC-016 | Persistence · FR-036 · 6.1 | | PLANNED |
| FR-037 | Replacement phone history | STORE | UI-08 | SEC-015 | Recovery · FR-037 · 6.1 | | PLANNED |
| FR-038 | Independent retention settings | APP | UI-12 | SEC-017 | Preference · FR-038 · 6.1 | | PLANNED |
| FR-039 | Personal retention evaluation | STORE | UI-12 | SEC-017 | Boundary · FR-039 · 6.1 | | PLANNED |
| FR-040 | Confirm each cleanup | APP | UI-12 | SEC-017 | Consent · FR-040 · 6.1 | | PLANNED |
| FR-041 | Enable and revoke automatic cleanup | STORE | UI-12 | SEC-017 | Revocation · FR-041 · 6.1 | | PLANNED |
| FR-042 | Selective encrypted backup | STORE | UI-15 | SEC-018 | Round trip · FR-042 · 6.1 | | PLANNED |
| FR-043 | Credential and approval exclusion | STORE | UI-15 | SEC-018 | Isolation · FR-043 · 6.1 | | PLANNED |
| FR-044 | Safe restore and conflict handling | STORE | UI-15 | SEC-019 | Recovery · FR-044 · 6.1 | | PLANNED |
| FR-045 | Persistent sessions by default | SESSION | UI-06 | SEC-020 | Continuity · FR-045 · 7.1, 8.3 | | PLANNED |
| FR-046 | Temporary selection and fallback | SESSION | UI-06 | SEC-003 | Capability · FR-046 · 7.1, 8.3 | | PLANNED |
| FR-047 | Disconnect and end session | SESSION | UI-06 | SEC-020 | Lifecycle · FR-047 · 7.1, 8.3 | | PLANNED |
| FR-048 | Optional Telegram setup | SETUP | UI-16 | SEC-021 | Pairing · FR-048 · 8.5 | | PLANNED |
| FR-049 | Minimal VPS alerts | NOTIFY | UI-11 | SEC-012 | Delivery · FR-049 · 8.5 | | PLANNED |
| FR-050 | Deactivate Telegram alerts | NOTIFY | UI-16 | SEC-021 | Revocation · FR-050 · 8.5 | | PLANNED |
| NFR-001 | Routing accuracy | SESSION | UI-06 | SEC-004 | Stress · NFR-001 · 7.1 | | PLANNED |
| NFR-002 | Interruption safety | SESSION | UI-06 | SEC-008 | Fault · NFR-002 · 7.1 | | PLANNED |
| NFR-003 | UI response | APP | UI-06 | SEC-004 | Performance · NFR-003 · 7.1 | | PLANNED |
| NFR-004 | Isolation under failure | LINK | UI-03 | SEC-004 | Integration · NFR-004 · 7.1 | | PLANNED |
| NFR-005 | Secret exposure | STORE | UI-10 | SEC-005 | Inspection · NFR-005 · 7.1 | | PLANNED |
| NFR-006 | Accessibility | APP | UI-04 | SEC-007 | Accessibility · NFR-006 · 7.1 | | PLANNED |
| NFR-007 | Language coverage | APP | UI-12 | SEC-007 | Catalog · NFR-007 · 7.1 | | PLANNED |
| NFR-008 | Development budget | NOTIFY | UI-11 | SEC-012 | Budget · NFR-008 · 7.1 | | PLANNED |
| NFR-009 | Unattended setup | SETUP | UI-04 | SEC-003 | Negative · NFR-009 · 7.1 | | PLANNED |
| NFR-010 | Session endurance | SESSION | UI-06 | SEC-008 | Endurance · NFR-010 · 7.1 | | PLANNED |
