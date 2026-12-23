# Phase 04 · Mobile terminal and session selection

[Delivery plan](../ROADMAP.md) · [Matrix](../../traceability.md) · [Evidence procedure](../../implementation/README.md)

**Outcome.** Use an existing shell on either host with isolated input, drafts and paste.

**Prerequisites.** [03](03-ssh.md)

**Delivery targets.** FR-011, FR-012, FR-013

## 1. Build in order

1. Start a separate PTY and controller per Terminal in UI-05. Default personal work to Terminal. Run only on the verified profile and selected account. A raw CLI remains a terminal session. Mark temporary lifetime and its disconnect risk until reattachment is verified.
2. Route input, resize and output by immutable session identity. Scope input method composition, special keys, selection, scrollback, paste preview and drafts to that identity. Bound output per session, show truncation, coalesce resize events and pause input visibly if a queue fills. Treat escape sequences, links and output as untrusted data.
3. Add UI-06 with grouped panel, quick tabs and persistent list. Persist the chosen layout. Expose the full host and task behind duplicate or truncated names. Alerts cannot move keyboard focus. A layout change preserves pending input and request ownership.
4. Keep a disconnected or superseded view read-only. Freeze an in-flight paste on a focus change and require a return to its verified target or cancellation. Provide explicit disconnect. Defer any stop operation whose remote identity cannot be established.

## 2. Exit checks

- Run `switch_during_paste` on the phone in all three layouts, both languages, portrait and landscape. Use Ctrl, Esc, Tab, IME composition and multiline paste. Record the exact expected byte sequence with synthetic fixtures. A cancelled paste reaches no receiver.
- Under SEC-004 and SEC-007, flood A with output while editing B. Exercise terminal control data, links and a request to access the clipboard. Confirm no hidden action, clipboard write or transfer to the other host. Count dropped output and distinguish it from missing input.
- Run a shell-only account with no helper. Start a harmless command, detach the network, restore the view and verify no automatic input replay. Repeat the ten-command test on the unaffected host. Ensure accessible selection and reachable keyboard controls at 200% text.

## 3. Handoff and recovery

Supply a session handle and per-session journal to 05 and 06. Discard a failed renderer without rerouting buffered input or terminating the remote task. If the controller is uncertain, require reconciliation. Retain the last known state and expose any lost volatile draft according to its declared policy.
