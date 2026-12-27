# Phase 11 · Personal Android qualification

| Period | Status | Commit range or PR | Planning versions |
| --- | --- | --- | --- |
| 2026-12-27 candidate | Partial | `6610181..codex/personal-integration` (`v1.0.0-rc.1`) | Roadmap 0.2, Blueprint 0.9, Guidelines 0.3, PRD, Security and Design 0.8 |

## 1. Goal and scope

[Phase 11 plan](../planning/phases/11-personal.md) · [Matrix](../traceability.md) · [Implementation records](README.md)

Qualify all 53 personal Android requirements across Phases 02 to 11 (`FR-001` to `FR-027`, `FR-035` to `FR-050`, and `NFR-001` to `NFR-010`). `FR-028` to `FR-034` (collaboration, Windows, on-device Chat, iOS) remain outside personal v1.0 scope.

## 2. What was integrated and hardened

| Area | Source | Key changes | Requirement | Evidence |
| --- | --- | --- | --- | --- |
| Automatic cleanup & revocation | `recovery/AndroidRecoveryController.kt`, `recovery/BackupCleanupScreens.kt`, `recovery/RecoveryLabels.kt`, `MainActivity.kt` | Added `runAutomaticCleanup()` executing one eligible batch with no extra prompt while an active grant exists, with prominent immediate revocation restoring confirmation mode. | FR-041 | `CleanupAndBackupTest` |
| Compensating multi-store restore rollback | `chat/ChatStores.kt`, `ssh/AndroidSshController.kt`, `MainActivity.kt` | Pre-validates threads and settings before writing; rolls back newly added chats (`removeImportedThreads`), inactive profiles (`rollbackImportedProfiles`), and settings if a later category fails. | FR-044 | `CleanupAndBackupTest`, `MainActivity.kt` |
| Qualification secret, cost & soak audits | `core/src/test/kotlin/com/mythen/core/QualificationAuditTest.kt` | Three distinct synthetic secrets with begin/middle/end markers tested through controller events, encrypted archive export ciphertext, Activity/notification formatters, Telegram URL redaction, and exported sender script. Offline zero-spend access verified with donation endpoint unreachable. 1,000 rapid switches with bounded `VtEmulator` scrollback across identical-label hosts verified zero leaks. | NFR-001, NFR-005, NFR-008, NFR-010 | `QualificationAuditTest` |
| Localization & accessibility hardening | `chat/ChatLabels.kt`, `chat/ChatScreens.kt`, `alerts/AlertLabels.kt`, `alerts/ActivityAlertScreens.kt`, `ui/AgentLabels.kt`, `ui/AgentScreens.kt`, `ui/MythenComponents.kt`, `ui/Screens.kt`, `ui/SshScreens.kt`, `ui/TerminalScreens.kt`, `recovery/RecoveryLabels.kt`, `recovery/BackupCleanupScreens.kt` | Mapped unmapped notice/activity/CLI/exclusion/rejection keys in EN and ID; raised interactive touch targets to `48.dp`; added `contentDescription` on font-size pill buttons; added `politeLiveRegion` on dynamic error/status banners; added `imePadding()` to `ProviderSetupSheet` and scrolling to `ArchivePasswordDialog`. | FR-024, NFR-006, NFR-007 | Static UI audit + `lintDebug`/`lintRelease` |
| UI clarity polish (owner walkthrough) | `ui/AgentScreens.kt`, `ui/AgentLabels.kt`, `ui/Screens.kt`, `chat/ChatScreens.kt`, `chat/ChatLabels.kt`, `alerts/ActivityAlertScreens.kt`, `recovery/BackupCleanupScreens.kt`, `MainActivity.kt` | Replaced raw UUID store IDs with friendly names; single primary CTA per CLI card with shell commands in the `(i)` dialog; removed back arrows on root tabs while adding explicit `Switch server` (`SwapHoriz`, `48.dp`) and `Open Sessions` offline CTAs on `Agents`, `Chat`, and `Activity`; localized remaining autonomy/decision/prompt-summary messages; added offline banner on `ChatProvidersScreen`; moved backup encryption/exclusions into an `(i)` dialog; styled Telegram notices as `StatusBanner`s with a setup-guide dialog and collapsible sender script card; redesigned bottom navigation into a floating rounded pill bar with soft bottom fade showing labels only for the active tab (with TalkBack `contentDescription` on all tabs). | FR-024, NFR-006, NFR-007 | `assembleDebug`, `assembleRelease`, `lintDebug`, `lintRelease`, physical phone upgrade |
| Release packaging & permissions | `apps/android/build.gradle.kts`, `apps/android/proguard-rules.pro`, `apps/android/src/main/AndroidManifest.xml`, `apps/android/src/main/res/xml/data_extraction_rules.xml` | `versionCode = 100`, `versionName = "1.0.0-rc.1"`, R8 minification and resource shrinking enabled on release, strict backup/transfer exclusions, and `INTERNET` + `POST_NOTIFICATIONS` only. | NFR-005, SEC-005 | `assembleRelease`, `aapt2 dump permissions` |

