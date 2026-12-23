# Kotlin Android trial

This disposable [Phase 01](../../docs/planning/phases/01-trial.md) candidate uses Android Views and an in-memory receiver. The JVM harness and APK read the same [routing-1 fixture](../../tests/fixtures/switch_during_paste.json). Use synthetic input only. The app ships with sample sessions, a selectable terminal transcript, a draft editor and local review panels. Acknowledgments in this trial are entries in the simulated receiver journal.

## Reproduce on Windows

Run from the repository root in PowerShell. These commands use installed tools and the local cache. They require no install, network, personal signing identity or connected device. Each should exit with code 0.

```powershell
& ./trials/kotlin/trial.ps1 -Task test
& ./trials/kotlin/trial.ps1 -Task apk
```

For a clean run, start with only this directory's sources and the fixture at their repository paths, without a `trials/kotlin/build/` directory. Run both stages together with the following command.

```powershell
& ./trials/kotlin/trial.ps1 -Task all
```

The script accepts `-StudioRoot`, `-SdkRoot` and `-GsonJar` for existing local tools outside their default locations. It compiles JVM tests to `build/tests.jar`, builds debug dex with D8, packages the fixture with AAPT2, aligns the APK and signs it with a disposable 90-day test identity. It runs `apksigner verify --verbose`, `zipalign -c 4` and `aapt2 dump permissions`. Keep the ignored `build/` directory local, including its debug keystore. A fresh workspace generates a new identity, so signed APK bytes can differ.

The test APK is `trials/kotlin/build/mythen-kotlin-debug.apk`. The launcher is `local.mythen.trial.kotlinapp/.MainActivity`. API 26 and target 36 are trial settings. The script runs the compiler directly without Gradle or an Android Gradle plugin.

## Evidence from 2026-12-24 UTC+08

- Windows x64 build 26300, PowerShell 7.7.0, Android Studio build AI-262.10968.63.2622.16730706, bundled JBR 25.0.4 and Kotlin 2.4.0-release-281, Android SDK platform 36 revision 2 and Build Tools 37.0.0. Kotlin's compiler emitted a JBR warning about deprecated use of `Unsafe.invokeCleaner`.
- The original JVM run passed its existing cases. Adding regression tests made `-Task test` exit 1. Unlock restored approval access, checking A1 reactivated A2, and a repeated request ID was accepted after expiry and after controller replacement.
- After the fix, `-Task test` exited 0. Each session requires its own check after lock or host loss. A withdrawn or expired request stays unavailable. Old callbacks fail after cancellation, reselection, controller replacement or a new review. A deliberate denial on a still-current request reaches the simulated receiver once. Changes to address, account, workspace, session ID, remote instance, host epoch or controller all block the original action.
- The JVM rejected wrong-destination, duplicate and missing effects. It checked 100 switches between identically named sessions, ten controls on B during 60 simulated seconds of A being unavailable, and ten interrupted setup previews with zero stale effects. These are deterministic checks for FR-006, FR-012 through FR-016, SEC-003, SEC-004, SEC-008 and SEC-020. They supply no phone latency or endurance measurements.
- Both `-Task apk` and a separate `-Task all` from a clean source copy exited 0. Each offline APK passed v2 and v3 verification with one signer and passed alignment. AAPT2 listed no permissions. The signer warned about JBR native access. Both `classes.dex` files had SHA-256 `78B6737F5CA8AF7DB6EE3C35AA0EEFE23DA60CD57D3187C07E4ECAF41F09C165`. This evidence applies to the offline build before any transport integration.

## Recheck the APK

1. Use **Replay fixture** to run the isolated JSON replay. **Test Keystore** creates one app-scoped key, checks a signature against an original and a changed sample, then attempts to delete the key and verifies absence. This is separate from APK signing.
2. On B1, review a multiline sample, simulate an A2 alert, rotate and cancel. Confirm B1 still owns the draft and selection. Select A2, open the pending request, lock and unlock. Verify the original decision controls are gone.
3. Check A1 first. A2 must still require **Check session**. Check A2 before the original 60-second expiry, reopen the request and deny once. Repeat after expiry and confirm there is no decision to submit.
4. Change the simulated key on A1 and check that A2 is blocked while B1 remains usable. Restore only the original sample host. Repeat with **Disconnect host**. Use **ID** or **EN** to repeat the walkthrough in the other language.

## Limits and dependencies

The lock is a simulation. Input remains in memory and is lost at process death. The fixture models key comparison as a Boolean and keeps remote request state in process. It cannot establish authentication behavior, live SSH delivery, protected SSH signing or recovery after an ambiguous network write. The terminal sample has no PTY or escape parser. Physical-device IME behavior, TalkBack, scaled text, throughput, battery use and endurance remain [UNTESTED] here. Record device checks separately in the phase evidence.

The APK includes Studio's Kotlin standard library. JetBrains lists Apache 2.0 for its code and separate terms for third-party files in the bundled Kotlin notices. JVM tests use Gson 2.13.1 from the local Gradle 9.6.1 distribution cache. Its JAR declares Apache 2.0. Android uses platform JSON APIs. Review exact notices, transitive dependencies, advisories and redistribution rights before reuse. The workstation tools remain local. No stack selection or distribution approval follows from these checks.
