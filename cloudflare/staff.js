import { APPEAL, LINK, PANEL } from './pages.js';
import { notify } from './hub.js';
import { DAY, ONLINE, UUID, fail, parse, plainText } from './shared.js';

/**
 * The staff panel and the appeals. Discord's own login (OAuth2, authorization code) says who it is; the table "staff"
 * says who may in. Both are looked at again on every request, so someone taken from the table is out at once.
 *   GET  /staff                     the page; /staff/login and /staff/callback are the way in
 *   GET  /staff/data                {me, players, sanctions}
 *   POST /staff/revoke              {uuid, signed, reason, hours}   blocks every module; hours 0: for good
 *   POST /staff/lift, /staff/deny   {id}                            takes the block back, or turns the appeal down
 *   POST /staff/logout
 *   GET  /appeal?id=, POST /appeal  {id, text}                      only the blocked client knows the id
 *
 * "Sync Discord" of the client uses the same login, and the same redirect: the client makes a code, opens /link?code=
 * in the browser and asks POST /link {code} until the account is there. The answer is given out once.
 */
const DISCORD = 'https://discord.com', HOURS = [1, 24, 168, 720, 0], STAY = 7 * DAY, ID = /^[0-9a-f-]{36}$/;
const CODE = /^[0-9a-f]{64}$/, LINKING = 300_000;

const hash = async text => [...new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text)))].map(b => b.toString(16).padStart(2, '0')).join('');
const random = () => crypto.randomUUID() + crypto.randomUUID();
const cookie = (request, name) => (request.headers.get('cookie') ?? '').split('; ').find(c => c.startsWith(name + '='))?.slice(name.length + 1);
const set = (name, value, seconds) => `__Host-${name}=${value}; Path=/; Secure; HttpOnly; SameSite=Lax; Max-Age=${seconds}`;
const go = (to, ...cookies) => new Response(null, { status: 302, headers: [['location', to], ...cookies.map(c => ['set-cookie', c])] });

function page(html, status = 200) {
    const nonce = crypto.randomUUID();
    return new Response(html.replaceAll('NONCE', nonce), { status, headers: {
        'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store', 'referrer-policy': 'same-origin', 'x-content-type-options': 'nosniff',
        'content-security-policy': `default-src 'none'; img-src https://mc-heads.net; style-src 'nonce-${nonce}'; script-src 'nonce-${nonce}'; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'` } });
}

/** Null: not logged in, or no longer on the list. */
async function who(request, env) {
    const token = cookie(request, '__Host-staff');
    return token ? env.DB.prepare('SELECT s.token, s.discord, s.name FROM sessions s JOIN staff t ON t.discord = s.discord WHERE s.token = ? AND s.until > ?').bind(await hash(token), Date.now()).first() : null;
}

function login(url, env, state = random()) {
    if (!env.DISCORD_SECRET) return fail(503, 'O login ainda não foi configurado (DISCORD_SECRET).');
    return go(DISCORD + '/oauth2/authorize?' + new URLSearchParams({ client_id: env.DISCORD_ID, response_type: 'code', scope: 'identify', redirect_uri: url.origin + '/staff/callback', state }), set('state', state, 600));
}

