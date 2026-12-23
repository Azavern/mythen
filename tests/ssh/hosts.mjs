import { once } from 'node:events';
import { writeFileSync } from 'node:fs';
import ssh2 from 'ssh2';

const address = '127.0.0.1';
const hosts = [
  { port: 24681, session: 'A1', account: 'alpha', directory: '/lab/project-a' },
  { port: 24682, session: 'B1', account: 'bravo', directory: '/lab/project-b' },
];

// Fixed synthetic responses only. Nothing supplied over SSH reaches a shell or the filesystem.
function reply(host, line) {
  if (line === 'pwd') return host.directory;
  if (line === 'whoami') return host.account;
  if (line === 'help') return 'pwd, whoami, help, echo <text>';
  if (line === 'echo') return '';
  if (line.startsWith('echo ')) return line.slice(5);
  return 'unsupported command';
}

function terminal(stream, host) {
  let line = '';
  let afterCR = false;
  let remaining = 1024;
  stream.on('error', () => stream.close());
  stream.once('end', () => stream.end());
  stream.on('data', chunk => {
    if (stream.writableEnded) return;
    for (const byte of chunk) {
      const skip = afterCR && byte === 10;
      afterCR = byte === 13;
      if (skip) continue;
      if (afterCR || byte === 10) {
        const response = host.session + ' ' + reply(host, line) + '\n';
        line = '';
        if (--remaining === 0) return stream.end(response);
        if (!stream.write(response)) return stream.end();
      } else if (byte < 32 || byte > 126 || line.length >= 512) {
        return stream.end(host.session + ' invalid input\n');
      } else {
        line += String.fromCharCode(byte);
      }
    }
  });
}

async function listen(host) {
  const key = ssh2.utils.generateKeyPairSync('ecdsa', { bits: 256 });
  const server = new ssh2.Server({ hostKeys: [key.private] }, peer => {
    peer.on('error', () => peer.end());
    peer.once('authentication', auth => {
      if (auth.method === 'none' && auth.username === host.account) return auth.accept();
      auth.reject([]);
      peer.end();
    });
    peer.once('ready', () => peer.once('session', accept => {
      const session = accept();
      let pty = false;
      session.once('pty', acceptPty => {
        pty = true;
        acceptPty?.();
      });
      session.once('shell', (acceptShell, reject) => {
        if (!pty) return reject?.();
        terminal(acceptShell(), host);
      });
    }));
  });
  server.maxConnections = 4;
  server.listen(host.port, address);
  await once(server, 'listening');
  return '[' + address + ']:' + host.port + ' ' + key.public.trim();
}

try {
  const pins = await Promise.all(hosts.map(listen));
  writeFileSync(new URL('./node_modules/.mythen-known-hosts', import.meta.url), pins.join('\n') + '\n');
  setTimeout(() => process.exit(0), 30 * 60 * 1000);
} catch {
  console.error('Unable to start both local SSH fixtures or write their public pins.');
  process.exit(1);
}
