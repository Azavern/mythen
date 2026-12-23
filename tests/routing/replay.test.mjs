import test from 'node:test';
import assert from 'node:assert/strict';
import { fixture, verify } from './oracle.mjs';

for (const [fault, corrupt] of [
  ['wrong destination', journal => { journal[0].session = 'A1'; }],
  ['duplicate receiver effect', journal => journal.push({ ...journal[0] })],
  ['lost action', journal => journal.pop()],
  ['unrequested effect', journal => journal.push({ id: 'edit-1', session: 'A2', kind: 'approve' })],
]) {
  test('oracle rejects ' + fault, () => {
    const altered = structuredClone(fixture.expected);
    corrupt(altered.journal);
    assert.throws(() => verify(altered), new RegExp(fault));
  });
}

test('a matching journal cannot mask a stolen focus or changed draft', () => {
  for (const field of ['selected', 'focus', 'drafts', 'pending', 'preview']) {
    assert.throws(() => verify({ ...fixture.expected, [field]: 'corrupted' }), /UI state/);
  }
});
