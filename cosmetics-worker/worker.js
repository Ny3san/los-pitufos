import { MOJANG } from './mojang-keys.js';

/**
 * What the players of the client wear.
 *   GET /looks?ids=<uuid>,<uuid>   {"<uuid>": {worn, colors, size, wingSpeed, hideCape}}, only those who share something
 *   PUT /look                      {uuid, expires, key, keySignature, look, signature}; a look of all "None" deletes it
 * Mojang gives every account a certificate, the one the game signs its chat with: a public key with Mojang's signature
 * over the uuid, the end of its time and that key. Whoever signs the look with the key is that player. Nothing secret
 * reaches this server. (Asking Mojang who joined, as game servers do, fails: it answers Cloudflare with 403.)
 */
const MAX_BODY = 4096, MAX_IDS = 100;
const UUID = /^[0-9a-f]{32}$/, MODEL = /^[\w' -]{1,32}$/, COLOR = /^#[0-9a-fA-F]{6}$/;

const fail = (status, error) => Response.json({ error }, { status });
const bytes = base64 => Uint8Array.from(atob(base64), c => c.charCodeAt(0));

async function signed(key, hash, signature, data) {
    const rsa = await crypto.subtle.importKey('spki', key, { name: 'RSASSA-PKCS1-v1_5', hash }, false, ['verify']);
    return crypto.subtle.verify('RSASSA-PKCS1-v1_5', rsa, signature, data);
}

/** Whether the player {@code uuid} wrote this. Throws when a part is no key or no base64. */
async function genuine({ uuid, expires, key, keySignature, look, signature }, trusted) {
    if (expires < Date.now()) return false;
    const open = bytes(key), claim = new Uint8Array(24 + open.length);
    claim.set(uuid.match(/../g).map(h => parseInt(h, 16)));
    new DataView(claim.buffer).setBigInt64(16, BigInt(expires));
    claim.set(open, 24);
    const by = await Promise.all(trusted.map(mojang => signed(bytes(mojang), 'SHA-1', bytes(keySignature), claim)));
    return by.includes(true) && signed(open, 'SHA-256', bytes(signature), new TextEncoder().encode('pitufos-cosmetics:' + look));
}

/** The known fields only, or null when one is wrong. The three slots are Hat, Face, Back. */
function clean(o) {
    if (!o || typeof o !== 'object') return null;
    const three = (list, pattern) => Array.isArray(list) && list.length === 3 && list.every(s => typeof s === 'string' && pattern.test(s));
    const within = (n, min, max) => Number.isInteger(n) && n >= min && n <= max;
    if (!three(o.worn, MODEL) || o.colors !== null && !three(o.colors, COLOR)) return null;
    if (!within(o.size, 50, 150) || !within(o.wingSpeed, 0, 300) || typeof o.hideCape !== 'boolean') return null;
    return { worn: o.worn, colors: o.colors, size: o.size, wingSpeed: o.wingSpeed, hideCape: o.hideCape };
}

const parse = text => { try { return JSON.parse(text); } catch { return null; } };

async function put(request, env, trusted) {
    if (!(parseInt(request.headers.get('content-length')) <= MAX_BODY)) return fail(413, 'too long');
    const sent = parse(await request.text());
    if (!sent || !['uuid', 'key', 'keySignature', 'look', 'signature'].every(k => typeof sent[k] === 'string')
        || !UUID.test(sent.uuid) || !Number.isSafeInteger(sent.expires)) return fail(400, 'bad request');
    const look = clean(parse(sent.look));
    if (!look) return fail(400, 'bad look');
    if (!await genuine(sent, trusted).catch(() => false)) return fail(403, 'not signed by this player');

    if (look.worn.every(s => s === 'None')) await env.DB.prepare('DELETE FROM looks WHERE uuid = ?').bind(sent.uuid).run();
    else await env.DB.prepare('INSERT OR REPLACE INTO looks VALUES (?, ?)').bind(sent.uuid, JSON.stringify(look)).run();
    return new Response(null, { status: 204 });
}

async function get(url, env) {
    const ids = [...new Set((url.searchParams.get('ids') ?? '').split(','))];
    if (ids.length > MAX_IDS || !ids.every(id => UUID.test(id))) return fail(400, 'bad ids');
    const { results } = await env.DB.prepare(`SELECT uuid, look FROM looks WHERE uuid IN (${ids.map(() => '?')})`).bind(...ids).all();
    return Response.json(Object.fromEntries(results.map(r => [r.uuid, JSON.parse(r.look)])));
}

/** @param trusted the keys that sign certificates; only the test has its own */
export async function handle(request, env, trusted = MOJANG) {
    const url = new URL(request.url), route = request.method + ' ' + url.pathname;
    if (route === 'GET /looks') return get(url, env);
    if (route === 'PUT /look') return put(request, env, trusted);
    return fail(404, 'not found');
}

export default { fetch: (request, env) => handle(request, env) };
