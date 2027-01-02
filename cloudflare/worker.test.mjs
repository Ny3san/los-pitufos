import { Hub } from './hub.js';
// node --test
import assert from 'node:assert/strict';
import { generateKeyPairSync, sign } from 'node:crypto';
import { existsSync, readFileSync } from 'node:fs';
import { test } from 'node:test';
import { database } from './local.mjs';
import { MOJANG } from './mojang-keys.js';
import worker, { forget, handle } from './worker.js';

const ME = 'a'.repeat(32), OTHER = 'b'.repeat(32), DAY = 86400000, STAFF = '111', SITE = 'https://x';
const EACH = [[50, 300, '#FF0000'], [100, 100, null], [150, 0, null], [100, 100, null]];
const LOOK = { worn: ['Top Hat', 'None', 'Angel Wings'], colors: null, size: 100, wingSpeed: 100, hideCape: true, each: EACH };
const DRESS = { skin: 'c'.repeat(64), slim: true, role: { name: 'Dono', color: 0xFF5555, look: '[' + '1ff5555'.repeat(4) }, alias: 'Fake Nick' };
const SAID = { name: 'Steve', discord: null, discordName: null, look: LOOK, dress: DRESS, friends: [], ask: [] };
const { env, db } = database();
Object.assign(env, { DISCORD_ID: '5', DISCORD_SECRET: 's' });
db.prepare('INSERT INTO staff VALUES (?, ?)').run(STAFF, 'boss');

const pair = bits => generateKeyPairSync('rsa', { modulusLength: bits }), spki = k => k.publicKey.export({ type: 'spki', format: 'der' });
const mojang = pair(4096), mine = pair(2048), stranger = pair(2048), trusted = [spki(stranger).toString('base64'), spki(mojang).toString('base64')];

/** What the client sends. */
function request(said, { uuid = ME, expires = Date.now() + DAY, issuer = mojang, signer = mine } = {}) {
    const head = Buffer.alloc(24), key = spki(mine), text = typeof said === 'string' ? said : JSON.stringify({ ...SAID, ...said });
    head.write(uuid, 'hex');
    head.writeBigInt64BE(BigInt(expires), 16);
    return { uuid, expires, key: key.toString('base64'), keySignature: sign('sha1', Buffer.concat([head, key]), issuer.privateKey).toString('base64'),
        look: text, signature: sign('sha256', Buffer.from('pitufos-cosmetics:' + text), signer.privateKey).toString('base64') };
}
const unsigned = (uuid, said) => ({ uuid, look: JSON.stringify({ ...SAID, ...said }) });
async function send(path, body, headers = {}, keys = trusted) {
    if (typeof body !== 'string') body = JSON.stringify(body);
    const r = await handle(new Request(SITE + path, { method: 'POST', body, headers: { 'content-length': Buffer.byteLength(body), origin: SITE, ...headers } }), env, keys);
    return r.ok ? r.json() : r.status;
}
const sync = (sent, keys) => send('/sync', sent, {}, keys);
const asks = (who, extra) => sync(request({ ask: [ME, OTHER], ...extra }, { uuid: who }));
const get = (path, headers) => worker.fetch(new Request(SITE + path, { headers }), env);

test('a look is there while the game is open', async () => {
    assert.deepEqual(await sync(request()), { looks: {}, staff: false, sanction: null });
    assert.deepEqual((await asks(OTHER)).looks, { [ME]: { look: LOOK, dress: null }, [OTHER]: { look: LOOK, dress: null } });
    await sync(request({ look: { ...LOOK, worn: ['None', 'None', 'None'] }, dress: null }));
    assert.equal((await asks(OTHER)).looks[ME], undefined, 'nothing on');
    const twins = { ...LOOK, worn: ['None', 'None', 'None'], pets: 3 };
    await sync(request({ look: twins }));
    assert.deepEqual((await asks(OTHER)).looks[ME].look, twins);
    const skull = { ...LOOK, worn: ['None', 'None', 'None'], skull: true };
    await sync(request({ look: skull, dress: null }));
    assert.deepEqual((await asks(OTHER)).looks[ME], { look: skull, dress: null });
    const spring = { ...skull, hideCape: false, worn: ['Seal Hat', 'None', 'Easter Feather Wings'] };
    await sync(request({ look: spring, dress: null }));
    assert.deepEqual((await asks(OTHER)).looks[ME].look, spring);
    await sync(request({ look: { ...skull, skull: 'https://invalid.example' }, dress: null }));
    assert.equal((await asks(OTHER)).looks[ME], undefined);
    await sync(request({ look: { ...twins, pets: 4 }, dress: null }));
    assert.equal((await asks(OTHER)).looks[ME], undefined);
    await sync(request());
    assert.deepEqual(await sync(request('{"bye":true}')), {});
    assert.equal((await asks(OTHER)).looks[ME], undefined, 'closed');
    await sync(request());
    db.prepare('UPDATE players SET seen = seen - 151000 WHERE uuid = ?').run(ME);
    assert.equal((await asks(OTHER)).looks[ME], undefined, 'crashed');
    await sync(request());
    assert.deepEqual((await asks(OTHER)).looks[ME].look, LOOK, 'injected again');
});

