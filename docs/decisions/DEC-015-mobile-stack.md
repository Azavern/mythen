# DEC-015 · Select Native Android Kotlin for the mobile client

Accepted · Recorded 2026-12-24 · Product owner decision following Phase 01 evidence

## 1. Context

Phase 01 evaluated shortlisted Android candidates after [DEC-014](DEC-014-exclude-flutter.md) permanently excluded Flutter and Dart. Development runs on a Windows PC and a physical Android 12 (API 31, `arm64-v8a`) phone over USB with zero incremental spend ([DEC-007](DEC-007-access.md)).

## 2. Options and trade-offs

| Option | Benefit | Limitation |
| --- | --- | --- |
| Native Android Kotlin | Verified JVM suite (`13/13`), offline APK + OS Keystore + locale/paste UI on physical phone, USB loopback SSH lab, and real-VPS Ed25519 SSH on physical phone using existing Android Studio/SDK at IDR 0 | Requires a separate Windows desktop UI path later in Phase 14; Gradle setup and production SSH library still need Phase 02/03 hardening |
| Tauri 2 and Rust | Verified JS routing model (`8/8`) and standalone Rust receiver tests (`4/4`); potential future Windows UI and Rust reuse | Android APK build and WebView recreation remain blocked locally due to missing Rust Android targets, NDK, and CMake |
| Flutter and Dart | None in scope | Permanently excluded by product owner under [DEC-014](DEC-014-exclude-flutter.md) |

## 3. Decision

Select **Native Android Kotlin** as the mobile client stack for Phase 02 onward. Build the Android entry point, core contracts, and fixtures under the layout in [Blueprint section 12](../planning/BLUEPRINT.md#12-proposed-repository-layout). This decision does not lock the Windows desktop stack (Phase 14), final `minSdk`/`targetSdk` range, or production SSH library (`SSHJ` vs `JSch` + `bcprov`); validate those during Phase 02 and Phase 03.

## 4. Consequences

Phase 01 concludes with a selected Android stack. Remaining physical-phone NFR measurements (TalkBack, 200% text scaling, tap-to-frame p95 latency, battery, 30-minute endurance, and process death) carry forward as mandatory verification gates in Phase 02 through Phase 11.

Apply [LRN-001](../learnings/LRN-001-jsch-android-ed25519-bcprov.md) (Ed25519/X25519 crypto support on API < 33) and [LRN-002](../learnings/LRN-002-ssh-key-import-ux.md) (in-app keygen, file-picker import, and PEM/OpenSSH boundary validation) in Phase 03. Keep disposable `trials/` prototypes separate from production `apps/android/` modules and never carry prototype debug keys into Phase 02.

[Decision index](README.md) · [Phase 01 evidence](../implementation/phase-01-trial.md) · [Phase 02 plan](../planning/phases/02-foundation.md) · [Blueprint](../planning/BLUEPRINT.md)
