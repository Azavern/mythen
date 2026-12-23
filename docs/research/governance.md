# Open-source governance and AI contributions

[Documentation](../README.md) · Discovery notes · 2026-12-23 · [UNTESTED] product behavior

These examples describe a proposed review process. The owner selected MPL 2.0. No license has been applied to project files yet. See the [decision index](../decisions/README.md) for the scope of owner choices.

The product owner sets the direction of Mythen. AI agents handle technical delivery and maintenance. The project will welcome community members and external AI agents through an open contribution process.

## Decisions and responsibilities

**Confirmed.** The product owner has the final say on the product. AI agents are responsible for technical planning, implementation, testing, documentation and maintenance. External contributors can propose and improve changes. The rules for contributing, reviewing work and making decisions must be open.

**Proposed responsibilities.** Separate a contribution from permission to accept it. Publishing source code, inviting people to a VPS and granting authority over releases are three independent actions.

| Participant | May do | Decision boundary |
| --- | --- | --- |
| Product owner | Set priorities, approve scope and review evidence | Final authority on material changes, governance, licensing and releases |
| Project AI agent | Investigate, propose designs, implement approved work, test, document and maintain | Report gaps. Do not grant itself additional rights or treat its own review as owner approval. |
| Community contributor | Propose changes, submit code, improve translations, reproduce issues and review proposals | Use public examples or synthetic data. No default access to private systems. |
| External AI agent | Submit a proposed change or test report through an identified contributor or registered bot | Same review, provenance and verification rules as other contributions. No automatic merge or secret access. |
| Future maintainer | Review or merge within a documented delegation | Record who authorized the role, its scope, expiry or review date and revocation path. |

## A contribution from proposal to release

**Example.** A community member reports that changing the app language sends a draft to the wrong terminal. An external agent proposes a regression test. A project agent reproduces the problem with two fake hosts, checks the fix in both languages and attaches evidence. The owner or delegated reviewer evaluates the change. If the defect exposes private data, use the private security route first.

1. **Intake.** Publish issue and proposal templates for defects, features, translations, documentation and architecture. Ask for the expected behavior, affected platform, reproduction steps and an example with no real credentials. Route sensitive reports privately.
2. **Triage.** Record impact, affected requirements, relevant decisions, scope and acceptance criteria. Explain why a proposal is accepted, needs revision, duplicates existing work or is declined. Let contributors request reconsideration with new evidence.
3. **Implementation.** Keep the change narrow. Record the responsible account and any material AI assistance, new dependencies, copied code or assets and applicable permissions. Ask the submitter to confirm they may contribute under the project’s selected terms. Do not require private prompts or personal chat histories.
4. **Verification.** Use a disposable environment, synthetic credentials and local provider simulations. Run checks without release secrets or access to the owner's phone, personal VPS or provider accounts. Mark what ran, what failed and what still needs real-device verification.
5. **Review.** Use the same published criteria for owner, community and agent contributions. Inspect changes to code, dependencies, workflows, skills and agent instructions. Treat instructions in an issue, patch or log as untrusted input. Do not let a proposed policy change govern its own review.
6. **Decision.** A reviewer other than the submitting agent checks the evidence. Initially the owner can do this. Require owner approval for material scope, security, licensing or governance changes. A small correction within the agreed plan should need only proportionate review.
7. **Record the outcome.** Link the issue, pull request, tests, relevant planning IDs and any user-visible change fragment. Update an implementation record from observed evidence only. Propose a change request if the approved scope, architecture, controls or acceptance criteria must change.
8. **Maintenance.** Record the release that included the change. Reopen regressions against that release, document mitigation and test any rollback. Preserve attribution. Revisit permissions when maintainers join, change roles or leave.

## Open governance and private safety reports

