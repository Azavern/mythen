# LRN-001 · JSch 0.2.16 on Android needs BouncyCastle for Ed25519 and X25519

| Metadata | Value |
| --- | --- |
| ID and date | LRN-001, 2026-12-24 |
| Status | Active |
| References | `trials/kotlin/vps/VpsLink.kt`, `trials/kotlin/trial.ps1`, [phase-01-trial.md](../implementation/phase-01-trial.md), `FR-006`, `FR-007`, `FR-008`, `SEC-002` |

1. **Context.** The Kotlin Phase 01 trial used `jsch-0.2.16.jar` on a physical Android 12 (API 31, `arm64-v8a`) phone. Earlier loopback tests used `ecdsa-sha2-nistp256` host keys and `PreferredAuthentications=none`, so Ed25519 was never exercised.
2. **What happened.** Connecting to a real VPS failed at both host-key probing and authentication, with and without a key passphrase. Two separate causes appeared during investigation: (a) pasting only the middle base64 payload without `BEGIN`/`END` boundary lines triggered `Invalid private key format` (recorded in [LRN-002](LRN-002-ssh-key-import-ux.md)); and (b) inspecting `jsch-0.2.16.jar` showed `com.jcraft.jsch.jce.SignatureEd25519` throws `UnsupportedOperationException("SignatureEd25519 requires Java15+.")`. Because Android API 31 reports Java < 15, `JSch` selects `com.jcraft.jsch.bc.SignatureEd25519`, `com.jcraft.jsch.bc.SignatureEd448`, `com.jcraft.jsch.bc.XDH`, and `com.jcraft.jsch.bc.KeyPairGenEdDSA`, which require `org.bouncycastle.crypto.*` from `bcprov-jdk18on`.
3. **Lesson.** Any Android JSch-based SSH client targeting modern Linux VPS hosts must bundle a reviewed `bcprov-jdk18on` JAR (and package all `classes*.dex` outputs if multidex occurs) so `ssh-ed25519` host keys, client keys, and `curve25519` key exchange work. Also normalize pasted OpenSSH private keys (`CRLF` to `LF`, trim, trailing newline) and show sanitized error categories without echoing host, username, or secret text.
4. **Next check.** After bundling local `bcprov-jdk18on-1.84.jar` and explicitly configuring `com.jcraft.jsch.bc.*` defaults via `JSch.setConfig`, real-VPS probing and Ed25519 key login succeeded on the physical Android 12 phone. Re-verify dependency licensing, APK size (`classes.dex` grew to `7.58 MB`, APK `2.71 MB`), and advisories before adopting JSch/BouncyCastle in production.
5. **Follow-up.** Review whether to evaluate `SSHJ` vs `JSch` + `bcprov` when making the Phase 01 stack decision (in a future decision record). Keep temporary test keys strictly inside gitignored folders and delete them immediately after testing.
