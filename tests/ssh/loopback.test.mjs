import { randomBytes } from 'node:crypto';
import { once } from 'node:events';
import { createInterface } from 'node:readline';
import { test } from 'node:test';
import assert from 'node:assert/strict';
import ssh2 from 'ssh2';
import { Simulation } from '../routing/model.mjs';
import { fixture, checkEffects, verify } from '../routing/oracle.mjs';

// Every listener binds only to loopback. No process, file, forwarding or real shell exists.
async function endpoint(t, host, journal) {
  const account = fixture.sessions.find(s => s.host === host).account;
  const token = randomBytes(32).toString('hex');
  const key = ssh2.utils.generateKeyPairSync('ed25519');
  const pin = ssh2.utils.parseKey(key.public).getPublicSSH();
  const peers = new Set();
  let credentials = 0;
  let pinMismatches = 0;
  let terminal, agent;
  const server = new ssh2.Server({ hostKeys: [key.private] }, peer => {
    peers.add(peer);
    peer.on('close', () => peers.delete(peer));
    // A negative host verification deliberately closes the handshake.
    peer.on('error', () => peer.end());
    peer.on('authentication', auth => {
      if (auth.method !== 'password') return auth.reject(['password']);
      ++credentials;
      if (auth.username === account && auth.password === token) auth.accept();
      else auth.reject();
    });
    peer.on('ready', () => peer.on('session', accept => {
      const channel = accept();
      channel.on('pty', acceptPty => acceptPty());
      channel.on('shell', acceptShell => {
        const stream = acceptShell();
        terminal = stream;
        let line = '';
        stream.on('data', chunk => {
          // One bounded synthetic marker at a time. The channel determines its destination.
          line += chunk.toString('latin1');
          if (line.length > 128) return stream.close();
          if (!line.endsWith('\n')) return;
          const frame = /^([a-z0-9-]+) ([a-z0-9-]+)\n$/.exec(line);
          if (!frame) return stream.close();
          const [, id, text] = frame;
          journal.push({ session: host + '1', id, kind: 'send', text });
          stream.write('received-' + id + '\n');
          line = '';
        });
        stream.once('end', () => {
          if (line.length) journal.push({ session: host + '1', kind: 'partial input' });
          stream.end('drained\n');
        });
      });
      channel.on('exec', (acceptExec, reject, info) => {
        if (host !== 'A' || info.command !== 'fixture-event') return reject();
        const stream = acceptExec();
        agent = stream;
        stream.on('data', () => journal.push({ session: 'A2', kind: 'unexpected input' }));
        stream.once('end', () => stream.end('drained\n'));
      });
    }));
  });
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  const port = server.address().port;
  let stopped = false;
  const stop = () => {
    if (stopped) return;
    stopped = true;
    for (const peer of peers) peer.end();
    server.close();
  };
  t.after(stop);
  async function connect(trusted = pin) {
    const client = new ssh2.Client();
    t.after(() => client.end());
    const ready = once(client, 'ready');
    client.connect({
      host: '127.0.0.1', port, username: account, password: token, readyTimeout: 5000,
      hostVerifier(offered) {
        if (trusted.equals(offered)) return true;
        ++pinMismatches;
        return false;
      },
    });
    await ready;
    return client;
  }
  return {
    connect, pin, stop, credentials: () => credentials, pinMismatches: () => pinMismatches,
    alert: () => agent.write('pending-edit-1\n'),
    output: line => terminal.write(line + '\n'),
  };
}

async function open(client, agent = false) {
  const stream = await new Promise((resolve, reject) => {
    function opened(error, channel) { if (error) reject(error); else resolve(channel); }
    if (agent) client.exec('fixture-event', opened);
    else client.shell({ term: 'xterm', cols: 80, rows: 24 }, opened);
  });
  const lines = createInterface({ input: stream })[Symbol.asyncIterator]();
  async function expect(line) {
    const next = await lines.next();
    assert.ok(!next.done && next.value === line, 'missing or unexpected SSH frame');
  }
  async function send({ id, kind, text }) {
    assert.equal(kind, 'send');
    stream.write(id + ' ' + text + '\n');
    await expect('received-' + id);
  }
  async function finish(tail) {
    // Ordered EOF forces the server to inspect every byte, including a partial paste.
    stream.end(tail);
    await expect('drained');
    assert.ok((await lines.next()).done);
  }
  return { expect, send, finish };
}