test('skin, role and name only reach friends', async () => {
    await sync(request({ friends: [OTHER] }));
    assert.deepEqual((await asks(OTHER)).looks[ME], { look: LOOK, dress: DRESS });
    assert.equal((await asks('d'.repeat(32))).looks[ME].dress, null);
    assert.equal((await sync(unsigned(OTHER, { ask: [ME] }))).looks[ME].dress, null, 'someone who only says to be the friend');
    await sync(request({ friends: [OTHER], look: null }));
    assert.deepEqual((await asks(OTHER)).looks[ME], { look: null, dress: DRESS });
});

test('nobody writes for another', async () => {
    await sync(request());
    const big = { look: { ...LOOK, size: 150 } };
    assert.equal(await sync({ ...request(big), uuid: OTHER }), 403, 'the certificate of someone else');
    assert.equal(await sync({ ...request(), look: request(big).look }), 403, 'the signature of another text');
    assert.equal(await sync(request(big, { signer: stranger })), 403, 'a certificate without its private key');
    assert.equal(await sync(request(big, { issuer: mine })), 403, 'a certificate made at home');
    assert.equal(await sync(request(big, { expires: Date.now() - 1 })), 403, 'an old certificate');
    assert.equal(await sync({ ...request(big), expires: Date.now() + 9 * DAY }), 403, 'a certificate made longer');
    assert.equal(await sync(request(big), MOJANG), 403, 'the real Worker trusts only Mojang');
    for (const part of ['key', 'keySignature', 'signature']) for (const bad of ['', '?', 'AAAA']) assert.equal(await sync({ ...request(big), [part]: bad }), 403, part);
    await sync(unsigned(ME, big));
    await sync(unsigned(ME, {}).look && { uuid: ME, look: '{"bye":true}' });
    assert.deepEqual((await asks(OTHER)).looks[ME].look, LOOK);
});

test('broken requests', async () => {
    for (const bad of ['', 'null', '[]', '{', '{}', { ...request(), uuid: "'" }, { ...request(), expires: '1' }, { ...request(), look: LOOK }, request('null'), request('{'), request('{}'), request('3'),
        ...[{ look: { ...LOOK, worn: ['<b>', 'None', 'None'] } }, { look: { ...LOOK, size: 1e9 } }, { look: { ...LOOK, each: EACH.slice(1) } }, { look: { ...LOOK, each: [[1e9, 0, null], ...EACH.slice(1)] } }, { look: { ...LOOK, each: [[100, 0, '<b>'], ...EACH.slice(1)] } }, { look: { ...LOOK, colors: ['red', 'red', 'red'] } }, { look: 3 },
            { name: '<b>' }, { discord: 'x' }, { discordName: 'a\nb' }, { friends: ['x'] }, { ask: Array(101).fill(ME) }, { ask: null },
            { dress: { ...DRESS, skin: 'https://x' } }, { dress: { ...DRESS, slim: 1 } }, { dress: { ...DRESS, role: { name: '\u00a7cDono', color: 1 } } }, { dress: { ...DRESS, role: { name: 'Dono', color: -1 } } },
            { dress: { ...DRESS, role: { name: 'Dono', color: 1, look: '1ff555' } } }, { dress: { ...DRESS, alias: '\u00a7cNick' } }, { dress: { ...DRESS, alias: 'x'.repeat(33) } }].map(b => request(b))])
        assert.equal(await sync(bad), 400, JSON.stringify(bad));
    assert.equal(await sync('x'.repeat(12001)), 413);
    assert.equal((await sync(request({ ask: Array.from({ length: 100 }, (_, i) => String(i).padStart(32, '0')) }))).staff, false);
});