async function callback(request, url, env) {
    const code = url.searchParams.get('code'), state = url.searchParams.get('state'), clear = set('state', '', 0);
    // a login of the client carries its code in the state
    const link = state?.startsWith('link.') ? state.split('.')[1] : null, back = link ? '/link?erro=1' : '/staff?erro=';
    const failed = why => go(link ? back : back + why, clear);
    if (!code || !state || state !== cookie(request, '__Host-state')) return failed('login');
    const headers = { 'user-agent': 'DiscordBot (' + url.origin + ', 1)' };
    const given = await fetch(DISCORD + '/api/v10/oauth2/token', { method: 'POST', headers, body: new URLSearchParams({
        grant_type: 'authorization_code', code, redirect_uri: url.origin + '/staff/callback', client_id: env.DISCORD_ID, client_secret: env.DISCORD_SECRET }) });
    if (!given.ok) { console.error('Discord token', given.status, await given.text()); return failed('discord'); }
    const { access_token } = await given.json();
    const answer = await fetch(DISCORD + '/api/v10/users/@me', { headers: { ...headers, authorization: 'Bearer ' + access_token } });
    if (!answer.ok) { console.error('Discord user', answer.status); return failed('discord'); }
    const user = await answer.json();
    if (link) {
        if (!CODE.test(link)) return failed('login');
        await env.DB.prepare('INSERT OR REPLACE INTO links VALUES (?, ?, ?, ?, ?)')
            .bind(await hash(link), user.id, String(user.username), user.avatar ?? null, Date.now() + LINKING).run();
        return go('/link?ok=1', clear);
    }
    if (!await env.DB.prepare('SELECT 1 FROM staff WHERE discord = ?').bind(user.id).first()) return go('/staff?erro=lista', clear);
    const token = random();
    await env.DB.prepare('INSERT INTO sessions VALUES (?, ?, ?, ?)').bind(await hash(token), user.id, String(user.username), Date.now() + STAY).run();
    return go('/staff', set('staff', token, STAY / 1000), clear);
}

async function data(me, env) {
    const now = Date.now();
    const [players, sanctions] = (await env.DB.batch([
        env.DB.prepare('SELECT uuid, signed, name, discord, discord_name AS discordName, since FROM players WHERE seen > ? ORDER BY since LIMIT 500').bind(now - ONLINE),
        env.DB.prepare(`SELECT id, uuid, signed, name, reason, until, at, staff_name AS staff, lifted, lifted_name AS liftedBy, appeal, denied, denied_name AS deniedBy
            FROM sanctions ORDER BY lifted IS NULL AND (until = 0 OR until > ?) DESC, at DESC LIMIT 500`).bind(now)])).map(r => r.results);
    return Response.json({ me: me.name, now, players, sanctions }, { headers: { 'cache-control': 'no-store' } });
}

async function revoke({ uuid, signed, reason, hours }, me, env) {
    if (typeof uuid !== 'string' || !UUID.test(uuid) || signed !== 0 && signed !== 1 || !HOURS.includes(hours)) return fail(400, 'Pedido inválido.');
    if (!plainText(reason, 200)) return fail(400, 'Escreva um motivo de até 200 letras.');
    const player = await env.DB.prepare('SELECT name FROM players WHERE uuid = ? AND signed = ?').bind(uuid, signed).first();
    if (!player) return fail(404, 'Esse jogador não está mais com o client aberto.');
    const now = Date.now();
    // one block at a time: of two staff members who press at once, the second is told
    const { meta } = await env.DB.prepare(`INSERT INTO sanctions (id, uuid, signed, name, reason, until, at, staff, staff_name)
        SELECT ?, ?, ?, ?, ?, ?, ?, ?, ? WHERE NOT EXISTS (SELECT 1 FROM sanctions WHERE uuid = ? AND signed = ? AND lifted IS NULL AND (until = 0 OR until > ?))`)
        .bind(crypto.randomUUID(), uuid, signed, player.name, reason.trim(), hours && now + hours * 3_600_000, now, me.discord, me.name, uuid, signed, now).run();
    if (!meta.changes) return fail(409, 'Esse jogador já está bloqueado.');
    await notify(env, uuid);
    return Response.json({});
}

async function change(sql, id, me, env) {
    if (typeof id !== 'string' || !ID.test(id)) return fail(400, 'Pedido inválido.');
    const changed = await env.DB.prepare(sql + ' RETURNING uuid').bind(Date.now(), me.name, id).first();
    if (!changed) return fail(409, 'Alguém já mudou isso. Atualize a página.');
    await notify(env, changed.uuid);
    return Response.json({});
}