async function trial(t) {
  const journal = [];
  const a = await endpoint(t, 'A', journal);
  const b = await endpoint(t, 'B', journal);
  const clientA = await a.connect();
  const clientB = await b.connect();
  const channels = {
    A1: await open(clientA),
    B1: await open(clientB),
    A2: await open(clientA, true),
  };
  const model = new Simulation(fixture);
  async function apply(step) {
    if (step.op === 'request') {
      a.alert();
      await channels[step.session].expect('pending-' + step.id);
    }
    // Forward every new model effect, including any accidental dispatch on rotate or cancel.
    // Only the two SSH servers populate the journal used by the oracle.
    const dispatched = model.receiver.journal;
    const offset = dispatched.length;
    model.apply(step);
    for (const effect of dispatched.slice(offset)) await channels[effect.session].send(effect);
  }
  return { a, b, clientA, channels, model, apply, journal };
}

async function replay(t, fault = 'none') {
  const { channels, model, apply, journal } = await trial(t);
  if (fault === 'crossed') [channels.A1, channels.B1] = [channels.B1, channels.A1];
  for (const step of fixture.steps) {
    await apply(step);
    if (step.op === 'preview') {
      assert.equal(model.preview.target.id, fixture.selected);
      assert.equal(model.preview.text, step.text);
    }
  }
  await Promise.all([
    channels.A1.finish(),
    channels.A2.finish(),
    channels.B1.finish(fault === 'partial' ? 'pending' : undefined),
  ]);
  return { ...model.snapshot(), journal };
}

test(fixture.revision + ' / SSH ' + fixture.scenario, { timeout: 20000 }, async t => {
  verify(await replay(t));
});

test('oracle rejects a real SSH send with the two Build channels swapped', { timeout: 20000 }, async t => {
  const crossed = await replay(t, 'crossed');
  assert.deepEqual(crossed.journal, [{ ...fixture.expected.journal[0], session: 'A1' }]);
  assert.throws(() => verify(crossed), assert.AssertionError);
});

test('the post-cancel check catches a partial write without a newline', { timeout: 20000 }, async t => {
  const partial = await replay(t, 'partial');
  assert.deepEqual(partial.journal.at(-1), { session: 'B1', kind: 'partial input' });
  assert.throws(() => verify(partial), assert.AssertionError);
});

test('SSH pin refusal, 100 switches during 1 MiB output and ten sends after disconnect', { timeout: 20000 }, async t => {
  const { a, b, clientA, channels, model, apply, journal } = await trial(t);
  const expected = [];
  async function send(session, id) {
    expected.push({ session, id, kind: 'send', text: id });
    model.select(session);
    await apply({ op: 'send', id, text: id });
  }
  await send('B1', 'control-b1');
  await apply({ op: 'request', session: 'A2', id: 'edit-1' });
  await send('A1', 'control-a1');
  assert.equal(a.credentials(), 1);
  assert.equal(b.credentials(), 1);
  // Present a different trusted key to the same test endpoint. Authentication must not start.
  assert.equal(a.pinMismatches(), 0);
  await assert.rejects(a.connect(b.pin));
  assert.equal(a.pinMismatches(), 1);
  assert.equal(a.credentials(), 1);
  const size = 1024 * 1024;
  let bytes = 0;
  for (let i = 0; i < 100; ++i) {
    const [target, source, other] = i % 2 ? ['A1', b, 'B1'] : ['B1', a, 'A1'];
    const count = Math.floor(size * (i + 1) / 100) - bytes;
    const line = ('output-' + i).padEnd(count - 1, '.');
    source.output(line);
    await Promise.all([channels[other].expect(line), send(target, 'marker-' + i)]);
    bytes += Buffer.byteLength(line) + 1;
  }
  assert.equal(bytes, size);
  assert.equal(model.pending.get('A2').id, 'edit-1');
  const closed = once(clientA, 'close');
  a.stop();
  await closed;
  model.disconnect('A');
  for (let i = 0; i < 10; ++i) await send('B1', 'after-disconnect-' + i);
  await channels.B1.finish();
  assert.equal(a.credentials(), 1);
  checkEffects(expected, journal);
});