/** Discord's side of the login. */
async function login(id, state) {
    const real = globalThis.fetch, to = await get('/staff/login'), jar = to.headers.get('set-cookie').split(';')[0], asked = new URL(to.headers.get('location'));
    assert.equal(asked.origin + asked.pathname, 'https://discord.com/oauth2/authorize');
    assert.equal(asked.searchParams.get('redirect_uri'), SITE + '/staff/callback');
    globalThis.fetch = async (url, o) => {
        if (url.endsWith('/token')) { assert.equal(o.body.get('client_secret'), 's'); return Response.json({ access_token: 't' }); }
        assert.equal(o.headers.authorization, 'Bearer t');
        return Response.json({ id, username: 'chefe' });
    };
    const back = await get('/staff/callback?code=c&state=' + (state ?? asked.searchParams.get('state')), { cookie: jar }).finally(() => { globalThis.fetch = real; });
    return { to: back.headers.get('location'), cookie: back.headers.getSetCookie().find(c => /^__Host-staff=./.test(c))?.split(';')[0] };
}

test('only the list gets in', async () => {
    assert.equal((await login('222')).to, '/staff?erro=lista');
    assert.equal((await login(STAFF, 'wrong')).to, '/staff?erro=login');
    assert.equal((await get('/staff/data')).status, 401);
    assert.equal((await get('/staff/data', { cookie: '__Host-staff=x' })).status, 401);
    assert.equal(await send('/staff/revoke', { uuid: ME, signed: 1, reason: 'x', hours: 1 }), 401);
    const { to, cookie } = await login(STAFF);
    assert.equal(to, '/staff');
    assert.equal((await get('/staff/data', { cookie })).status, 200);
    assert.equal(await send('/staff/lift', {}, { cookie, origin: 'https://evil' }), 403);
    db.exec("DELETE FROM staff");
    assert.equal((await get('/staff/data', { cookie })).status, 401, 'taken from the list');
    db.prepare('INSERT INTO staff VALUES (?, ?)').run(STAFF, 'boss');
    await send('/staff/logout', {}, { cookie });
    assert.equal((await get('/staff/data', { cookie })).status, 401, 'logged out');
});

