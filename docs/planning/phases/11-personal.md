# Phase 11 · Personal Android qualification

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Review physical-device, integration, privacy and cost evidence for all 53 personal requirements.

**Prerequisites.** [08](08-providers.md), [09](09-recovery.md), [10](10-alerts.md)

**Delivery targets.** FR-024, NFR-005, NFR-006, NFR-007, NFR-008, NFR-010

## 1. Build in order

1. Freeze a candidate revision and its supported matrix. Collect [phase records](../../implementation/README.md) for 02–10. Rebuild the Android client from a clean Windows checkout using the selected versions. Record package provenance and verify a fresh install plus upgrades from populated prior fixtures.
2. Evaluate all 43 personal FR rows and all ten NFR rows in the [matrix](../../traceability.md). Resolve every missing scenario, dependency and affected control. FR-028 through FR-034 stay outside personal acceptance. Record actual evidence by version, target and locale. Report unaffordable or unavailable live paths as untested.
3. Test personal screens UI-01 through UI-12, UI-15 and UI-16 in English and Indonesian. Check loading, empty, unavailable, stale, failure, refusal and success states. Compare all required locale keys and literal executable examples. Repeat keyboard-open, long-name, rotation, 200% text and TalkBack tests. Preserve the original output and verify initial and final focus.
4. Conduct a separate novice and expert walkthrough using consented test environments. From zero, explain the plan, cost and recovery console before using a prepared host. For experienced users, skip in one action and launch existing work. Verify replay preserves progress. Keep practice and manual CLI confirmation outside the verified reply metric.
5. Record resource use, dependency review, privacy failures, known limitations, rollback and evidence gaps. Repeat relevant scenarios after each correction on the actual candidate revision. Have an independent reviewer inspect security and data changes before recommending stability.

## 2. Exit checks

| Suite | Evidence required |
| --- | --- |
| Personal routes | One real supported Agent decision, complete responses on advertised routes, supported CLI sign-in, terminal and verified history with helper declined, plus the missing-prerequisite cases. No hidden server dependency |
| Session safety | Repeat the four interruption boundaries and 100 selections under output, isolated outage, concurrent edit, stop, expired setup previews and 30-minute physical-device endurance. Record process death separately. A temporary draft must not persist to improve a score |
| Privacy and recovery | Three distinct synthetic secrets with beginning, middle and end markers. No complete value or marker in diagnostics. Repeat lost phone, trust replacement, cleanup revocation and all seven backup combinations |
| Accessibility and language | Complete setup, reconnect and approval at 200% text with TalkBack in both locales. No missing action, missing catalog key or changed executable text |
| Delivery and cost | Android permission granted and denied, closed-app Telegram receipt on a separately approved destination, stale and revoked routes. Run the offline suite with no billed request and IDR 0 of required new spend. With donations unreachable all features remain available |
| Proposed usability metric | Report verified completions among five first-time testers against the proposed four-of-five goal. Include blocked and abandoned attempts, first failing step and help requested. Keep procurement and download time separate. Revisit provisional targets with the measured results |

## 3. Handoff and recovery

A wrong destination, unauthorized action, leaked history, stale approval, duplicate effect or unresolved mandatory check prevents a stability claim. Retain failures and release limitations in the record. If required live evidence is missing, continue independent fixes and keep the review partial. Narrowing a required baseline needs a change review.

Submit the personal stability evidence to the owner before opening later milestones. Keep the last compatible build and protected data for recovery. Use the [release plan](../RELEASE.md) only for a separately authorized release. Distribution is independent of the decision to start later development.
