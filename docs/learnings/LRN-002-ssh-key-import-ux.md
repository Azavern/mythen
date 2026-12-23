# LRN-002 · SSH private key paste UX needs in-app keygen, file import, and format validation

| Metadata | Value |
| --- | --- |
| ID and date | LRN-002, 2026-12-24 |
| Status | Active |
| References | `FR-004`, `FR-008`, `UI-03`, [phase-01-trial.md](../implementation/phase-01-trial.md), [LRN-001](LRN-001-jsch-android-ed25519-bcprov.md) |

1. **Context.** Real-VPS SSH testing on a physical Android 12 phone used a multiline text field for pasting an OpenSSH private key.
2. **What happened.** Multiple early attempts failed with `Invalid private key format` because the user naturally assumed the `BEGIN OPENSSH PRIVATE KEY` and `END OPENSSH PRIVATE KEY` boundary lines were decorative markers and pasted only the middle base64 payload. Subsequent manual clipboard edits on a phone screen were also prone to copy/paste typos or missing `authorized_keys` entries. Connection succeeded immediately once a complete key file pair was used.
3. **Lesson.** Raw multiline clipboard paste is a high-friction, error-prone onboarding path for mobile SSH, even for technical users.
4. **Next check.** In Phase 03 (`FR-008`, `UI-03`), prefer: (a) in-app per-device key generation with one-tap public key copy/enrollment so users rarely touch raw private keys; (b) Android file-picker import (`ACTION_OPEN_DOCUMENT`) for existing private keys instead of text-only paste; and (c) local validation of PEM/OpenSSH `BEGIN`/`END` header and footer lines before any network handshake, showing a clear bilingual hint when boundary lines are missing.
5. **Follow-up.** Include these three controls and negative missing-boundary tests in the Phase 03 (`FR-008`, `UI-03`) design and acceptance walkthroughs.
