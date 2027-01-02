import { MOJANG } from './mojang-keys.js';
import { download } from './download.js';
import { staff } from './staff.js';
import { notify, watch } from './hub.js';
import { MAX_CONFIG, configs } from './configs.js';
import { DAY, ONLINE, UUID, fail, parse, plainText } from './shared.js';

/**
 * Who has the client open, what they show each other, and who is blocked.
 *   POST /sync      {uuid, expires, key, keySignature, look, signature}, once a minute from every open client
 *   POST /configs   configs.js: the configs players share with everyone
 *   GET /watch      hub.js: says at once who changed
 *   /staff, /appeal the pages of staff.js
 *   /download       download.js: the newest DLL and injectors
 * "look" is the text the player signed: {name, discord, discordName, look, dress, friends, ask}, or {bye: true} when the
 * game closes. The answer: {looks: {"<uuid>": {look, dress}}, staff, sanction}. A player who stops asking is gone after
 * ONLINE: nobody sees the cosmetics of a closed game. "dress" (skin, role and name) only reaches the players in "friends".
 *
 * Mojang gives every account a certificate, the one the game signs its chat with: a public key with Mojang's signature
 * over the uuid, the end of its time and that key. Whoever signs the text with the key is that player. Nothing secret
 * reaches this server. (Asking Mojang who joined, as game servers do, fails: it answers Cloudflare with 403.)
 * An account Mojang does not know sends {uuid, look}. It shows nothing of itself, and the staff panel marks it.
 */
