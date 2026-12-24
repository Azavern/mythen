# Phase 03 · Personal SSH and host identity

| Period | Status | Commit range or PR | Planning versions |
| --- | --- | --- | --- |
| 2026-12-24 | Partial | `fccc4bf` (+ working tree) | Plan 0.2, Blueprint 0.9, Guidelines 0.3, Roadmap 0.2, PRD/Security/Design 0.8 |

## 1. Goal and scope

Complete Phase 03 targets (`FR-005`, `FR-006`, `FR-007`, `FR-008`, `NFR-004`) across `UI-02`, `UI-03`, `UI-06`, and `UI-10`, and controls `SEC-002`, `SEC-004`, `SEC-005`, and `SEC-006`, incorporating [LRN-001](../learnings/LRN-001-jsch-android-ed25519-bcprov.md) and [LRN-002](../learnings/LRN-002-ssh-key-import-ux.md).

In the same pass, per owner request, compressed the custom app icon into WebP adaptive launcher icons and an in-app brand mark, and polished the entire Compose UI (`MythenTheme.kt`, `MythenComponents.kt`, `Screens.kt`, `SshScreens.kt`).

Excluded from Phase 03: interactive terminal PTY (Phase 04), agent supervision (Phase 05), live Chat/history (Phase 07), and unauthorized remote logins or VPS changes.

## 2. What was built

| Component | File path | Observed behavior | Requirement | Evidence |
| --- | --- | --- | --- | --- |
| Core SSH contracts & profile store | `core/src/main/kotlin/com/mythen/core/ssh/Ssh.kt` | Normalized `SshTarget` (lowercase host, `[ipv6]` unwrap), `HostPin`, `ProfileCatalog`, `HostReport` with `shellUsable`/`packageReadUsable`/`guidedSupported`, `isGuidedLinux`, `validatePrivateKeyBoundary` (`LRN-002`), `normalizePrivateKeyPem`, `VersionedSshProfileStore` | `FR-005`, `FR-006`, `FR-007`, `FR-008`, `SEC-002` | `SshContractTest` (9/9) |
| Hardened JSch transport | `core/src/main/kotlin/com/mythen/core/ssh/JschTransport.kt` | `mwiede/jsch:2.28.9` + `bcprov-jdk18on:1.87` (`LRN-001`), per-call deadline watchdog (`NFR-004`), `HOST_CHANGED` pre-auth refusal, `pin.algorithm` preference, post-KEX `IOException` classification, `auth.close()` for all variants, read-only OS/shell/package/SFTP inspection | `FR-005` to `FR-008`, `NFR-004`, `SEC-002`, `SEC-004`, `SEC-006` | `SshSecurityAndIsolationTest` (7/7) |
| Android Keystore keys & SSH controller | `apps/android/src/main/kotlin/com/mythen/android/ssh/DeviceKeys.kt`, `AndroidSshController.kt` | Separate `KeystoreProfileStorage` (`mythen.ssh.profiles.v1`), per-device EC `secp256r1` SSH keys, independent per-profile `SshAttempt`/`SshConnection` maps, lock-state enforcement, bounded `OpenDocument` key import, 60-second consent-gated inspection preview, zeroing transient secrets on lock/background/disconnect | `FR-006` to `FR-008`, `NFR-004`, `SEC-002`, `SEC-004`, `SEC-005` | `assembleDebug`, `lintDebug`, physical phone install/launch |
| Adaptive WebP app icon & brand mark | `apps/android/src/main/res/mipmap-*/`, `drawable-nodpi/ic_mythen_mark.webp`, `values/ic_launcher_background.xml`, `AndroidManifest.xml` | Compressed `4,665,849`-byte source PNG into 16 WebP files + 3 XML resources (`150,547` bytes total, `96.77%` saved); `ic_mythen_mark.webp` is `11,364` bytes | Brand & Android launcher quality | `aapt2 dump badging` confirms adaptive `ic_launcher.xml` across all densities |
| Polished Compose UI kit & screens | `apps/android/src/main/kotlin/com/mythen/android/ui/MythenTheme.kt`, `MythenComponents.kt`, `Screens.kt`, `SshScreens.kt`, `SshLabels.kt`, `MythenStrings.kt`, `MainActivity.kt` | Shared borderless tonal component kit, `widthIn(max = 600.dp)`, sticky top bars, `BackHandler`, `StatusPill` (icon+color+label), recessed `CodeBlock`, clean `WorkspaceScreen`, host/IP privacy eye toggles (global show/hide-all and per-item `HostVisibilityToggleButton` / `HostDestinationRow` defaulting hidden), structured `UI-02` VPS guide, 3-step `UI-03` host verification (`sudo` toggle, role guidance for `root`/`sudo`/regular/no-shell users, neutral placeholder, zero-warning `ClipboardManager`), complete `SignIn` (`DEVICE`/`FILE`/`PASSWORD`) and `ConnectedHost` | `UI-01` to `UI-04`, `UI-06`, `UI-10`, `UI-12`, `FR-024` | `assembleDebug`, `lintDebug`, owner real-VPS physical-phone check |

