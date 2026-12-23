import test from 'node:test';
import assert from 'node:assert/strict';
import { fixture, verify, checkEffects } from './oracle.mjs';
import { replay, Simulation } from './model.mjs';

test(fixture.revision + ' / ' + fixture.scenario, () => {
  const state = replay(fixture);
  verify(state);
  assert.deepEqual(replay(fixture), state);
});

test('100 switches across identical labels with independent receiver markers', () => {
  const sim = new Simulation(fixture);
  const expected = [];
  for (let i = 0; i < 100; ++i) {
    const session = i % 2 ? 'B1' : 'A1';
    const id = 'send-' + i;
    const text = 'marker-' + i;
    sim.select(session);
    const saved = sim.capture('send', id, text);
    sim.request('A2', 'alert-' + i);
    assert.equal(sim.dispatch(saved), 'confirmed');
    expected.push({ session, id, text, kind: 'send' });
  }
  checkEffects(expected, sim.snapshot().journal);
  sim.apply({ op: 'preview', text: 'paste' });
  const ticket = sim.preview;
  sim.select('A1');
  assert.equal(sim.preview, null);
  assert.equal(sim.dispatch(ticket), 'blocked');
  checkEffects(expected, sim.snapshot().journal);
});

for (const kind of ['send', 'allow']) {
  for (const fault of ['before', 'after']) {
    test('five interruptions ' + fault + ' ' + kind + ' / no replay and fresh action works', () => {
      for (let i = 0; i < 5; ++i) {
        const sim = new Simulation(fixture);
        const agent = kind === 'allow';
        const session = agent ? 'A2' : 'B1';
        sim.select(session);
        const capture = id => {
          if (agent) sim.request(session, 'intent-' + id);
          return sim.capture(kind, id);
        };
        assert.equal(sim.dispatch(capture('positive')), 'confirmed');
        const ticket = capture('interrupt-' + i);
        assert.equal(sim.dispatch(ticket, fault), fault === 'before' ? 'unsent' : 'unknown');
        const count = fault === 'before' ? 1 : 2;
        assert.equal(sim.receiver.journal.length, count);
        sim.advance(1500);
        sim.reconnect(ticket.target.host);
        assert.equal(sim.dispatch(ticket), 'blocked');
        assert.equal(sim.receiver.journal.length, count);
        assert.equal(sim.pending.size, 0);
        assert.equal(sim.dispatch(capture('new')), 'confirmed');
        assert.equal(sim.receiver.journal.length, count + 1);
        assert.ok(sim.receiver.journal.every(effect => effect.session === session));
      }
    });
  }
}

test('lock, duplicate response and changed authority cannot apply a decision', () => {
  const sim = new Simulation(fixture);
  sim.select('A2');
  sim.request('A2', 'edit');
  const former = sim.capture('allow', 'response-1');
  sim.lock();
  sim.reconnect('A');
  assert.equal(sim.dispatch(former), 'blocked');
  sim.locked = false;
  sim.reconnect('A');
  assert.equal(sim.dispatch(former), 'blocked');
  const fresh = sim.capture('deny', 'response-2');
  assert.equal(sim.dispatch(fresh), 'confirmed');
  assert.equal(sim.receiver.accept(fresh, sim.now), false);
  assert.equal(sim.dispatch(fresh), 'blocked');
  sim.request('A2', 'edit2');
  const superseded = sim.capture('allow', 'response-3');
  sim.request('A2', 'edit3');
  assert.equal(sim.dispatch(superseded), 'blocked');
  assert.equal(sim.receiver.accept(superseded, sim.now), false);
  assert.deepEqual(sim.receiver.journal.map(e => e.kind), ['deny']);
});

test('replacement instances with a matching label can never inherit a controller', () => {
  for (const field of ['host', 'address', 'account', 'workspace', 'id', 'remoteId', 'hostEpoch', 'controllerEpoch']) {
    const sim = new Simulation(fixture);
    assert.equal(sim.dispatch(sim.capture('send', 'baseline')), 'confirmed');
    const stale = sim.capture('send', 'stale');
    sim.disconnect('B');
    const instance = sim.receiver.instances.get('B1');
    instance[field] = typeof instance[field] === 'number' ? 2 : 'replacement';
    sim.reconnect('B');
    assert.equal(sim.ready('B1'), false, field);
    assert.equal(sim.dispatch(stale), 'blocked', field);
    assert.equal(sim.receiver.accept(stale, sim.now), false, field);
    assert.equal(sim.receiver.journal.length, 1);
  }
});

test('60 simulated seconds of outage on A still allow ten acknowledgments on B', () => {
  const sim = new Simulation(fixture);
  sim.disconnect('A');
  for (let i = 0; i < 10; ++i) {
    sim.advance(6000);
    assert.equal(sim.dispatch(sim.capture('send', 'cmd-' + i)), 'confirmed');
  }
  assert.equal(sim.now, 60000);
  assert.equal(sim.receiver.journal.length, 10);
  assert.ok(sim.receiver.journal.every(e => e.session === 'B1'));
});

test('every setup step needs a fresh preview after disconnect or expiry', () => {
  const sim = new Simulation(fixture);
  sim.request('B1', 'setup-control', 'setup');
  assert.equal(sim.dispatch(sim.capture('setup', 'control')), 'confirmed');
  for (let i = 0; i < 10; ++i) {
    sim.request('B1', 'setup-' + i, 'setup');
    const stale = sim.capture('setup', 'decision-' + i);
    sim.disconnect('B');
    sim.advance(1000);
    sim.reconnect('B');
    assert.equal(sim.dispatch(stale), 'blocked');
    assert.equal(sim.receiver.accept(stale, sim.now), false);
    assert.equal(sim.capture('setup', 'retry-' + i), null);
  }
  assert.equal(sim.receiver.journal.length, 1);
});