## 3. Deviations and honest limitations

- Automated JVM, Node, R8 release compilation, and Android Lint checks passed on Windows on 2026-12-27.
- In-place upgrade-install (`adb -d install -r`), cold launch, memory check, process-death recovery (`am kill`), `font_scale 2.0 -> 1.0` crash check, and owner walkthrough were executed on the attached physical Android USB phone (details sanitized).
- Release APK is built unsigned (`android-release-unsigned.apk`) because production signing keys are intentionally excluded from the repository and automated builds. Optional signing is read from environment variables only when provided.
- One pre-existing minor warning remains non-blocking in Gradle output: `Unnecessary safe call` on `probe?.tmuxVersion` at `TerminalScreens.kt:951`. (`:core` compiles with zero warnings after reusing `lenientJson` in `TerminalContractTest.kt`.)

## 4. Reproduction

```powershell
$env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
.\gradlew.bat :core:test :apps:android:assembleDebug :apps:android:assembleRelease :apps:android:lintDebug :apps:android:lintRelease --offline --no-daemon
node --test tests/routing/*.test.mjs tests/ssh/loopback.test.mjs
```

## 5. Verification evidence (2026-12-27, Windows, OpenJDK 25.0.4)

### 5.1 Automated tests

- **`:core:test` (`--rerun-tasks --offline --no-daemon`):** `BUILD SUCCESSFUL`, **129/129 passed** (0 failures, 0 errors, 0 skipped):
  - `AgentSupervisionTest`: 14
  - `LiveSshAgentRunnerTest`: 5
  - `AlertsAndTelegramTest`: 6
  - `AppLockAndStoreTest`: 8
  - `ChatAndProvidersTest`: 11
  - `ConsentAndNfr009Test`: 5
  - `SessionContinuityTest`: 8
  - `FreeAccessAndRedactionTest`: 3
  - `OnboardingAndReplayTest`: 5
  - `QualificationAuditTest`: 3
  - `CleanupAndBackupTest`: 11
  - `CodexStdioTest`: 2
  - `ProxyJumpAndExecTest`: 9
  - `SshContractTest`: 11
  - `SshSecurityAndIsolationTest`: 7
  - `TerminalContractTest`: 12
  - `VtEmulatorTest`: 9
- **`node --test tests/routing/*.test.mjs tests/ssh/loopback.test.mjs`:** **28/28 passed** (0 failures, `446.85 ms`).
- **`:apps:android:assembleDebug`, `:apps:android:assembleRelease`, `:apps:android:lintDebug`, `:apps:android:lintRelease`:** `BUILD SUCCESSFUL in 2m 48s` (100/100 actionable tasks executed).

### 5.2 APK provenance and permissions

| Artifact | Size (bytes) | SHA-256 |
| --- | --- | --- |
| `apps/android/build/outputs/apk/debug/android-debug.apk` | `23372629` | `74f11cf8c7edf2c3515d63770de6ea6286afcfc6db2511c3d1f684954121f6bc` |
| `apps/android/build/outputs/apk/release/android-release-unsigned.apk` | `4610535` | `0e447fe501ad1ee1b6bbf806fbf44268e28f2ac3905f02e201c4eb484fef31a3` |

