// Selbsttest des Hooks gegen einen Mini-Ersatz für ntfy. Aufruf: node test.mjs
import http from 'node:http';
import assert from 'node:assert';
import { spawn } from 'node:child_process';
import { writeFileSync, mkdtempSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const subs = new Map(); // topic -> Response[]
const seen = [];        // alle veröffentlichten Nachrichten
const srv = http.createServer((req, res) => {
  let body = '';
  req.on('data', d => (body += d));
  req.on('end', () => {
    const url = new URL(req.url, 'http://x');
    if (req.method === 'POST') {
      const m = url.pathname === '/' ? JSON.parse(body) : { topic: url.pathname.slice(1), message: body };
      const msg = { id: String(seen.length + 1), event: 'message', time: Math.floor(Date.now() / 1000), ...m };
      seen.push(msg);
      for (const r of subs.get(m.topic) || []) r.write(JSON.stringify(msg) + '\n');
      res.end('{}');
    } else {
      const topic = url.pathname.split('/')[1];
      res.writeHead(200, { 'content-type': 'application/x-ndjson' });
      res.write(JSON.stringify({ event: 'open' }) + '\n');
      subs.set(topic, [...(subs.get(topic) || []), res]);
    }
  });
});
await new Promise(r => srv.listen(0, r));
const server = `http://127.0.0.1:${srv.address().port}`;
const cfgFile = join(mkdtempSync(join(tmpdir(), 'cp-')), 'phone.json');
writeFileSync(cfgFile, JSON.stringify({ server, topic: 't1', wait: 3 }));

const run = (mode, input) => new Promise(resolve => {
  const p = spawn('node', [new URL('./claude-phone-hook.mjs', import.meta.url).pathname, mode], { env: { ...process.env, CLAUDE_PHONE_CONFIG: cfgFile } });
  let out = '';
  p.stdout.on('data', d => (out += d));
  p.stdin.end(JSON.stringify(input));
  p.on('close', code => resolve({ out, code }));
});
const ask = { tool_name: 'Bash', cwd: '/x/meinprojekt', tool_input: { command: 'rm -rf node_modules', description: 'aufräumen' } };
const phone = decision => setTimeout(() => {
  const m = seen.find(s => s.topic === 't1' && s.tags?.[0] === 'ask');
  fetch(`${server}/t1-r`, { method: 'POST', body: `${m.tags[1]} ${decision}` });
}, 300);

phone('allow');
let r = await run('ask', ask);
assert.deepStrictEqual(JSON.parse(r.out).hookSpecificOutput.decision, { behavior: 'allow' });
assert.match(seen[0].title, /meinprojekt.*Bash/);

seen.length = 0; phone('deny');
r = await run('ask', ask);
assert.strictEqual(JSON.parse(r.out).hookSpecificOutput.decision.behavior, 'deny');

seen.length = 0; // keine Antwort -> keine Ausgabe, Exit 0 (normaler Dialog am PC)
r = await run('ask', ask);
assert.strictEqual(r.out, ''); assert.strictEqual(r.code, 0);

seen.length = 0;
r = await run('done', { cwd: '/x/meinprojekt', last_assistant_message: 'Fertig!' });
assert.deepStrictEqual(seen[0].tags, ['done']); assert.strictEqual(seen[0].message, 'Fertig!');

console.log('OK');
process.exit(0);
