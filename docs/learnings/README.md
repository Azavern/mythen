# Engineering learnings

Record a recurring error, a costly trap or a technique proven by evidence that another contributor can reuse. Skip speculation, routine progress and isolated typos. Keep one `LRN-NNN-slug.md` per lesson, usually under 60 lines.

## 1. Record format

| Metadata | Required content |
| --- | --- |
| ID and date | Unique LRN number and calendar date |
| Status | Active, Promoted or Obsolete |
| References | Relevant requirements, evidence, commits, decisions or reviews |

1. Describe the original context and constraints.
2. Explain what happened and provide reproducible evidence.
3. State the lesson and where it applies.
4. List the check or action to use next time.
5. On recurrence, propose a guideline or agent rule through review. Use a change request if it revises an approved baseline. Mark Promoted after acceptance. Mark outdated advice Obsolete with the reason.

## 2. Index

| ID | Title | Status | Record |
| --- | --- | --- | --- |
| LRN-001 | JSch 0.2.16 on Android needs BouncyCastle for Ed25519 and X25519 | Active | [LRN-001](LRN-001-jsch-android-ed25519-bcprov.md) |
| LRN-002 | SSH private key paste UX needs in-app keygen, file import, and format validation | Active | [LRN-002](LRN-002-ssh-key-import-ux.md) |