async function appeal({ id, text }, env) {
    if (typeof id !== 'string' || !ID.test(id)) return fail(404, 'Bloqueio não encontrado.');
    // line breaks are fine here
    if (typeof text !== 'string' || !plainText(text.replace(/[\r\n]+/g, ' '), 1000)) return fail(400, 'Escreva até 1000 letras.');
    const { meta } = await env.DB.prepare('UPDATE sanctions SET appeal = ? WHERE id = ? AND appeal IS NULL AND lifted IS NULL').bind(text.trim(), id).run();
    return meta.changes ? Response.json({}) : fail(409, 'Já existe um recurso para esse bloqueio, ou ele já acabou.');
}

async function appealPage(url, env) {
    const id = url.searchParams.get('id') ?? '';
    const found = ID.test(id) ? await env.DB.prepare('SELECT name, reason, until, lifted, appeal, denied FROM sanctions WHERE id = ?').bind(id).first() : null;
    // "<" would end the script
    return page(APPEAL.replace('DATA', () => JSON.stringify(found && { ...found, id }).replaceAll('<', '\\u003c')), found ? 200 : 404);
}

/** The client asks whether its login in the browser is done. */
async function linked(request, env) {
    if (!(parseInt(request.headers.get('content-length')) <= 200)) return fail(413, 'too long');
    const code = parse(await request.text())?.code;
    if (typeof code !== 'string' || !CODE.test(code)) return fail(400, 'bad request');
    const found = await env.DB.prepare('DELETE FROM links WHERE code = ? AND until > ? RETURNING discord AS id, name, avatar').bind(await hash(code), Date.now()).first();
    return Response.json(found ?? {});
}

function linkPage(url) {
    const code = url.searchParams.get('code') ?? '';
    const [text, button] = url.searchParams.has('ok') ? ['Conta conectada. Pode voltar ao jogo.', '']
        : url.searchParams.has('erro') || !CODE.test(code) ? ['Não deu certo. Clique em Sync Discord no jogo de novo.', '']
        : ['Conectar sua conta do Discord ao Los Pitufos? Só continue se você acabou de clicar em Sync Discord no seu jogo.',
            `<a href="/link/go?code=${code}">Continuar com Discord</a>`];
    return page(LINK.replace('TEXT', text).replace('BUTTON', button));
}

/** Undefined: not one of these pages. */
export async function staff(request, url, env) {
    const route = request.method + ' ' + url.pathname;
    if (route === 'GET /staff') return page(PANEL);
    if (route === 'GET /staff/login') return login(url, env);
    if (route === 'GET /staff/callback') return callback(request, url, env);
    if (route === 'GET /appeal') return appealPage(url, env);
    if (route === 'GET /link') return linkPage(url);
    if (route === 'POST /link') return linked(request, env);
    if (route === 'GET /link/go') {
        const code = url.searchParams.get('code') ?? '';
        return CODE.test(code) ? login(url, env, `link.${code}.${random()}`) : go('/link?erro=1');
    }
    if (route === 'GET /staff/data') { const me = await who(request, env); return me ? data(me, env) : fail(401, 'login'); }
    if (request.method !== 'POST' || !['/appeal', '/staff/revoke', '/staff/lift', '/staff/deny', '/staff/logout'].includes(url.pathname)) return undefined;

    if (request.headers.get('origin') !== url.origin) return fail(403, 'outra página');
    if (!(parseInt(request.headers.get('content-length')) <= 8000)) return fail(413, 'Texto longo demais.');
    const sent = parse(await request.text());
    if (!sent || typeof sent !== 'object') return fail(400, 'Pedido inválido.');
    if (url.pathname === '/appeal') return appeal(sent, env);
    const me = await who(request, env);
    if (!me) return fail(401, 'login');
    switch (url.pathname) {
        case '/staff/revoke': return revoke(sent, me, env);
        case '/staff/lift': return change('UPDATE sanctions SET lifted = ?, lifted_name = ? WHERE id = ? AND lifted IS NULL', sent.id, me, env);
        case '/staff/deny': return change('UPDATE sanctions SET denied = ?, denied_name = ? WHERE id = ? AND appeal IS NOT NULL AND denied IS NULL AND lifted IS NULL', sent.id, me, env);
    }
    await env.DB.prepare('DELETE FROM sessions WHERE token = ?').bind(me.token).run();
    return Response.json({});
}
