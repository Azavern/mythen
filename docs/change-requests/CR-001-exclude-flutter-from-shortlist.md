# CR-001 · Exclude Flutter and Dart from candidate shortlist

| Metadata | Value |
| --- | --- |
| ID and date | CR-001, 2026-12-24 |
| Author and status | Engineering agent (agy), Accepted (2026-12-24) |
| Decision basis | [DEC-014](../decisions/DEC-014-exclude-flutter.md) |
| Documents | DISCOVERY.md, PLAN.md 0.2, Blueprint 0.9, Guidelines 0.3, Roadmap 0.2, Phase 01 trial, platforms.md |

**Trigger.** On 2026-12-24 the product owner confirmed an absolute decision not to use Flutter or Dart for Mythen and confirmed Phase 01 scope as native Kotlin (reference) plus Tauri 2 (second candidate), keeping `trials/flutter/` local, untouched, and excluded from Git.

| Document | Before | After |
| --- | --- | --- |
| [DISCOVERY.md](../_meta/DISCOVERY.md) | Compare Tauri, Flutter and native implementations | Narrow comparison to Kotlin reference and Tauri; link DEC-014 and CR-001 |
| [PLAN.md](../_meta/PLAN.md) (`0.1` -> `0.2`) | Compare native Kotlin, Tauri and Flutter | Compare native Kotlin reference and Tauri; note Flutter/Dart exclusion |
| [BLUEPRINT.md](../planning/BLUEPRINT.md) (`0.8` -> `0.9`) | Three-candidate Android shortlist including Flutter/Dart, `xterm`, and `dartssh2` | Remove Flutter/Dart row and package notes; link DEC-014 |
| [GUIDELINES.md](../planning/GUIDELINES.md) (`0.2` -> `0.3`) | Dart naming example and Flutter tooling row | Remove Dart and Flutter entries from candidate tables |
| [ROADMAP.md](../planning/ROADMAP.md) (`0.1` -> `0.2`) | Phase 01 to 02 lists Kotlin, Tauri and Flutter | List Kotlin reference and Tauri only; update referenced versions |
| [01-trial.md](../planning/phases/01-trial.md) | Three candidates and Flutter/Dart vertical slice row | Two candidates (Kotlin reference and Tauri); remove Flutter/Dart row |
| [platforms.md](../research/platforms.md) | Flutter/Dart active candidate and Flutter desktop option | Mark Flutter/Dart excluded per DEC-014; keep Kotlin and Tauri |
| [2026-12-23-consistency.md](../_meta/audits/2026-12-23-consistency.md) | Historical Gate 3 audit snapshot | Preserved unchanged as historical record |
| [STATUS.md](../_meta/STATUS.md) | Lists Kotlin, Tauri and Flutter and 13 decisions | To be synced by codex with DEC-014 and confirmed Phase 01 scope |

- **Impact.** No FR, NFR, UI, or SEC acceptance criteria change; all 60 requirements remain PLANNED and no production stack is selected. Phase 01 avoids unavailable Flutter/Dart SDK setup and removes maintenance risk from inactive packages (`xterm` 4.0.0) and unsafe defaults (`dartssh2`).
- **Options and owner resolution.** Options were: (1) retain three candidates (Kotlin, Tauri, Flutter), (2) compare native Kotlin reference and Tauri 2 only, or (3) evaluate native Kotlin alone; and for `trials/flutter/`, delete vs keep local outside Git. On 2026-12-24 the owner accepted option (2), permanently excluded Flutter and Dart, and directed that `trials/flutter/` remain local, untouched, never staged, committed, or deleted.
- [x] Record owner decision in [DEC-014](../decisions/DEC-014-exclude-flutter.md) and index it.
- [x] Revise `DISCOVERY.md`, `PLAN.md` (`0.2`), `BLUEPRINT.md` (`0.9`), `GUIDELINES.md` (`0.3`), `ROADMAP.md` (`0.2`), `01-trial.md`, and `platforms.md` while preserving the historical Gate 3 audit.
- [x] Verify all documentation links and reverse mappings with `node docs/_meta/check-docs.mjs`.
- [ ] Sync `docs/_meta/STATUS.md` with `DEC-014` and confirmed Phase 01 scope (owned by `codex`).
- **Outcome.** Accepted by the product owner on 2026-12-24. Revisions applied and verified offline.

[Change request index](README.md) · [DEC-014](../decisions/DEC-014-exclude-flutter.md)
