#!/usr/bin/env node
// Claude-Code-Hook -> Handy (ntfy-Protokoll). Aufruf: node claude-phone-hook.mjs ask|done
// Config: ~/.claude/phone.json  {"server":"https://ntfy.sh","topic":"claude-...","wait":90}
// Bei jedem Fehler/Timeout: keine Ausgabe, Exit 0 -> Claude Code fragt ganz normal am PC.
import { readFileSync } from 'node:fs';
import { homedir } from 'node:os';
import { basename, join } from 'node:path';
import { randomBytes } from 'node:crypto';

try {
  const mode = process.argv[2];
  const cfg = JSON.parse(readFileSync(process.env.CLAUDE_PHONE_CONFIG || join(homedir(), '.claude', 'phone.json'), 'utf8'));
  const server = cfg.server.replace(/\/+$/, '');
  const input = JSON.parse(readFileSync(0, 'utf8') || '{}');
  const project = basename(input.cwd || '');
  const where = project ? ` (${project})` : '';

  const push = async (title, message, tags) => {
    const r = await fetch(server, {
      method: 'POST',
      body: JSON.stringify({ topic: cfg.topic, title, message, tags, priority: 4 }),
    });
    if (!r.ok) throw new Error(`push ${r.status}`);
  };

  if (mode === 'done') {
    await push(`Claude ist fertig${where}`, (input.last_assistant_message || 'Aufgabe beendet.').slice(0, 300), ['done']);
  } else if (mode === 'ask') {
    const ti = input.tool_input || {};
    if (input.tool_name === 'AskUserQuestion') {
      // Antworten muss man am PC; hier nur Bescheid geben, keine Entscheidung treffen.
      await push(`Claude hat eine Frage${where}`, JSON.stringify(ti).slice(0, 400), ['info']);
    } else {
      const rid = randomBytes(3).toString('hex');
      const ac = new AbortController();
      const timer = setTimeout(() => ac.abort(), (cfg.wait ?? 90) * 1000);
      // erst lauschen, dann senden -> keine verpasste Antwort
      const res = await fetch(`${server}/${cfg.topic}-r/json`, { signal: ac.signal });
      const what = ti.command || ti.file_path || ti.url || ti.pattern || JSON.stringify(ti);
      await push(`Claude fragt${where}: ${input.tool_name}`, ((ti.description ? ti.description + '\n' : '') + what).slice(0, 500), ['ask', rid]);
      const answer = await waitFor(res, rid);
      clearTimeout(timer);
      if (answer) {
        const decision = answer === 'allow'
          ? { behavior: 'allow' }
          : { behavior: 'deny', message: 'Vom Handy abgelehnt', interrupt: false };
        console.log(JSON.stringify({ hookSpecificOutput: { hookEventName: 'PermissionRequest', decision } }));
      }
    }
  }
} catch (e) {
  console.error(`claude-phone: ${e.message}`); // nur Log, Claude Code fragt dann normal
}
process.exit(0);

async function waitFor(res, rid) {
  const dec = new TextDecoder();
  let buf = '';
  try {
    for await (const chunk of res.body) {
      buf += dec.decode(chunk, { stream: true });
      let i;
      while ((i = buf.indexOf('\n')) >= 0) {
        const line = buf.slice(0, i).trim();
        buf = buf.slice(i + 1);
        if (!line) continue;
        const m = JSON.parse(line);
        const [r, d] = (m.message || '').split(' ');
        if (m.event === 'message' && r === rid && (d === 'allow' || d === 'deny')) return d;
      }
    }
  } catch { /* Timeout/Abbruch */ }
  return null;
}
