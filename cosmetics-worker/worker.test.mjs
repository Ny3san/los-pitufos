// node --test
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { DatabaseSync } from 'node:sqlite';
import { test } from 'node:test';
import worker, { serverId } from './worker.js';

const ME = 'a'.repeat(32), OTHER = 'b'.repeat(32);
const LOOK = { worn: ['Top Hat', 'None', 'Angel Wings'], colors: null, size: 100, wingSpeed: 100, hideCape: true };
const db = new DatabaseSync(':memory:');
db.exec(readFileSync(new URL('schema.sql', import.meta.url), 'utf8'));
const env = { DB: { prepare: sql => ({ bind: (...v) => ({ run: async () => db.prepare(sql).run(...v), all: async () => ({ results: db.prepare(sql).all(...v) }) }) }) } };

/** Mojang: knows one join. */
let joined, down = false;
globalThis.fetch = async url => {
    if (down) return new Response('no', { status: 403 });
    const q = new URL(url).searchParams;
    return q.get('username') === 'Me' && q.get('serverId') === joined ? Response.json({ id: ME, name: 'Me' }) : new Response(null, { status: 204 });
};

async function put(look, join = true, headers = {}) {
    const body = typeof look === 'string' ? look : JSON.stringify(look);
    if (join) joined = await serverId(body);
    return (await worker.fetch(new Request('https://x/look', { method: 'PUT', body, headers: { 'content-length': body.length, ...headers } }), env)).status;
}
const get = async ids => { const r = await worker.fetch(new Request('https://x/looks?ids=' + ids), env); return r.ok ? r.json() : r.status; };

test('a look is shared, changed and deleted', async () => {
    assert.equal(await put({ name: 'Me', ...LOOK, extra: 'x' }), 204);
    assert.deepEqual(await get(ME + ',' + OTHER), { [ME]: LOOK });
    assert.equal(await put({ name: 'Me', ...LOOK, colors: ['#5AA9FF', '#5AA9FF', '#805AA9FF'] }), 204);
    assert.equal((await get(ME))[ME].colors[2], '#805AA9FF');
    assert.equal(await put({ name: 'Me', ...LOOK, worn: ['None', 'None', 'None'] }), 204);
    assert.deepEqual(await get(ME), {});
});

test('nobody changes the look of another', async () => {
    assert.equal(await put({ name: 'Me', ...LOOK }), 204);
    assert.equal(await put({ name: 'Me', ...LOOK, size: 150 }, false), 403, 'a join for another look');
    assert.equal(await put({ name: 'Thief', ...LOOK }), 403);
    down = true;
    assert.equal(await put({ name: 'Me', ...LOOK, size: 150 }), 502);
    down = false;
    assert.equal((await get(ME))[ME].size, 100);
});

test('broken requests', async () => {
    for (const bad of ['', 'null', '[]', '{', { ...LOOK }, { name: 'a&serverId=b', ...LOOK }, { name: 'Me', ...LOOK, worn: ['<b>', 'None', 'None'] },
        { name: 'Me', ...LOOK, size: 1e9 }, { name: 'Me', ...LOOK, colors: ['red', 'red', 'red'] }]) assert.equal(await put(bad), 400, JSON.stringify(bad));
    assert.equal(await put('x'.repeat(1025)), 413);
    for (const bad of ['', "'", ME + ',', Array.from({ length: 101 }, (_, i) => String(i).padStart(32, '0')).join()]) assert.equal(await get(bad), 400);
});
