// node --test
import assert from 'node:assert/strict';
import { generateKeyPairSync, sign } from 'node:crypto';
import { existsSync, readFileSync } from 'node:fs';
import { DatabaseSync } from 'node:sqlite';
import { test } from 'node:test';
import { MOJANG } from './mojang-keys.js';
import worker, { handle } from './worker.js';

const ME = 'a'.repeat(32), OTHER = 'b'.repeat(32), DAY = 86400000;
const LOOK = { worn: ['Top Hat', 'None', 'Angel Wings'], colors: null, size: 100, wingSpeed: 100, hideCape: true };
const db = new DatabaseSync(':memory:');
db.exec(readFileSync(new URL('schema.sql', import.meta.url), 'utf8'));
const env = { DB: { prepare: sql => ({ bind: (...v) => ({ run: async () => db.prepare(sql).run(...v), all: async () => ({ results: db.prepare(sql).all(...v) }) }) }) } };

const pair = bits => generateKeyPairSync('rsa', { modulusLength: bits }), spki = k => k.publicKey.export({ type: 'spki', format: 'der' });
const mojang = pair(4096), mine = pair(2048), stranger = pair(2048), trusted = [spki(stranger).toString('base64'), spki(mojang).toString('base64')];

/** What the client sends. */
function request(look, { uuid = ME, expires = Date.now() + DAY, issuer = mojang, signer = mine } = {}) {
    const head = Buffer.alloc(24), key = spki(mine), text = typeof look === 'string' ? look : JSON.stringify(look);
    head.write(uuid, 'hex');
    head.writeBigInt64BE(BigInt(expires), 16);
    return { uuid, expires, key: key.toString('base64'), keySignature: sign('sha1', Buffer.concat([head, key]), issuer.privateKey).toString('base64'),
        look: text, signature: sign('sha256', Buffer.from('pitufos-cosmetics:' + text), signer.privateKey).toString('base64') };
}
async function put(sent, keys = trusted) {
    const body = typeof sent === 'string' ? sent : JSON.stringify(sent);
    return (await handle(new Request('https://x/look', { method: 'PUT', body, headers: { 'content-length': body.length } }), env, keys)).status;
}
const get = async ids => { const r = await worker.fetch(new Request('https://x/looks?ids=' + ids), env); return r.ok ? r.json() : r.status; };

test('a look is shared, changed and deleted', async () => {
    assert.equal(await put(request({ ...LOOK, extra: 'x' })), 204);
    assert.deepEqual(await get(ME + ',' + OTHER), { [ME]: LOOK });
    assert.equal(await put(request({ ...LOOK, colors: ['#5AA9FF', '#5AA9FF', '#000000'] })), 204);
    assert.equal((await get(ME))[ME].colors[2], '#000000');
    assert.equal(await put(request({ ...LOOK, worn: ['None', 'None', 'None'] })), 204);
    assert.deepEqual(await get(ME), {});
});

test('nobody changes the look of another', async () => {
    assert.equal(await put(request(LOOK)), 204);
    const big = { ...LOOK, size: 150 };
    assert.equal(await put({ ...request(big), uuid: OTHER }), 403, 'the certificate of someone else');
    assert.equal(await put({ ...request(LOOK), look: JSON.stringify(big) }), 403, 'the signature of another look');
    assert.equal(await put(request(big, { signer: stranger })), 403, 'a certificate without its private key');
    assert.equal(await put(request(big, { issuer: mine })), 403, 'a certificate made at home');
    assert.equal(await put(request(big, { expires: Date.now() - 1 })), 403, 'an old certificate');
    assert.equal(await put({ ...request(big), expires: Date.now() + 9 * DAY }), 403, 'a certificate made longer');
    assert.equal(await put(request(big), MOJANG), 403, 'the real Worker trusts only Mojang');
    for (const part of ['key', 'keySignature', 'signature']) for (const bad of ['', '?', 'AAAA']) assert.equal(await put({ ...request(big), [part]: bad }), 403, part);
    assert.equal((await get(ME))[ME].size, 100);
});

test('broken requests', async () => {
    for (const bad of ['', 'null', '[]', '{', '{}', { ...request(LOOK), uuid: "'" }, { ...request(LOOK), expires: '1' }, { ...request(LOOK), look: LOOK },
        request('null'), request('{'), request({ ...LOOK, worn: ['<b>', 'None', 'None'] }), request({ ...LOOK, size: 1e9 }), request({ ...LOOK, colors: ['red', 'red', 'red'] })])
        assert.equal(await put(bad), 400, JSON.stringify(bad));
    assert.equal(await put('x'.repeat(4097)), 413);
    for (const bad of ['', "'", ME + ',', Array.from({ length: 101 }, (_, i) => String(i).padStart(32, '0')).join()]) assert.equal(await get(bad), 400);
});

// written by the gradle task "check": the Java side signs, this side verifies
const java = new URL('../build/cosmetics-request.json', import.meta.url);
test('the request of the client', { skip: !existsSync(java) }, async () => {
    const { request, mojang } = JSON.parse(readFileSync(java, 'utf8'));
    assert.equal(await put(request, [mojang]), 204);
    assert.deepEqual((await get(JSON.parse(request).uuid))[JSON.parse(request).uuid], LOOK);
});
