# Implementation records

Create one record per authorized milestone from [the template](_template.md). Name it `phase-NN-slug.md`. Record what the code and dated commands show, including failures. Keep a phase near 300 lines and split by topic when needed. Add a row here and link its evidence from the [matrix](../traceability.md).

The Android application uses native Kotlin under [DEC-015](../decisions/DEC-015-mobile-stack.md). The [matrix](../traceability.md) distinguishes implementation from verification. Read [personal qualification](phase-11-personal.md) for the latest integrated build, device coverage and outstanding checks. Earlier fixture reports cover only the revision and environment that produced them.

Source paths in the integration records are relative to `core/src/main/kotlin/com/mythen/core/` or `apps/android/src/main/kotlin/com/mythen/android/`. JVM tests are under `core/src/test/kotlin/com/mythen/core/`. Inspect per-suite reports after a successful run from the repository root.

```powershell
Get-ChildItem -LiteralPath 'core/build/test-results/test' -Filter 'TEST-*.xml' |
    ForEach-Object { ([xml](Get-Content -LiteralPath $_.FullName -Raw)).testsuite } |
    Select-Object name, tests, failures, errors, skipped, timestamp
```

| Number | Name | Status | Planning version | Record |
| --- | --- | --- | --- | --- |
| 01 | Android feasibility trial | Done | Roadmap 0.2, Blueprint 0.9 | [phase-01-trial.md](phase-01-trial.md) |
| 02 | App lock, practice and consent | Done | Roadmap 0.2, Blueprint 0.9 | [phase-02-foundation.md](phase-02-foundation.md) |
| 03 | Personal SSH and host identity | Partial | Roadmap 0.2, Blueprint 0.9 | [phase-03-ssh.md](phase-03-ssh.md) |
| 04 | Mobile terminal and session selection | Partial | Roadmap 0.2, Blueprint 0.9 | [phase-04-terminal.md](phase-04-terminal.md) |
| 05 | CLI setup and supervised agents | Partial | Roadmap 0.2, Blueprint 0.9 | [phase-05-agents.md](phase-05-agents.md) |
| 06 | Session continuity and control | Partial | Roadmap 0.2, Blueprint 0.9 | [phase-06-continuity.md](phase-06-continuity.md) |
| 07 | History stores and text Chat | Partial | Roadmap 0.2, Blueprint 0.9 | [phase-07-chat.md](phase-07-chat.md) |
| 08 | Provider guides and first response | Partial | Roadmap 0.2, Blueprint 0.9 | [phase-08-providers.md](phase-08-providers.md) |
| 09 | Personal cleanup, backup and restore | Partial | Roadmap 0.2, Blueprint 0.9 | [phase-09-recovery.md](phase-09-recovery.md) |
| 10 | Activity, Android alerts and Telegram | Partial | Roadmap 0.2, Blueprint 0.9 | [phase-10-alerts.md](phase-10-alerts.md) |
| 11 | Personal Android qualification | Partial | Roadmap 0.2, Blueprint 0.9 | [phase-11-personal.md](phase-11-personal.md) |
