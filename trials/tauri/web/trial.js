"use strict";

// The browser receiver is used only in a generated, local preview and in Node tests.
// A native build always delegates validation and delivery to the Rust receiver.
globalThis.MythenTrial = (() => {
  const keys = ["id", "host", "address", "account", "workspace", "remoteId", "hostEpoch", "controllerEpoch"];
  const route = session => Object.fromEntries(keys.map(key => [key, session[key]]));
  const matches = (left, right) => keys.every(key => left[key] === right[key]);
  const bytes = text => new TextEncoder().encode(text).byteLength;
  const requireThat = condition => {
    if (!condition) throw new Error("Rejected trial action");
  };

  function browserReceiver(fixture, clock = () => performance.now()) {
    const sessions = structuredClone(fixture.sessions);
    const seen = new Set();
    const state = { revision: 0, locked: false, offline: [], pending: {}, journal: [] };
    const deadlines = new Map();
    return (action) => {
      if (action) {
        const { op, revision, target, id, text } = action;
        const session = sessions.find(item => matches(item, target));
        requireThat(session && revision === state.revision);
        requireThat(state.locked === (op === "unlock"));
        const host = session.host;
        if (op === "lock" || op === "unlock") {
          state.locked = op === "lock";
          state.pending = {};
          deadlines.clear();
        } else if (op === "verify") {
          requireThat(state.offline.includes(host));
          state.offline = state.offline.filter(other => other !== host);
        } else {
          requireThat(!state.offline.includes(host));
          if (op === "disconnect") {
            state.offline.push(host);
            for (const item of sessions) if (item.host === host) {
              delete state.pending[item.id];
              deadlines.delete(item.id);
            }
          } else {
            requireThat(typeof id === "string" && /^[a-z0-9-]{1,48}$/.test(id));
            requireThat(op === "cancel" || state.journal.length < 256);
            if (["request", "prepare", "send"].includes(op)) requireThat(!seen.has(id) && seen.size < 512);
            if (op === "request" || op === "prepare") {
              requireThat(session.mode === (op === "request" ? "agent" : "terminal") && !state.pending[session.id]);
              deadlines.set(session.id, clock() + 60000);
              state.pending[session.id] = id;
            } else {
              if (op === "send") {
                requireThat(session.mode === "terminal" && typeof text === "string" && text.length && bytes(text) <= 4096);
              } else {
                const decision = op === "deny" || op === "allow";
                requireThat(decision || op === "setup" || op === "cancel");
                requireThat(session.mode === (decision ? "agent" : "terminal") && state.pending[session.id] === id);
                requireThat(op === "cancel" || clock() < deadlines.get(session.id));
                delete state.pending[session.id];
                deadlines.delete(session.id);
              }
              if (op !== "cancel") state.journal.push({ session: session.id, id, kind: op, text: op === "send" ? text : "" });
            }
            seen.add(id);
          }
        }
        state.revision++;
      }
      const remaining = Object.fromEntries([...deadlines].map(([key, expires]) => [key, Math.max(0, expires - clock())]));
      return structuredClone(state.locked ? { ...state, offline: [], journal: [], remaining: {} } : { ...state, remaining });
    };
  }

  function view(fixture) {
    const sessions = new Map(fixture.sessions.map(session => [session.id, session]));
    let selected = fixture.selected;
    let focus = selected;
    let preview = null;
    const drafts = Object.fromEntries(fixture.sessions.map(item => [item.id, item.draft]));
    return {
      get current() { return sessions.get(selected); },
      get preview() { return preview; },
      get draft() { return drafts[selected]; },
      set draft(text) { drafts[selected] = text; },
      select(id) {
        requireThat(sessions.has(id));
        if (id !== selected) preview = null;
        selected = focus = id;
      },
      openPaste(text) {
        requireThat(this.current.mode === "terminal" && text && bytes(text) <= 4096);
        preview = Object.freeze({ target: Object.freeze(route(this.current)), text });
      },
      cancelPaste() { preview = null; },
      pasteAction(state, id) {
        requireThat(preview && matches(this.current, preview.target));
        return { op: "send", id, text: preview.text, target: preview.target, revision: state.revision };
      },
      snapshot(state) {
        return structuredClone({ selected, focus, drafts, preview, pending: state.pending, journal: state.journal });
      }
    };
  }

  // Independent browser replay. Expected fields are read only by the test oracle.
  function replay(fixture) {
    const ui = view(fixture);
    const receive = browserReceiver(fixture);
    let state = receive();
    for (const step of fixture.steps) {
      switch (step.op) {
        case "preview": ui.openPaste(step.text); break;
        case "rotate": break; // CSS reflow leaves the session model mounted.
        case "cancel": ui.cancelPaste(); break;
        case "request":
        case "send": {
          const target = step.op === "request" ? fixture.sessions.find(item => item.id === step.session) : ui.current;
          state = receive({ op: step.op, id: step.id, text: step.text, target: route(target), revision: state.revision });
          break;
        }
        default: throw new Error("Unknown fixture step");
      }
    }
    return ui.snapshot(state);
  }
  return { view, browserReceiver, replay, route };
})();