## 3. Deviations

| Plan | Actual behavior | Reason | CR or DEC |
| --- | --- | --- | --- |
| Separate UI polish and icon work from Phase 03 | Combined into one coherent pass after Phase 02 UI feedback | Product owner explicitly requested polishing the UI and integrating the new app icon while taking over Phase 03 | Owner direction on 2026-12-24 |
| `com.github.mwiede:jsch:2.28.9` + `bcprov-jdk18on:1.87` | Adopted Codex's upgraded coordinates in `gradle/libs.versions.toml` | Resolved cleanly and compiled offline with `com.jcraft.jsch.bc.*` Ed25519/X25519 support | Re-verify license notices and advisories before release |

## 4. Reproduction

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
| Core JVM unit tests (offline) | `.\gradlew.bat :core:test --offline --no-daemon` | `BUILD SUCCESSFUL`; 37/37 JUnit 4 tests passed (21 Phase 02 + 9 `SshContractTest` + 7 `SshSecurityAndIsolationTest`) | 2026-12-24 | `[VERIFIED: :core:test --offline, 2026-12-24]` | Unit/contract tests only; live SSH handshake tested separately |
| Android debug build and lint (offline) | `.\gradlew.bat :apps:android:assembleDebug :apps:android:lintDebug --offline --no-daemon` | `BUILD SUCCESSFUL in 3m 7s`; `compileDebugKotlin` completed with zero warnings; `android-debug.apk` built; `lintDebug` passed with zero fatal errors | 2026-12-24 | `[VERIFIED: assembleDebug + lintDebug --offline, 2026-12-24]` | Unstripped `libandroidx.graphics.path.so` info note only |
| APK icon, version, and permission check | `aapt2 dump badging apps/android/build/outputs/apk/debug/android-debug.apk` | `versionCode='2'`, `versionName='0.3.0-dev'`, `application-icon-*` uses `res/mipmap-anydpi-v26/ic_launcher.xml`, `android.permission.INTERNET` declared | 2026-12-24 | `[VERIFIED: aapt2 dump badging, 2026-12-24]` | Confirms adaptive icon integration and Phase 03 network permission |
| Physical phone install & launch | `adb -d install -r`, `am start -W`, `logcat` | Physical Android 12 (API 31, `arm64-v8a`) phone over USB (no emulator): `Success`, cold launch `3346 ms`, zero `logcat` errors | 2026-12-24 | `[VERIFIED: adb -d physical phone, 2026-12-24]` | Install/launch smoke check after final Phase 03 UI update |
| Interactive icon, UI polish, eye toggles, and live VPS SSH connection | Owner review + `probe` -> 3-step `Verify server identity` -> live SSH connect on physical Android 12 USB phone | Confirmed connected to real VPS; app icon, polished UI, host/IP eye toggles, 3-step verification flow, ready-to-paste `authorized_keys` command, saved SAF key reference, and redesigned 4-option `Try another way` sign-in UI confirmed by owner | 2026-12-24 | `[VERIFIED: owner real-VPS physical-phone check, 2026-12-24]` | Single live VPS; zero host/IP/credentials recorded |
| Isolated two-host outage & real Ubuntu LTS / Debian Stable images | Disconnect A for 60 s while sending 10 checks to B; verify changed-key zero-credential refusal on live SSH server | Not yet run against two isolated live/loopback servers with `com.mythen.app` | 2026-12-24 | `[UNTESTED]` | Required for full `FR-005` / `NFR-004` promotion to `VERIFIED` |

