import assert from 'node:assert/strict';
import { isDeepStrictEqual } from 'node:util';

// Expiry and response IDs do not distinguish two deliveries of the same intent.
function sameAction(a, b) {
  return !!a && a.id === b.id && a.type === b.type && isDeepStrictEqual(a.target, b.target);
}

// Synthetic receiver. Keep its journal separate from the client's belief about delivery.
export class Receiver {
  journal = [];
  actions = new Map();
  instances = new Map();
  applied = new Set();
  #closed = [];
  #generations = new Map();

  constructor(spec) {
    for (const { label, draft, ...identity } of spec.sessions) {
      assert.ok(!this.instances.has(identity.id));
      this.instances.set(identity.id, identity);
    }
  }

  #isClosed(action) {
    return this.#closed.some(previous => sameAction(previous, action));
  }

  offer(action) {
    const key = action.target.id;
    const current = this.actions.get(key);
    if (sameAction(current, action) || this.#isClosed(action)) return false;
    if (current) this.#closed.push(structuredClone(current));
    this.actions.set(key, action);
    return true;
  }

  disconnect(host) {
    const generation = (this.#generations.get(host) ?? 0) + 1;
    this.#generations.set(host, generation);
    for (const [key, action] of this.actions) {
      if (action.target.host === host && action.type === 'setup') this.actions.delete(key);
    }
    return generation;
  }

  accept(ticket, now) {
    const { target, id, kind, text, request } = ticket;
    if (ticket.generation !== (this.#generations.get(target.host) ?? 0)) return false;
    if (!isDeepStrictEqual(target, this.instances.get(target.id))) return false;
    if (kind === 'send') {
      if (target.mode !== 'terminal') return false;
    } else {
      const live = this.actions.get(target.id);
      if (!live || !isDeepStrictEqual(live, request) || now >= live.expires) return false;
      if (!isDeepStrictEqual(live.target, target)) return false;
      if (kind === 'setup' ? live.type !== 'setup' :
          !['allow', 'deny'].includes(kind) || live.type !== 'request') return false;
      if (this.applied.has(id) || this.#isClosed(live)) return false;
      this.actions.delete(target.id);
      this.applied.add(id);
      this.#closed.push(structuredClone(live));
    }
    // A terminal has no deduplication guarantee. A repeated write really adds a record.
    this.journal.push({ session: target.id, id, kind, text });
    return true;
  }
}

export class Simulation {
  now = 0;
  locked = false;
  transport = new Map();
  preview = null;
  disconnected = new Set();
  pending = new Map();
  outcomes = new Map();
  #captures = new WeakMap();
  #pasteSequence = 0;

  constructor(spec) {
    this.receiver = new Receiver(spec);
    this.bindings = structuredClone(this.receiver.instances);
    this.drafts = Object.fromEntries(spec.sessions.map(s => [s.id, s.draft]));
    this.select(spec.selected);
  }

  select(key) {
    assert.ok(this.bindings.has(key));
    if (this.locked) return;
    if (this.selected !== key) this.#clearCaptures();
    this.selected = this.focus = key;
  }

  #clearCaptures() {
    this.#captures = new WeakMap();
    this.preview = null;
  }

  #cancelPreview() {
    this.#captures.delete(this.preview);
    this.preview = null;
  }

  advance(ms) {
    assert.ok(Number.isSafeInteger(ms) && ms >= 0);
    this.now += ms;
  }

  ready(key) {
    const bound = this.bindings.get(key);
    return !!bound && !this.locked && !this.disconnected.has(bound.host)
      && isDeepStrictEqual(bound, this.receiver.instances.get(key));
  }

  request(key, id, type = 'request', lifetime = 1000) {
    const target = this.receiver.instances.get(key);
    assert.ok(target && (type === 'setup' || target.mode === 'agent'));
    if (type === 'setup' && !this.ready(key)) return;
    const action = { id, target: structuredClone(target), type, expires: this.now + lifetime };
    if (this.receiver.offer(action) && this.ready(key)) this.pending.set(key, structuredClone(action));
  }

  disconnect(host) {
    this.transport.set(host, this.receiver.disconnect(host));
    this.disconnected.add(host);
    if (this.bindings.get(this.selected).host === host) this.#clearCaptures();
    for (const [key, action] of this.pending) {
      if (action.target.host === host) this.pending.delete(key);
    }
  }

  lock() {
    this.locked = true;
    for (const host of new Set([...this.bindings.values()].map(binding => binding.host))) {
      this.disconnect(host);
    }
  }

  reconnect(host) {
    if (this.locked) return;
    this.disconnected.delete(host);
    for (const [key, binding] of this.bindings) {
      if (binding.host !== host) continue;
      this.pending.delete(key);
      const live = this.receiver.actions.get(key);
      if (live?.type === 'request' && this.ready(key) && isDeepStrictEqual(binding, live.target) && this.now < live.expires) {
        this.pending.set(key, structuredClone(live));
      }
    }
  }

  capture(kind, id, text = '') {
    const target = this.bindings.get(this.selected);
    const request = kind === 'send' ? undefined : this.pending.get(target.id);
    if (!this.ready(target.id)) return null;
    if (kind !== 'send' && (!request || request.expires <= this.now)) return null;
    const ticket = structuredClone({ target, id, kind, text, request, generation: this.transport.get(target.host) ?? 0 });
    this.#captures.set(ticket, structuredClone(ticket));
    return ticket;
  }

  dispatch(ticket, fault = 'none') {
    const captured = this.#captures.get(ticket);
    if (!captured) return 'blocked';
    this.#captures.delete(ticket);
    if (ticket === this.preview) this.preview = null;
    if (!isDeepStrictEqual(captured, ticket) || this.outcomes.has(captured.id)) return 'blocked';
    const { target, id, request, generation } = captured;
    if (!this.ready(target.id) || this.selected !== target.id ||
        generation !== (this.transport.get(target.host) ?? 0)) return 'blocked';
    if (request && !isDeepStrictEqual(this.pending.get(target.id), request)) return 'blocked';
    if (fault === 'before') {
      this.disconnect(target.host);
      this.outcomes.set(id, 'unsent');
      return 'unsent';
    }
    if (!this.receiver.accept(captured, this.now)) return 'blocked';
    if (request) this.pending.delete(target.id);
    if (fault === 'after') this.disconnect(target.host);
    const result = fault === 'after' ? 'unknown' : 'confirmed';
    this.outcomes.set(id, result);
    return result;
  }

  apply(step) {
    switch (step.op) {
      case 'send': return this.dispatch(this.capture('send', step.id, step.text));
      case 'preview':
        this.#cancelPreview();
        this.preview = this.capture('send', 'paste-' + ++this.#pasteSequence, step.text);
        break;
      case 'request': this.request(step.session, step.id); break;
      case 'rotate': this.focus = this.selected; break;
      case 'cancel': this.#cancelPreview(); break;
      default: throw new Error('Unsupported fixture operation');
    }
  }

  snapshot() {
    return structuredClone({
      selected: this.selected, focus: this.focus, drafts: this.drafts,
      pending: Object.fromEntries([...this.pending].map(([key, value]) => [key, value.id])),
      preview: this.preview, journal: this.receiver.journal,
    });
  }
}

export function replay(spec) {
  const state = new Simulation(spec);
  for (const step of spec.steps) state.apply(step);
  return state.snapshot();
}
