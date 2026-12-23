# Phase 02 · App lock, practice and consent

| Period | Status | Commit range or PR | Planning versions |
| --- | --- | --- | --- |
| 2026-12-24 | Done | `f70d6cd` (+ Phase 02 commit) | Plan 0.2, Blueprint 0.9, Guidelines 0.3, Roadmap 0.2, PRD/Security/Design 0.8 |

## 1. Goal and scope

Establish the selected Native Android Kotlin workspace ([DEC-015](../decisions/DEC-015-mobile-stack.md)) and implement Phase 02 targets: `FR-001`, `FR-002`, `FR-003`, `FR-009`, `FR-023`, `FR-027`, and `NFR-009`, across screens `UI-01`, `UI-04`, `UI-06`, `UI-10`, and `UI-12`, and controls `SEC-001`, `SEC-003`, `SEC-005`, and `SEC-013`.

Excluded from Phase 02: SSH networking (Phase 03), terminal PTY (Phase 04), agent control (Phase 05), Chat/history (Phase 07), and donations/payments. The Android manifest declares zero `INTERNET` permission to enforce `SEC-001` offline isolation at the OS level.

## 2. What was built

| Component | File path | Observed behavior | Requirement | Evidence |
| --- | --- | --- | --- | --- |
| Gradle 9.6.1 multi-module scaffold | `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `core/build.gradle.kts`, `apps/android/build.gradle.kts` | AGP `9.3.3`, Kotlin `2.4.21`, Compose `1.12.1`, Material3 `1.4.0`, `compileSdk = 37`, `minSdk = 26`, `targetSdk = 36` | Phase 02 step 1 | Offline `:core:test`, `:apps:android:assembleDebug`, `:apps:android:lintDebug` |
| Core contracts and models | `core/src/main/kotlin/com/mythen/core/Models.kt` | Defines `AppLocale`, `LockTimeout`, `LaunchRoute`, `ConsentOutcome`, `RecoveryAction`, `RedactedEvent` (nullable `effectCount`), `SessionSnapshot`, `ConsentRequest`, `ConsentResult`, `PersistedAppState` | `FR-001` to `FR-003`, `FR-009`, `FR-023`, `NFR-009` | 21/21 JUnit 4 tests |
| Versioned store and backup rollback | `core/src/main/kotlin/com/mythen/core/Store.kt` | Initial v1 creation, reopen, `migrateFromV0` with backup-before-write, corrupt/interrupted migration fallback to backup, fail-closed `LockedUnavailable` | `FR-023`, `SEC-005` | `AppLockAndStoreTest` (8/8) |
| Practice transport, consent gate, controller | `core/src/main/kotlin/com/mythen/core/SetupAndConsent.kt` | `SampleOnlyTransport` (`liveCapable = false`), `ConsentGate` single-use context binding + `expirePendingOnDisconnect`, `MythenController` state machine, free feature access, redacted event log | `FR-001` to `FR-003`, `FR-009`, `FR-023`, `FR-027`, `NFR-009` | `OnboardingAndReplayTest` (5/5), `ConsentAndNfr009Test` (5/5), `FreeAccessAndRedactionTest` (3/3) |
| Android Keystore storage and device auth | `apps/android/src/main/kotlin/com/mythen/android/platform/AndroidPlatform.kt` | AES-256-GCM encrypted store (`mythen.store.v1`) with temp-then-rename atomic writes + backup, zero plaintext fallback, `DeviceAuthHelper` wrapping `KeyguardManager` | `FR-023`, `SEC-005` | Debug APK compile, lint, and cold launch on physical phone |
| Bilingual `en`/`id` catalog | `apps/android/src/main/kotlin/com/mythen/android/strings/MythenStrings.kt` | 74 strings covering all `DESIGN.md` sample labels verbatim in both locales | `FR-024` baseline, `UI-01`, `UI-04`, `UI-10`, `UI-12` | Verified on physical Android 12 phone (`id` locale) |
| Compose UI and `MainActivity` | `apps/android/src/main/kotlin/com/mythen/android/ui/MythenTheme.kt`, `Screens.kt`, `MainActivity.kt` | `DESIGN.md` light/dark tokens, `FLAG_SECURE`, `48 dp` min touch targets, `heading()` semantics, `UI-10`, `UI-01`, `UI-06`, `UI-04`, `UI-12` | `FR-001` to `FR-003`, `FR-009`, `FR-023`, `FR-027`, `NFR-009` | `assembleDebug`, `lintDebug`, and USB launch smoke check |

## 3. Deviations

| Plan | Actual behavior | Reason | CR or DEC |
| --- | --- | --- | --- |
| `compileSdk = 36` | Set `compileSdk = 37` (`targetSdk = 36`, `minSdk = 26` unchanged) | Cached `androidx.compose.*:1.12.1` and `androidx.lifecycle:2.11.0` AAR metadata require compiling against API 37 | Local SDK `android-37.0` already installed |
| Pure JVM toolchain declaration (`jvmToolchain(17)`) | Uses `java.sourceCompatibility/targetCompatibility = 17` and Kotlin `jvmTarget = JVM_17` on Studio JBR `25.0.4` | Only OpenJDK `25.0.4` is installed locally; avoids downloading JDK 17 | Keeps IDR 0 local build path |
| First-time wrapper download | First offline run missed `org.jetbrains.kotlin.jvm:2.4.21` plugin marker; resolved once online, then all builds/tests ran `--offline` | Toolchain cache lacked JVM plugin marker and JUnit 4 JAR | Documented in `GUIDELINES.md` and `AGENTS.md` |

## 4. Reproduction

Run from the repository root in Windows PowerShell with `JAVA_HOME` pointing to Android Studio's bundled JBR (`OpenJDK 25.0.4`) and `local.properties` containing `sdk.dir` (gitignored).

```powershell
$env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
.\gradlew.bat :core:test --offline --no-daemon
.\gradlew.bat :apps:android:assembleDebug :apps:android:lintDebug --offline --no-daemon
adb -d install -r apps/android/build/outputs/apk/debug/android-debug.apk
adb -d shell am start -W -n com.mythen.app/com.mythen.android.MainActivity
```

## 5. Verification evidence

| Check | Command | Observed result | Date | Status | Coverage and limits |
| --- | --- | --- | --- | --- | --- |
| Gradle wrapper bootstrap | `gradle wrapper --gradle-version 9.6.1 --no-daemon` | `BUILD SUCCESSFUL` (`gradlew`, `gradlew.bat`, `gradle-wrapper.jar`) | 2026-12-24 | `[VERIFIED: gradle wrapper, 2026-12-24]` | Required one online resolution for `org.jetbrains.kotlin.jvm:2.4.21` |
| Core JVM unit tests (offline) | `.\gradlew.bat :core:test --offline --no-daemon` | `BUILD SUCCESSFUL`; 21/21 JUnit 4 tests passed (0 failures, 0 errors, 0 skipped) | 2026-12-24 | `[VERIFIED: :core:test --offline, 2026-12-24]` | Covers `FR-001` to `FR-003`, `FR-009`, `FR-023`, `FR-027`, `NFR-009`, `SEC-001`, `SEC-003`, `SEC-005`, `SEC-013` logic |
| Android debug build and lint (offline) | `.\gradlew.bat :apps:android:assembleDebug :apps:android:lintDebug --offline --no-daemon` | `BUILD SUCCESSFUL in 3m 40s`; `android-debug.apk` (`18,773,599` bytes); lint HTML/SARIF generated with zero fatal errors | 2026-12-24 | `[VERIFIED: assembleDebug + lintDebug --offline, 2026-12-24]` | Unstripped `libandroidx.graphics.path.so` info note only |
| APK permission check | `aapt2 dump permissions apps/android/build/outputs/apk/debug/android-debug.apk` | Only `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`; zero `INTERNET` permission | 2026-12-24 | `[VERIFIED: aapt2 dump permissions, 2026-12-24]` | Enforces `SEC-001` offline isolation at OS manifest level |
| Physical phone install & launch | `adb -d install -r`, `am start -W`, `pidof`, `dumpsys meminfo`, `logcat`, `uiautomator` | Physical Android 12 (API 31, `arm64-v8a`) phone over USB (no emulator): `Success`, cold launch `4342 ms`, `TOTAL PSS: 140789 KB` (`RSS: 217848 KB`), zero `logcat` errors; `UI-10` lock screen rendered in Indonesian (`Mythen terkunci`, `Buka kunci Mythen`, `Mode offline: tanpa izin jaringan`) | 2026-12-24 | `[VERIFIED: adb -d physical phone, 2026-12-24]` | Initial launch and lock screen verified; interactive unlock, onboarding, consent, and replay walkthrough pending owner check |
| Interactive device walkthrough | Unlock -> Practice -> Skip -> Workspace draft -> Consent decline/approve/disconnect/unknown -> Settings EN/ID -> Replay tutorial -> Exit preserving draft | Owner completed interactive walkthrough on physical Android 12 (API 31, `arm64-v8a`) USB phone with zero reported defects | 2026-12-24 | `[VERIFIED: owner physical-phone walkthrough, 2026-12-24]` | Dedicated TalkBack and 200% font-scale audit remains open for Phase 11 (`NFR-006`, `NFR-007`) |

## 6. Security checks

- `SEC-001`: Zero `INTERNET` permission in `AndroidManifest.xml` (verified via `aapt2 dump permissions`); `SampleOnlyTransport.liveCapable == false` enforced in `MythenController`.
- `SEC-003`: `ConsentGate` binds single-use consent to `host|account|destination|operation|maskedArguments|expiresAtMs` and invalidates pending previews on disconnect (`expirePendingOnDisconnect` executes 0 steps across 10 expired previews).
- `SEC-005`: `FLAG_SECURE` enabled on `MainActivity`; `allowBackup="false"`; `KeystoreProtectedStorage` uses Android Keystore AES-256-GCM with zero plaintext fallback and fails closed to `LockedUnavailable`; `RedactedEvent` keeps `effectCount = null` for `UNKNOWN` and excludes drafts/secrets.
- `SEC-013`: `canAccessFeature` always returns `true` even when `donationUrlReachable == false`.

## 7. Known issues and debt

| Description | Impact | Proposed action |
| --- | --- | --- |
| Dedicated TalkBack and 200% text-scaling audit | Full accessibility qualification remains scheduled for Phase 11 (`NFR-006`, `NFR-007`) | Re-audit all screens with TalkBack and 200% font scale in Phase 11 |
| Debug APK is `18.77 MB` due to unminified Compose debug + `material-icons-extended` | Normal for debug build | Evaluate R8 shrinking and icon subsetting before release qualification (Phase 11) |
| Non-fatal warning: `libandroidx.graphics.path.so` unstripped during debug packaging | Cosmetic debug packaging warning | Review NDK stripping config if release build warrants it |

## 8. Configuration, schema and API changes

- Added Gradle `9.6.1` wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/*`), `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `core/build.gradle.kts`, and `apps/android/build.gradle.kts`.
- Updated `.gitignore` to ignore `/local.properties`, `/.gradle/`, `**/build/`, `/.idea/`, `*.iml`, `*.jks`, and `*.keystore` alongside `/trials/flutter/` and `/bridge/`.
- Initial `PersistedAppState` schema version `1` with v0 migration and backup rollback in `VersionedAppStore`.

## 9. Changelog entries

- [added-phase-02-lock-and-onboarding.md](../changelog/unreleased/added-phase-02-lock-and-onboarding.md)
- [added-phase-02-consent-preview.md](../changelog/unreleased/added-phase-02-consent-preview.md)

## 10. Next steps

1. Phase 02 is complete with `FR-001`, `FR-002`, `FR-003`, `FR-009`, `FR-023`, `FR-027`, and `NFR-009` marked `VERIFIED` in the [matrix](../traceability.md).
2. Begin [Phase 03](../planning/phases/03-ssh.md): personal SSH profiles, explicit host-identity verification (`UI-03`, `SEC-002`), key/password login (`FR-008`), `LRN-001` Ed25519/X25519 crypto support, and `LRN-002` in-app keygen + file-picker import + `BEGIN`/`END` boundary validation.
3. Carry TalkBack and 200% text-scaling audit into Phase 11 (`NFR-006`, `NFR-007`).