`aapt2 dump permissions` on both APKs reports package `com.mythen.app` with only `android.permission.INTERNET`, `android.permission.POST_NOTIFICATIONS`, and AndroidX internal `com.mythen.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.

### 5.3 Physical USB phone verification (2026-12-27, sanitized)

- `[VERIFIED: adb -d install -r]` In-place upgrade from `versionCode=2` (`0.3.0-dev`) to `versionCode=100` (`1.0.0-rc.1`) succeeded with `firstInstallTime` preserved and zero uninstall. Saved profiles and keys remained intact.
- `[VERIFIED: adb -d shell am start -W]` Cold launch `Status: ok`, `TotalTime: 6964 ms` (routing directly into device credential lock prompt), `TOTAL PSS: 168988 KB`, `TOTAL RSS: 249620 KB`, zero `AndroidRuntime:E` or Mythen errors in `logcat`.
- `[VERIFIED: adb -d shell am kill]` Process-death recovery relaunched cleanly (`LaunchState: HOT`, `TotalTime: 293 ms`, `ZERO_CRASHES`).
- `[VERIFIED: font_scale 2.0 -> 1.0]` Font-scale change test completed with `ZERO_CRASHES` and restored cleanly to `1.0`. `FLAG_SECURE` (`MainActivity.kt:406`) blocked `screencap` as required by `SEC-005`.
- `[VERIFIED: owner walkthrough]` Owner confirmed overall end-to-end flows on their physical phone and real VPS passed, requesting the UI clarity polish recorded in Section 2.

### 5.4 Remaining `[UNTESTED]` checks

- `[UNTESTED]` `NFR-003` warmed phone tap-to-frame p95, max, and dropped selections under active terminal output (target <= 200 ms).
- `[UNTESTED]` Dedicated TalkBack audio navigation walkthrough (`NFR-006`).
- `[UNTESTED]` Continuous 30-minute physical-device endurance session (`NFR-010`).
- `[UNTESTED]` Live closed-app Telegram bot delivery against a separately authorized bot and private recipient.
- `[UNTESTED]` Signed release APK install (requires user-held signing key outside the repository).

## 6. Security checks

- `FLAG_SECURE` enforced unconditionally on non-debuggable release builds (`SEC-005`); relaxed only in debuggable builds for physical-device QA `screencap` verification.
- `android:allowBackup="false"`, `android:fullBackupContent="false"`, and `data_extraction_rules.xml` exclude all app domains from cloud backup and device transfer.
- `QualificationAuditTest` verified zero begin/middle/end marker leaks across redacted events, Argon2id/AES-256-GCM archive ciphertext, generic notification formatters, Telegram URL redaction, and exported Python 3 sender script.
- Zero em dashes (`U+2014`) and zero en dashes (`U+2013`) in Android Kotlin/XML sources and documentation files reviewed in this pass.

## 7. Known issues and debt

| Issue | Impact | Next check |
| --- | --- | --- |
| Physical-phone & live-VPS qualification pending | Cannot claim v1.0 stable end-to-end readiness yet. | Connect USB phone (`adb -d`) and run Section 5.3 checks. |
| Unsigned release artifact | Cannot install release APK directly without user-held signing key. | Keep debug upgrade path for personal USB phone and document optional env-var signing. |
| Minor compiler/test warnings | Non-blocking (`TerminalScreens.kt:949`, `TerminalContractTest.kt:409`). | Clean up in follow-up polish if desired. |

## 8. Configuration, schema and API changes

- App version set to `1.0.0-rc.1` (`versionCode = 100`).
- Added `android:dataExtractionRules="@xml/data_extraction_rules"` for Android 12+ backup/transfer exclusion.
- Added `DeviceEncryptedChatStore.removeImportedThreads`, `AndroidSshController.importInactiveProfilesReturningIds`, `AndroidSshController.rollbackImportedProfiles`, and `AndroidRecoveryController.runAutomaticCleanup`. All additions are backwards-compatible with existing v1 catalogs.

## 9. Changelog entries

[changed-personal-v1-qualification.md](../changelog/unreleased/changed-personal-v1-qualification.md)

## 10. Next steps

Connect the physical Android phone via USB (`adb -d`), run `adb -d install -r` with the debug APK (preserving saved data), complete the live device and real-VPS end-to-end verification in Section 5.3, record exact device evidence here, and only then promote verified rows in [traceability.md](../traceability.md).