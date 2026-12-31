// The Worker on this PC, for the tests and for a look at the pages: node local.mjs [port]
// It has no Discord: http://localhost:<port>/test/login lets you in as staff, and every request is printed.
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { createServer } from 'node:http';
import { DatabaseSync } from 'node:sqlite';
import { fileURLToPath } from 'node:url';
import { handle } from './worker.js';

export function database() {
    const db = new DatabaseSync(':memory:');
    db.exec(readFileSync(new URL('schema.sql', import.meta.url), 'utf8'));
    const prepare = (sql, v = []) => ({
        bind: (...values) => prepare(sql, values),
        run: async () => ({ meta: { changes: Number(db.prepare(sql).run(...v).changes) } }),
        all: async () => ({ results: db.prepare(sql).all(...v) }),
        first: async () => db.prepare(sql).get(...v) ?? null });
    return { db, env: { DB: { prepare, batch: all => Promise.all(all.map(s => s.all())) } } };
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
    const { db, env } = database(), port = +(process.argv[2] ?? 8787);
    db.prepare('INSERT INTO staff VALUES (?, ?)').run('1', 'test');
    db.prepare('INSERT INTO sessions VALUES (?, ?, ?, ?)').run(createHash('sha256').update('test').digest('hex'), '1', 'teste', Date.now() + 1e9);
    createServer(async (q, a) => {
        const parts = [];
        for await (const part of q) parts.push(part);
        const body = Buffer.concat(parts);
        if (q.url === '/test/login') return a.writeHead(302, { location: '/staff', 'set-cookie': '__Host-staff=test; Path=/; Secure; HttpOnly' }).end();
        const r = await handle(new Request('http://localhost:' + port + q.url, { method: q.method, headers: q.headers, body: body.length ? body : undefined }), env);
        const text = Buffer.from(await r.arrayBuffer());
        console.log(new Date().toISOString(), q.method, q.url, r.status, body.toString().slice(0, 900), '->', q.url === '/sync' ? text.toString().slice(0, 600) : '');
        a.writeHead(r.status, Object.fromEntries(r.headers)).end(text);
    }).listen(port, '127.0.0.1');
}
