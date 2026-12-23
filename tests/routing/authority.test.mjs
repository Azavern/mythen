import test from 'node:test';
import assert from 'node:assert/strict';
import { Simulation } from './model.mjs';
import { fixture } from './oracle.mjs';

function withControlSend() {
  const sim = new Simulation(fixture);
  assert.equal(sim.dispatch(sim.capture('send', 'control')), 'confirmed');
  return sim;
}

for (const event of ['cancel', 'switch away and back', 'replace preview']) {
  test(event + ' invalidates the saved paste even on the same terminal', () => {
    const sim = withControlSend();
    const preview = { op: 'preview', text: 'same text' };
    sim.apply(preview);
    const saved = sim.preview;
    if (event === 'cancel') sim.apply({ op: 'cancel' });
    if (event === 'switch away and back') {
      sim.select('A1');
      sim.select('B1');
    }
    if (event === 'replace preview') sim.apply(preview);
    assert.equal(sim.dispatch(saved), 'blocked');
    assert.equal(sim.receiver.journal.length, 1);
    if (!sim.preview) sim.apply(preview);
    assert.equal(sim.dispatch(sim.preview), 'confirmed');
    assert.equal(sim.preview, null);
    assert.equal(sim.receiver.journal.length, 2);
  });
}

test('a copied or altered ticket cannot dispatch input', () => {
  const sim = withControlSend();
  const original = sim.capture('send', 'original', 'reviewed');
  assert.equal(sim.dispatch(structuredClone(original)), 'blocked');
  original.text = 'substituted';
  assert.equal(sim.dispatch(original), 'blocked');
  const other = sim.capture('send', 'other', 'reviewed');
  other.id = 'substituted-id';
  assert.equal(sim.dispatch(other), 'blocked');
  assert.deepEqual(sim.receiver.journal.map(e => e.id), ['control']);
});

test('switching away and back requires a fresh response to a still-pending request', () => {
  const sim = withControlSend();
  sim.select('A2');
  sim.request('A2', 'pending');
  const saved = sim.capture('allow', 'old');
  sim.select('B1');
  sim.select('A2');
  assert.equal(sim.dispatch(saved), 'blocked');
  assert.equal(sim.dispatch(sim.capture('deny', 'fresh')), 'confirmed');
  assert.deepEqual(sim.receiver.journal.map(e => e.kind), ['send', 'deny']);
});

test('a second response ID cannot reverse a recorded decision', () => {
  const sim = new Simulation(fixture);
  sim.select('A2');
  sim.request('A2', 'same-request');
  assert.equal(sim.dispatch(sim.capture('deny', 'r1')), 'confirmed');
  sim.advance(1);
  sim.request('A2', 'same-request');
  assert.equal(sim.dispatch(sim.capture('allow', 'r2')), 'blocked');
  assert.equal(sim.pending.has('A2'), false);
  sim.request('A2', 'next-request');
  sim.request('A2', 'same-request');
  assert.equal(sim.pending.get('A2').id, 'next-request');
  assert.equal(sim.dispatch(sim.capture('allow', 'r3')), 'confirmed');
  assert.deepEqual(sim.receiver.journal.map(e => e.id), ['r1', 'r3']);
});

test('the receiver rejects duplicate decisions even if a resolved action reappears', () => {
  const sim = new Simulation(fixture);
  sim.select('A2');
  sim.request('A2', 'same-request');
  const first = sim.capture('deny', 'first');
  assert.equal(sim.dispatch(first), 'confirmed');
  sim.receiver.actions.set('A2', structuredClone(first.request));
  const second = { ...first, id: 'second', kind: 'allow' };
  assert.equal(sim.receiver.accept(second, sim.now), false);
  assert.deepEqual(sim.receiver.journal.map(e => e.kind), ['deny']);
});

test('a duplicate event cannot revive a superseded request or prolong its replacement', () => {
  const sim = withControlSend();
  sim.select('A2');
  sim.request('A2', 'old');
  const saved = sim.capture('allow', 'stale');
  sim.request('A2', 'current');
  sim.request('A2', 'old');
  assert.equal(sim.dispatch(saved), 'blocked');
  assert.equal(sim.pending.get('A2').id, 'current');
  const current = sim.capture('deny', 'late');
  sim.advance(1000);
  sim.request('A2', 'current');
  assert.equal(sim.capture('allow', 'retry'), null);
  assert.equal(sim.receiver.accept(current, sim.now), false);
  sim.request('A2', 'new');
  assert.equal(sim.dispatch(sim.capture('deny', 'fresh')), 'confirmed');
  assert.deepEqual(sim.receiver.journal.map(e => e.id), ['control', 'fresh']);
});

test('disconnect invalidates unexpired setup only on that host at the receiver', () => {
  const sim = new Simulation(fixture);
  sim.request('B1', 'control', 'setup');
  assert.equal(sim.dispatch(sim.capture('setup', 'control-b')), 'confirmed');
  sim.request('A1', 'step', 'setup');
  sim.request('B1', 'step', 'setup');
  const saved = sim.capture('setup', 'old');
  sim.disconnect('B');
  assert.equal(sim.receiver.accept(saved, sim.now), false);
  assert.equal(sim.receiver.actions.has('B1'), false);
  sim.select('A1');
  assert.equal(sim.dispatch(sim.capture('setup', 'fresh-a')), 'confirmed');
  sim.reconnect('B');
  sim.select('B1');
  assert.equal(sim.capture('setup', 'retry'), null);
  sim.request('B1', 'step', 'setup');
  assert.equal(sim.receiver.accept(saved, sim.now), false);
  assert.equal(sim.dispatch(sim.capture('setup', 'fresh-b')), 'confirmed');
  assert.deepEqual(sim.receiver.journal.map(e => e.id), ['control-b', 'fresh-a', 'fresh-b']);
});
