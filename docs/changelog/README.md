# Change fragments and releases

Write one small Markdown file per user-visible or operator-visible change in [unreleased](unreleased/). Keep that directory free of an index. Empty directories contain only a tracking marker until the first entry. Link a released summary from the [root changelog](../../CHANGELOG.md).

## 1. Writing a fragment

Use `<type>-<ID>-<slug>.md` or `<type>-<slug>.md`. Allowed types are added, changed, deprecated, removed, fixed and security. Use security for a vulnerability fix or control change. Avoid disclosure of sensitive details before a patch is available.

Write one to three active sentences in at most five body lines. Include a date, breaking flag and a refs list of relevant FR, NFR, SEC, CR and DEC identifiers or an empty list. Phase and PR fields are optional. Add a fragment in the same change as the behavior. A draft wording change has no product fragment.

Illustrative format only. No feature has shipped.

```markdown
---
type: fixed
refs: [FR-015, SEC-008]
date: 2026-12-23
breaking: false
---
The session picker now distinguishes matching labels on different hosts.
```

## 2. Release procedure

1. Check approvals, outstanding change requests, known issues, matrix evidence, security findings and fragment validity.
2. Obtain owner authorization for a release. Review the declared public API and versioning contract before the first release. Proposed convention uses a major change for breaking behavior, minor for additions and patch for other fixes.
3. Group reviewed fragments by type in `releases/vX.Y.Z.md`. Include version, date, phase links, comparison link and one line per change with references.
4. Add one row to the root index, update phase links and remove only the aggregated fragments in the same release commit.
5. Verify links, corresponding source access, dependency notices and the release artifact. Update the [handoff](../_meta/STATUS.md) after verification.

## 3. Release example

Fictional example of the format. Replace example references with actual links at release time.

```markdown
# Release v0.1.1

2026-12-23 · Example recovery phase · Comparison from v0.1.0 to v0.1.1

## Fixed

- The session picker now distinguishes matching labels on different hosts. FR-015, SEC-008
```

Follow [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/) and [Semantic Versioning](https://semver.org/).