## 6. Security checks

- `SEC-002`: `JschTransport.probe` uses `PreferredAuthentications=none` and `StrictHostKeyChecking=yes`; `connect` refuses `HOST_CHANGED` before authentication; `verifyHostPin` checks independent SHA-256 input before saving.
- `SEC-004`: Independent per-profile `SshAttempt`, `SshConnection`, worker execution, and per-call deadline watchdogs prevent cross-host head-of-line blocking or misrouting on duplicate labels.
- `SEC-005`: Separate `KeystoreProfileStorage` alias (`mythen.ssh.profiles.v1`), `FLAG_SECURE` in release builds (relaxed only when `ApplicationInfo.FLAG_DEBUGGABLE` is set so owners and reviewers can capture debug UI screenshots), `allowBackup="false"`, `isLocked()` gate before signing/connecting, optional encrypted SAF file reference (`savedKeyUri`/`savedKeyName`) with strictly transient passphrases, and zeroing of transient `password`/`passphrase`/`importedKey` buffers on submit, lock, background, disconnect, and error.
- `SEC-006`: Host inspection uses read-only commands (`os-release`, `uname -m`, `id -un`, read-only `apt-get`/`dpkg` availability, SFTP probe) behind a 60-second expiring consent preview.

## 7. Known issues and debt

| Description | Impact | Proposed action |
| --- | --- | --- |
| Live two-host outage test and Ubuntu LTS / Debian Stable image matrix remain `[UNTESTED]` in `com.mythen.app` | Rows remain `IMPLEMENTED` until verified | Run against disposable SSH targets / owner-authorized test VPS |
| Two minor non-blocking Kotlin warnings in `AndroidSshController.kt` | Cleanliness only | Clean up during Phase 03 polish or Phase 04 |
| Debug APK is `21.9 MB` (debug unminified + `jsch` + `bcprov` + Compose) | Expected for debug builds | Configure R8 shrinking before release qualification (Phase 11) |

## 8. Configuration, schema and API changes

- Added `com.github.mwiede:jsch:2.28.9` and `org.bouncycastle:bcprov-jdk18on:1.87` to `gradle/libs.versions.toml`, `:core`, and `:apps:android`.
- Declared `android.permission.INTERNET` in `apps/android/src/main/AndroidManifest.xml`; bumped `versionCode = 2`, `versionName = "0.3.0-dev"`.
- Added `/dariku/` to `.gitignore` so the raw `4.66 MB` icon source remains local outside Git.
- Separate encrypted profile store `ProfileCatalog` version `1` (`mythen_ssh_profiles_v1.enc` + `.bak`, alias `mythen.ssh.profiles.v1`).

## 9. Changelog entries

- [added-phase-03-ssh-profiles.md](../changelog/unreleased/added-phase-03-ssh-profiles.md)
- [changed-app-icon-and-ui-polish.md](../changelog/unreleased/changed-app-icon-and-ui-polish.md)
- [changed-terminal-and-signin-ergonomics.md](../changelog/unreleased/changed-terminal-and-signin-ergonomics.md)

## 10. Next steps

1. Owner reviews the compressed adaptive launcher icon, polished UI across `UI-10`/`UI-01`/`UI-06`/`UI-04`/`UI-12`/`UI-02`/`UI-03`, and SSH profile flows on the physical Android 12 USB phone.
2. Execute live two-host outage and host-key-change verification before promoting `FR-005` through `FR-008` and `NFR-004` to `VERIFIED`.
3. Obtain owner confirmation to commit Phase 03 and proceed to [Phase 04](../planning/phases/04-terminal.md).
