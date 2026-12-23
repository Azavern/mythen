import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

export const fixture = JSON.parse(readFileSync(
  new URL('../fixtures/switch_during_paste.json', import.meta.url), 'utf8'));

// Compare receiver observations, never the sender's count of attempted calls.
export function checkEffects(expected, received) {
  const byId = new Map(expected.map(effect => [effect.id, effect]));
  assert.equal(byId.size, expected.length, 'duplicate expected effect');
  const seen = new Set();
  for (const effect of received) {
    assert.ok(!seen.has(effect.id), 'duplicate receiver effect');
    seen.add(effect.id);
    const wanted = byId.get(effect.id);
    assert.ok(wanted, 'unrequested effect');
    assert.equal(effect.session, wanted.session, 'wrong destination');
    assert.deepEqual(effect, wanted, 'receiver payload mismatch');
  }
  assert.equal(received.length, expected.length, 'lost action');
  assert.deepEqual(received, expected, 'receiver order changed');
}

export function verify(snapshot, spec = fixture) {
  assert.equal(spec.version, 1);
  checkEffects(spec.expected.journal, snapshot.journal);
  assert.deepEqual(snapshot, spec.expected, 'UI state or receiver trace differs');
}