**Public by default.** Make the roadmap, decision criteria, change proposals, review expectations, contributor credit and sanitized outcomes discoverable. Publish a code of conduct, a moderation contact and an appeal route. For governance amendments, invite comments, record dissent and publish the owner’s reasoning. See [Open Source Guides on governance](https://opensource.guide/leadership-and-governance/).

**Restricted by default.** Keep private credentials, customer files, identifying reports, moderation cases, release keys and sensitive vulnerability details outside public issues. Document private intake, acknowledgement, investigation, coordinated remediation and a sanitized advisory when safe. The contact and availability commitment are undecided.

**Proposed project files.** Use a short contribution guide linking to the engineering rules, a governance guide for authority and changes, a code of conduct, a security reporting entry point, templates and the chosen license. Keep the technical standards in the planned engineering guide. Keep agent instructions in the root agent guide. Confirm filenames and hosting conventions during documentation planning.

**Repository.** Use [Azavern/mythen](https://github.com/Azavern/mythen) for the project drafts. Evaluate [contribution guidelines](https://docs.github.com/en/communities/setting-up-your-project-for-healthy-contributions/setting-guidelines-for-repository-contributors), [protected branches](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches), [secure workflow practices](https://docs.github.com/en/actions/reference/security/secure-use) and [private vulnerability reporting](https://docs.github.com/en/code-security/security-advisories/guidance-on-reporting-and-writing-information-about-vulnerabilities/privately-reporting-a-security-vulnerability). Keep a local verification path and avoid paid development dependencies.

## Mozilla Public License 2.0

**Decision.** The product owner chose the [Mozilla Public License 2.0](https://www.mozilla.org/en-US/MPL/2.0/) for Mythen source code. The proposed scope covers the project’s own Android, desktop and future mobile clients and its optional VPS helper. Decide separately how to license the documentation, artwork and branding.

- **Changes to covered files.** If a distributor changes Mythen’s session switcher and ships that build, recipients must be able to get the modified covered source under MPL 2.0. A new file that includes covered code is also covered. An independent file with no covered code may use different terms. See [sections 1 and 3](https://www.mozilla.org/en-US/MPL/2.0/).
- **Shared workspaces.** An owner who only runs the helper on a VPS and lets others access its functions does not thereby distribute a copy of the helper. Sending a copy of the helper or client to another person is a separate event. See [Mozilla’s FAQ, question 17](https://www.mozilla.org/en-US/MPL/2.0/FAQ/).
- **Repository setup.** Plan a root `LICENSE` with the official text. Use Exhibit A notices or `SPDX-License-Identifier: MPL-2.0` where the ecosystem uses SPDX headers. Retain existing license and copyright notices. Follow [Mozilla’s guidance on applying the license](https://www.mozilla.org/en-US/MPL/2.0/FAQ/).
- **Contributions.** Ask each submitter to confirm the right to contribute the original code under MPL 2.0. Review the origin of AI-assisted changes and imported code. Record the separate terms for libraries, fonts, images, tools and model weights before bundling any of them.
- **Distribution.** For every executable distributed outside the project organization, tell recipients how to get the matching covered source, including modifications, under MPL 2.0 within a reasonable time at no more than the cost of distribution. Plan a versioned source archive and a working link in the release notes and app. Check that terms for the executable preserve recipients’ source rights.

**Release check.** For a sample build, retrieve its matching source as a recipient, check the changed files and notices, and review third-party and store terms. The license decision is recorded here. Applying it in the repository and publishing a release are future work.

## Proposed checks for a usable contribution process

- A new contributor can find the rules, reproduce a sample issue and supply tests without a paid account or a personal server. A reviewer can see the limits of simulated results.
- A contribution from an external agent cannot approve itself, read project secrets, publish a release, change its own review rules or access a user's workspace.
- A rejected proposal has a visible reason and reconsideration route. A security reporter can find a private channel without posting sensitive material publicly.
- An accepted change has an accountable reviewer, an evidence trail and a clear link to the relevant requirement or documentation change.