test('a block, its appeal and its end', async () => {
    const { cookie } = await login(STAFF), act = (path, body) => send('/staff/' + path, body, { cookie }), data = async () => (await get('/staff/data', { cookie })).json();
    assert.equal((await sync(request({ discord: STAFF, discordName: 'chefe' }))).staff, true);
    const listed = (await data()).players.find(p => p.uuid === ME && p.signed);
    assert.equal(listed.discordName, 'chefe');
    const block = { uuid: ME, signed: 1, reason: 'Motivo <b>', hours: 1 };
    for (const bad of [{ reason: ' ' }, { reason: 'x'.repeat(201) }, { hours: 2 }, { hours: '1' }, { uuid: 'x' }, { signed: null }]) assert.equal(await act('revoke', { ...block, ...bad }), 400, JSON.stringify(bad));
    assert.equal(await act('revoke', { ...block, uuid: 'e'.repeat(32) }), 404);
    assert.deepEqual(await act('revoke', block), {});
    assert.equal(await act('revoke', block), 409, 'twice');
    const { sanction } = await sync(request());
    assert.equal(sanction.reason, block.reason);
    assert.ok(Math.abs(sanction.until - Date.now() - 3600000) < 5000);
    assert.deepEqual(await sync(unsigned(ME)).then(r => [r.sanction.id, r.sanction.reason, r.sanction.until]), ['', '', sanction.until], 'who does not prove it learns nothing');
    assert.equal((await asks(OTHER)).sanction, null);

    const page = await get('/appeal?id=' + sanction.id);
    assert.ok((await page.text()).includes('Motivo \\u003cb>'));
    assert.match(page.headers.get('content-security-policy'), /script-src 'nonce-/);
    assert.equal((await get('/appeal?id=' + '0'.repeat(36))).status, 404);
    assert.equal(await act('deny', { id: sanction.id }), 409, 'there is no appeal yet');
    assert.deepEqual(await send('/appeal', { id: sanction.id, text: 'foi sem querer\n:(' }), {});
    assert.equal(await send('/appeal', { id: sanction.id, text: 'de novo' }), 409);
    assert.deepEqual(await act('deny', { id: sanction.id }), {});
    assert.ok((await sync(request())).sanction, 'denied: it stays');
    assert.deepEqual(await act('lift', { id: sanction.id }), {});
    assert.equal(await act('lift', { id: sanction.id }), 409);
    assert.equal((await sync(request())).sanction, null);
    const [kept] = (await data()).sanctions;
    assert.deepEqual([kept.staff, kept.liftedBy, kept.appeal], ['chefe', 'chefe', 'foi sem querer\n:(']);

    await act('revoke', { ...block, hours: 0 });
    assert.equal((await sync(request())).sanction.until, 0);
    db.exec('UPDATE sanctions SET until = 1');
    assert.equal((await sync(request())).sanction, null, 'its time is over');
});

test('Sync Discord of the client uses the same login', async () => {
    const code = 'ab'.repeat(32), at = 'https://w.test';
    const ask = async () => (await handle(new Request(at + '/link', { method: 'POST', headers: { 'content-length': '80' }, body: JSON.stringify({ code }) }), env, trusted)).json();
    assert.deepEqual(await ask(), {});
    assert.match(await (await handle(new Request(at + '/link?code=' + code), env, trusted)).text(), /link\/go\?code=abab/);
    assert.doesNotMatch(await (await handle(new Request(at + '/link?code=<script>'), env, trusted)).text(), /<script>/);
    const out = await handle(new Request(at + '/link/go?code=' + code), env, trusted);
    const state = new URL(out.headers.get('location')).searchParams.get('state');
    const real = globalThis.fetch;
    globalThis.fetch = async url => Response.json(url.endsWith('/token') ? { access_token: 't' } : { id: '42', username: 'ana', avatar: 'f00' });
    try {
        const stolen = await handle(new Request(at + '/staff/callback?code=c&state=' + state), env, trusted);
        assert.equal(stolen.headers.get('location'), '/link?erro=1'); // without the cookie of that browser
        assert.deepEqual(await ask(), {});
        const back = await handle(new Request(at + '/staff/callback?code=c&state=' + state, { headers: { cookie: '__Host-state=' + state } }), env, trusted);
        assert.equal(back.headers.get('location'), '/link?ok=1');
    } finally {
        globalThis.fetch = real;
    }
    assert.deepEqual(await ask(), { id: '42', name: 'ana', avatar: 'f00' });
    assert.deepEqual(await ask(), {}); // once only
});

test('the hub hears of changes, not of every sign of life', async () => {
    const told = [];
    env.HUB = { idFromName: n => n, get: () => ({ fetch: async (url, o) => told.push(o.body) }) };
    try {
        const id = 'c'.repeat(32);
        const say = look => handle(new Request('https://w.test/sync', { method: 'POST', headers: { 'content-length': '500' },
            body: JSON.stringify({ uuid: id, look: JSON.stringify(look) }) }), env, trusted);
        const still = { name: 'x', discord: null, discordName: null, look: null, dress: null, friends: [], ask: [] };
        await say(still);
        await say(still);
        assert.deepEqual(told, [id]);
        await say({ ...still, friends: ['d'.repeat(32)] });
        await say({ bye: true });
        assert.deepEqual(told, [id, id, id]);
    } finally {
        delete env.HUB;
    }
});

test('a socket only hears of those it watches', async () => {
    const got = [];
    let kept;
    const socket = { serializeAttachment: v => kept = v, deserializeAttachment: () => kept, send: m => got.push(m) };
    const hub = new Hub({ getWebSockets: () => [socket] });
    const post = id => hub.fetch(new Request('https://hub/notify', { method: 'POST', body: id }));
    hub.webSocketMessage(socket, 'not json');
    hub.webSocketMessage(socket, JSON.stringify(['a'.repeat(32)]));
    hub.webSocketMessage(socket, JSON.stringify(['<script>']));
    await post('a'.repeat(32));
    await post('b'.repeat(32));
    assert.deepEqual(got, ['a'.repeat(32)]);
});

test('nobody is kept for long', async () => {
    await sync(request());
    await forget(env);
    assert.ok(db.prepare('SELECT 1 FROM players').get());
    await forget(env, Date.now() + 8 * DAY);
    assert.equal(db.prepare('SELECT 1 FROM players').get(), undefined);
    assert.equal(db.prepare('SELECT 1 FROM sessions').get(), undefined);
});

// written by the gradle task "check": the Java side signs, this side verifies
const java = new URL('../build/cosmetics-request.json', import.meta.url);
test('the request of the client', { skip: !existsSync(java) }, async () => {
    const { request, mojang } = JSON.parse(readFileSync(java, 'utf8'));
    assert.deepEqual(await sync(request, [mojang]), { looks: {}, staff: false, sanction: null });
    const { each, ...old } = LOOK; // a client from before "each"
    assert.deepEqual((await asks(OTHER, { ask: [JSON.parse(request).uuid] })).looks[JSON.parse(request).uuid].look, old);
});

test('the injector gets the newest file of the release', async () => {
    const { download } = await import('./download.js');
    const seen = [];
    const github = async (address, options = {}) => {
        seen.push([address, options.headers?.authorization]);
        if (address.endsWith('/releases/tags/dll')) return Response.json({ assets: [{ name: 'pitufos.dll', id: 77 }] });
        if (address.endsWith('/assets/77')) return new Response(null, { status: 302, headers: { location: 'https://objects.example/x' } });
        return new Response('DLL');
    };
    const ask = (path, e = { GITHUB_TOKEN: 't', REPO: 'o/r', RELEASE_TAG: 'dll' }) => download(new Request('https://w' + path), new URL('https://w' + path), e, github);
    assert.equal(await (await ask('/download/pitufos.dll/version')).text(), '77');
    assert.equal(await (await ask('/download/pitufos.dll')).text(), 'DLL');
    assert.equal(seen.at(-1)[1], undefined); // the token stays with GitHub
    assert.equal((await ask('/download/secret.txt')).status, 404);
    assert.equal((await ask('/download/injector.exe')).status, 404);
    assert.equal((await ask('/download/pitufos.dll', {})).status, 503);
    assert.equal(await ask('/staff'), null);
});

test('configs are shared with everyone and belong to who published them', async () => {
    const ask = (said, options) => send('/configs', request(JSON.stringify(said), options));
    const list = (extra, options) => ask({ do: 'list', game: '26.2', search: '', page: 0, ...extra }, options);
    const mine = { do: 'publish', game: '26.2', author: 'Steve', name: 'Crystal PvP', about: '', tags: 'Crystal, Legit', data: { modules: { Zoom: { enabled: true } } } };
    assert.deepEqual(await ask(mine), {});
    const { configs: [first], more } = await list();
    assert.deepEqual({ ...first, id: 0, changed: 0 }, { id: 0, author: 'Steve', name: 'Crystal PvP', about: '', tags: 'Crystal, Legit', downloads: 0, changed: 0, mine: true });
    assert.equal(more, false);
    assert.equal((await list({}, { uuid: OTHER })).configs[0].mine, false);
    assert.equal((await list({ game: '1.8.9' })).configs.length, 0);
    assert.equal((await list({ search: 'LEGIT' })).configs.length, 1);
    assert.equal((await list({ search: '%' })).configs.length, 0);
    assert.deepEqual(await send('/configs', { uuid: OTHER, look: JSON.stringify({ do: 'get', id: first.id }) }), { name: 'Crystal PvP', about: '', tags: 'Crystal, Legit', data: mine.data });

    await ask({ ...mine, name: 'crystal pvp', about: 'New' });
    const again = (await list()).configs;
    assert.deepEqual([again.length, again[0].id, again[0].downloads, again[0].about], [1, first.id, 1, 'New'], 'the next version of the same one');
    assert.equal(await ask({ do: 'delete', id: first.id }, { uuid: OTHER }), 404, 'of someone else');
    assert.equal(await send('/configs', { uuid: ME, look: JSON.stringify(mine) }), 403, 'without a signature');
    for (const broken of [{ name: 'ab' }, { name: '../x' }, { author: 'a b' }, { about: '\u00a7cRed' }, { about: 'x'.repeat(51) }, { data: null }, { data: { modules: 'x'.repeat(130000) } }, { do: 'drop' }])
        assert.equal(await ask({ ...mine, ...broken }), 400, JSON.stringify(broken).slice(0, 60));
    for (let i = 1; i < 10; i++) assert.deepEqual(await ask({ ...mine, name: 'Config ' + i }), {});
    assert.equal(await ask({ ...mine, name: 'Config 10' }), 409);
    assert.deepEqual(await ask({ ...mine, name: 'Config 9' }), {}, 'an old one still changes');

    db.prepare('INSERT INTO sanctions (id, uuid, signed, name, reason, until, at, staff, staff_name) VALUES (?, ?, 1, ?, ?, 0, 0, ?, ?)').run('blocked', ME, 'Steve', 'r', STAFF, 'boss');
    assert.equal((await list()).configs.length, 0, 'blocked');
    assert.equal(await ask(mine), 403);
    db.prepare("DELETE FROM sanctions WHERE id = 'blocked'").run();
    assert.deepEqual(await ask({ do: 'delete', id: first.id }), {});
    assert.equal((await list()).configs.length, 9);
});