const MAX_BODY = 12_000, MOST = 100;
/** A client with others around asks every few seconds: what did not change is written this often only. */
const STILL = 50_000;
/** "[" for brackets, then styles and color of each letter. */
const ROLE_LOOK = /^\[?(?:[0-9a-f]{7}){0,20}$/;
const MODEL = /^[\w' -]{1,32}$/, COLOR = /^#[0-9a-fA-F]{6}$/, NAME = /^\w{1,16}$/, DISCORD = /^\d{1,20}$/, SKIN = /^[0-9a-f]{50,64}$/;

const bytes = base64 => Uint8Array.from(atob(base64), c => c.charCodeAt(0));

async function verified(key, hash, signature, data) {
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
    const by = await Promise.all(trusted.map(mojang => verified(bytes(mojang), 'SHA-1', bytes(keySignature), claim)));
    return by.includes(true) && verified(open, 'SHA-256', bytes(signature), new TextEncoder().encode('pitufos-cosmetics:' + look));
}

const within = (n, min, max) => Number.isInteger(n) && n >= min && n <= max;
const ids = list => Array.isArray(list) && list.length <= MOST && list.every(id => typeof id === 'string' && UUID.test(id));

/** The known fields only, null for nothing to show, undefined when one is wrong. The three slots are Hat, Face, Back; "each" has size, speed and color of those and of the Mini-Me. */
function cleanLook(o) {
    if (o === null) return null;
    if (typeof o !== 'object') return undefined;
    const three = (list, pattern) => Array.isArray(list) && list.length === 3 && list.every(s => typeof s === 'string' && pattern.test(s));
    if (!three(o.worn, MODEL) || o.colors !== null && !three(o.colors, COLOR)) return undefined;
    if (!within(o.size, 50, 150) || !within(o.wingSpeed, 0, 300) || typeof o.hideCape !== 'boolean') return undefined;
    const look = { worn: o.worn, colors: o.colors, size: o.size, wingSpeed: o.wingSpeed, hideCape: o.hideCape };
    if (o.each !== undefined) {
        const one = e => Array.isArray(e) && e.length === 3 && within(e[0], 50, 150) && within(e[1], 0, 300) && (e[2] === null || typeof e[2] === 'string' && COLOR.test(e[2]));
        if (!Array.isArray(o.each) || o.each.length !== 4 || !o.each.every(one)) return undefined;
        look.each = o.each;
    }
    if (Number.isInteger(o.pets) && o.pets >= 1 && o.pets <= 3) look.pets = o.pets;
    if (o.skull === true) look.skull = true;
    if (!look.pets && !look.skull && o.worn.every(s => s === 'None')) return null;
    return look;
}

/** Skin, role and name, as cleanLook. The skin is a texture of Mojang, never a link: a link would show its owner who looks. */
function cleanDress(o) {
    if (o === null) return null;
    if (typeof o !== 'object') return undefined;
    const { skin, slim, role, alias = null } = o;
    if (skin !== null && !(typeof skin === 'string' && SKIN.test(skin)) || typeof slim !== 'boolean') return undefined;
    if (role !== null && !(role && plainText(role.name, 20) && within(role.color, 0, 0xFFFFFF))) return undefined;
    if (role?.look !== undefined && !(typeof role.look === 'string' && ROLE_LOOK.test(role.look)) || alias !== null && !plainText(alias, 32)) return undefined;
    if (!skin && !role && !alias) return null;
    const dress = { skin, slim, role: role && { name: role.name, color: role.color } };
    if (role?.look) dress.role.look = role.look;
    if (alias) dress.alias = alias;
    return dress;
}

/** Who sends a body, and the text in it; or the answer to a broken one. */
async function opened(request, most, trusted) {
    if (!(parseInt(request.headers.get('content-length')) <= most)) return fail(413, 'too long');
    const sent = parse(await request.text());
    if (!sent || typeof sent.uuid !== 'string' || !UUID.test(sent.uuid) || typeof sent.look !== 'string') return fail(400, 'bad request');
    const signed = sent.signature === undefined ? 0 : 1;
    if (signed && !(['key', 'keySignature', 'signature'].every(k => typeof sent[k] === 'string') && Number.isSafeInteger(sent.expires))) return fail(400, 'bad request');
    const said = parse(sent.look);
    if (!said || typeof said !== 'object') return fail(400, 'bad text');
    if (signed && !await genuine(sent, trusted).catch(() => false)) return fail(403, 'not signed by this player');
    return { uuid: sent.uuid, signed, said };
}

async function sync({ uuid, signed, said }, env) {
    const bye = said.bye === true;
    const look = bye ? null : cleanLook(said.look), dress = bye ? null : cleanDress(said.dress);
    if (!bye && (typeof said.name !== 'string' || !NAME.test(said.name) || !ids(said.friends) || !ids(said.ask) || look === undefined || dress === undefined
        || said.discord !== null && !(typeof said.discord === 'string' && DISCORD.test(said.discord))
        || said.discordName !== null && !plainText(said.discordName, 40))) return fail(400, 'bad text');

    const now = Date.now(), db = env.DB;
    if (bye) {
        const { meta } = await db.prepare('DELETE FROM players WHERE uuid = ? AND signed = ?').bind(uuid, signed).run();
        if (meta.changes) await notify(env, uuid);
        return Response.json({});
    }
    const work = [
        db.prepare('SELECT look, dress, friends, seen FROM players WHERE uuid = ? AND signed = ?').bind(uuid, signed),
        db.prepare(`INSERT INTO players VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (uuid, signed) DO UPDATE SET
            since = CASE WHEN seen < ? THEN excluded.since ELSE since END, name = excluded.name, discord = excluded.discord,
            discord_name = excluded.discord_name, look = excluded.look, dress = excluded.dress, friends = excluded.friends, seen = excluded.seen
            WHERE seen < ? OR name IS NOT excluded.name OR discord IS NOT excluded.discord OR discord_name IS NOT excluded.discord_name
            OR look IS NOT excluded.look OR dress IS NOT excluded.dress OR friends IS NOT excluded.friends`)
            .bind(uuid, signed, said.name, said.discord, said.discord && said.discordName, signed && look ? JSON.stringify(look) : null,
                signed && dress ? JSON.stringify(dress) : null, JSON.stringify(said.friends), now, now, now - ONLINE, now - STILL),
        db.prepare('SELECT 1 FROM staff WHERE discord = ?').bind(said.discord ?? ''),
        db.prepare('SELECT id, signed, reason, until FROM sanctions WHERE uuid = ? AND lifted IS NULL AND (until = 0 OR until > ?) ORDER BY until = 0 DESC, until DESC LIMIT 1').bind(uuid, now)];
    if (said.ask.length) work.push(db.prepare(`SELECT uuid, look, dress, friends FROM players WHERE signed = 1 AND seen > ? AND (look IS NOT NULL OR dress IS NOT NULL)
        AND uuid IN (SELECT value FROM json_each(?))`).bind(now - ONLINE, JSON.stringify(said.ask)));
    const [[before], , onList, [blocked], near = []] = (await db.batch(work)).map(r => r.results);
    if (!before || before.seen <= now - ONLINE || before.look !== (signed && look ? JSON.stringify(look) : null)
        || before.dress !== (signed && dress ? JSON.stringify(dress) : null) || before.friends !== JSON.stringify(said.friends)) await notify(env, uuid);
    const looks = near.map(r => [r.uuid, { look: parse(r.look), dress: signed && JSON.parse(r.friends).includes(uuid) ? parse(r.dress) : null }]);
    // someone who only claims to be this player learns neither the reason nor the way to appeal
    const own = blocked && blocked.signed === signed;
    return Response.json({ looks: Object.fromEntries(looks), staff: onList.length > 0,
        sanction: blocked ? { id: own ? blocked.id : '', reason: own ? blocked.reason : '', until: blocked.until } : null });
}

/** @param trusted the keys that sign certificates; only the test has its own */
export async function handle(request, env, trusted = MOJANG) {
    const url = new URL(request.url);
    const answer = request.method === 'POST' && { '/sync': sync, '/configs': configs }[url.pathname];
    if (answer) {
        const body = await opened(request, answer === sync ? MAX_BODY : MAX_CONFIG, trusted);
        return body instanceof Response ? body : answer(body, env);
    }
    if (url.pathname === '/watch' && request.headers.get('upgrade') === 'websocket' && env.HUB) return watch(request, env);
    return await download(request, url, env) ?? await staff(request, url, env) ?? fail(404, 'not found');
}

/** Once a day: who has not opened the client for a day is forgotten, and old logins are too. */
export async function forget(env, now = Date.now()) {
    await env.DB.batch([env.DB.prepare('DELETE FROM players WHERE seen < ?').bind(now - DAY), env.DB.prepare('DELETE FROM sessions WHERE until < ?').bind(now),
        env.DB.prepare('DELETE FROM links WHERE until < ?').bind(now)]);
}

export { Hub } from './hub.js';
export default { fetch: (request, env) => handle(request, env), scheduled: (event, env) => forget(env) };
