/**
 * What the players of the client wear.
 *   GET /looks?ids=<uuid>,<uuid>   {"<uuid>": {worn, colors, size, wingSpeed, hideCape}}, only those who share something
 *   PUT /look                      {"name", worn, colors, size, wingSpeed, hideCape}; all "None" deletes it
 * Before a PUT the client joins the "server" {@link serverId} at Mojang, as it does for a real one, and Mojang tells us
 * here who that was: no token reaches this server. The id is made from the body, so a join is good for that look only,
 * and a Minecraft server cannot pass on a join it has seen.
 */
const MAX_BODY = 1024, MAX_IDS = 100;
const UUID = /^[0-9a-f]{32}$/, NAME = /^\w{1,16}$/, MODEL = /^[\w' -]{1,32}$/, COLOR = /^#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?$/;

const fail = (status, error) => Response.json({ error }, { status });

export async function serverId(body) {
    const hash = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(body)));
    return 'pitufos-' + [...hash.slice(0, 16)].map(b => b.toString(16).padStart(2, '0')).join('');
}

/** The known fields only, or null when one is wrong. The three slots are Hat, Face, Back. */
function clean(o) {
    const three = (list, pattern) => Array.isArray(list) && list.length === 3 && list.every(s => typeof s === 'string' && pattern.test(s));
    const within = (n, min, max) => Number.isInteger(n) && n >= min && n <= max;
    if (!three(o.worn, MODEL) || o.colors !== null && !three(o.colors, COLOR)) return null;
    if (!within(o.size, 50, 150) || !within(o.wingSpeed, 0, 300) || typeof o.hideCape !== 'boolean') return null;
    return { worn: o.worn, colors: o.colors, size: o.size, wingSpeed: o.wingSpeed, hideCape: o.hideCape };
}

async function put(request, env) {
    if (!(parseInt(request.headers.get('content-length')) <= MAX_BODY)) return fail(413, 'too long');
    const body = await request.text();
    let sent;
    try { sent = JSON.parse(body); } catch { return fail(400, 'no JSON'); }
    const look = sent && clean(sent);
    if (!look || typeof sent.name !== 'string' || !NAME.test(sent.name)) return fail(400, 'bad look');

    let answer;
    try {
        answer = await fetch(`https://sessionserver.mojang.com/session/minecraft/hasJoined?username=${sent.name}&serverId=${await serverId(body)}`);
    } catch { return fail(502, 'Mojang does not answer'); }
    if (answer.status === 204) return fail(403, 'not joined');
    const uuid = answer.ok && (await answer.json().catch(() => null))?.id;
    if (!uuid || !UUID.test(uuid)) return fail(502, 'Mojang answered ' + answer.status);

    if (look.worn.every(s => s === 'None')) await env.DB.prepare('DELETE FROM looks WHERE uuid = ?').bind(uuid).run();
    else await env.DB.prepare('INSERT OR REPLACE INTO looks VALUES (?, ?)').bind(uuid, JSON.stringify(look)).run();
    return new Response(null, { status: 204 });
}

async function get(url, env) {
    const ids = [...new Set((url.searchParams.get('ids') ?? '').split(','))];
    if (ids.length > MAX_IDS || !ids.every(id => UUID.test(id))) return fail(400, 'bad ids');
    const { results } = await env.DB.prepare(`SELECT uuid, look FROM looks WHERE uuid IN (${ids.map(() => '?')})`).bind(...ids).all();
    return Response.json(Object.fromEntries(results.map(r => [r.uuid, JSON.parse(r.look)])));
}

export default {
    async fetch(request, env) {
        const url = new URL(request.url), route = request.method + ' ' + url.pathname;
        if (route === 'GET /looks') return get(url, env);
        if (route === 'PUT /look') return put(request, env);
        return fail(404, 'not found');
    },
};
