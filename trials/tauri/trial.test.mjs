import { readFileSync } from "node:fs";
import { test } from "node:test";
import assert from "node:assert/strict";
import "./web/trial.js";

const { browserReceiver, view, route, replay } = globalThis.MythenTrial;
const fixture = JSON.parse(readFileSync(new URL("../../tests/fixtures/switch_during_paste.json", import.meta.url)));
const [a, agent, b] = fixture.sessions.map(route);
const send = { op: "send", target: b, revision: 0, id: "send-1", text: "control" };
const request = { op: "request", target: agent, revision: 0, id: "edit-1" };

test("shared fixture including every draft, pending intent and received effect", () => {
  assert.deepEqual(replay(fixture), fixture.expected);
});

test("same display name cannot redirect a paste or discard a terminal draft", () => {
  const ui = view(fixture);
  ui.draft = "new text";
  ui.openPaste("hello");
  ui.select("A1");
  assert.throws(() => ui.pasteAction({ revision: 0 }, "paste"));
  assert.equal(ui.draft, fixture.sessions[0].draft);
  ui.select("B1");
  assert.equal(ui.draft, "new text");
  ui.openPaste("hello");
  const receive = browserReceiver(fixture);
  const state = receive(ui.pasteAction(receive(), "paste"));
  assert.deepEqual(state.journal, [{ session: "B1", kind: "send", id: "paste", text: "hello" }]);
});

test("all route dimensions, stale revisions, duplicates and oversized commands fail closed", () => {
  const receive = browserReceiver(fixture);
  for (const key of Object.keys(b)) {
    assert.throws(() => receive({ ...send, target: { ...b, [key]: a[key] === b[key] ? 2 : a[key] } }));
  }
  assert.throws(() => receive({ ...send, op: "run" }));
  assert.throws(() => receive({ ...send, text: "é".repeat(2049) }));
  assert.throws(() => receive({ ...send, target: agent }));
  assert.equal(receive(send).journal.length, 1);
  assert.throws(() => receive({ ...send, id: "next" }));
  assert.throws(() => receive({ ...send, revision: 1 }));
  assert.equal(receive().journal.length, 1);
});

test("an authorized denial is counted once, a stale approval has no effect", () => {
  let now = 0;
  const receive = browserReceiver(fixture, () => now);
  receive(request);
  const response = { ...request, revision: 1, op: "deny" };
  assert.throws(() => receive({ ...response, target: a }));
  assert.throws(() => receive({ ...response, id: "edit-2" }));
  assert.deepEqual(receive(response).journal, [{ session: "A2", id: "edit-1", kind: "deny", text: "" }]);
  assert.throws(() => receive({ ...response, revision: 2, op: "allow" }));
  receive({ ...request, id: "edit-2", revision: 2 });
  now = 60000;
  assert.throws(() => receive({ ...response, id: "edit-2", revision: 3, op: "allow" }));
  assert.equal(receive().journal.length, 1);
});

test("host failure isolates both sessions on A, ten commands reach only B", () => {
  const receive = browserReceiver(fixture);
  receive(request);
  receive({ op: "disconnect", target: a, revision: 1 });
  assert.throws(() => receive({ ...send, target: a, revision: 2 }));
  for (let i = 0; i < 10; i++) receive({ ...send, id: "b-" + i, revision: 2 + i });
  const recovered = receive({ op: "verify", target: a, revision: 12 });
  assert.deepEqual(recovered.journal.map(row => row.session), Array(10).fill("B1"));
  assert.deepEqual(recovered.pending, {});
  assert.throws(() => receive({ ...request, revision: 13, op: "allow" }));
});

test("locking invalidates pending authority and hides effects until simulated unlock", () => {
  const receive = browserReceiver(fixture);
  receive(send);
  receive({ ...request, revision: 1 });
  assert.deepEqual(receive({ op: "lock", target: b, revision: 2 }).journal, []);
  assert.throws(() => receive({ ...send, revision: 3, id: "locked" }));
  const state = receive({ op: "unlock", target: b, revision: 3 });
  assert.deepEqual(state.pending, {});
  assert.equal(state.journal.length, 1);
  assert.throws(() => receive({ ...request, revision: 4, op: "allow" }));
});

test("setup and agent deadlines stay independent and require separate decisions", () => {
  let now = 0;
  const receive = browserReceiver(fixture, () => now);
  const preview = { op: "prepare", target: b, id: "step", revision: 0 };
  receive(preview);
  now = 30000;
  receive({ ...request, revision: 1 });
  now = 60000;
  const setup = { ...preview, op: "setup", revision: 2 };
  assert.throws(() => receive(setup));
  assert.throws(() => receive({ ...setup, target: agent, id: request.id }));
  receive({ ...setup, op: "cancel" });
  receive({ ...request, op: "deny", revision: 3 });
  receive({ ...preview, id: "fresh", revision: 4 });
  receive({ ...setup, id: "fresh", revision: 5 });
  assert.throws(() => receive({ ...setup, id: "fresh", revision: 6 }));
  assert.deepEqual(receive().journal.map(e => [e.session, e.kind]), [["A2", "deny"], ["B1", "setup"]]);
});

test("alternating selections preserve the synthetic receiver and reject journal overflow", () => {
  const receive = browserReceiver(fixture);
  const ui = view(fixture);
  for (let i = 0; i < 256; i++) {
    const id = i % 2 ? "A1" : "B1";
    ui.select(id);
    const state = receive({ ...send, target: route(ui.current), id: "s-" + i, revision: i });
    assert.equal(state.journal[i].session, id);
  }
  assert.throws(() => receive({ ...send, id: "over", revision: 256 }));
  assert.equal(receive().journal.length, 256);
});
