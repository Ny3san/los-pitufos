/**
 * Configs that players share with everyone. POST /configs takes the same body as /sync (see worker.js); the signed text is
 *   {do: 'list', game, search, page}                               {configs: [...], more}, 20 at a time, most downloads first
 *   {do: 'get', id}                                                {name, about, tags, data}
 *   {do: 'publish', game, author, name, about, tags, data}         a new one, or the next version of your own with that name
 *   {do: 'delete', id}                                             only your own
 * Only an account of Mojang publishes and deletes; whom the staff blocks disappears from the list. "data" is what the
 * client would write into its file. It never holds texts (webhooks, names, commands): the client leaves them out, and
 * leaves them out again when it takes one in, since nobody can trust what stands here.
 */
import { fail, parse, plainText } from './shared.js';

export const MAX_CONFIG = 300_000;
/** Of one player, and the longest config. One with every module of 26.2 has 45 000 signs. */
const MINE = 10, LONGEST = 120_000, PAGE = 20;
const GAME = /^[\w.]{1,10}$/, ID = /^[0-9a-f-]{36}$/, NAME = /^[a-z0-9][a-z0-9 _.-]{2,19}$/i, AUTHOR = /^\w{1,16}$/;
const BLOCKED = 'SELECT uuid FROM sanctions WHERE lifted IS NULL AND (until = 0 OR until > ?)';
const within = (text, most) => text === '' || plainText(text, most);

export async function configs({ uuid, signed, said }, env) {
    const db = env.DB, now = Date.now();
    if (said.do === 'list') {
        if (!GAME.test(said.game) || typeof said.search !== 'string' || said.search.length > 48 || !Number.isInteger(said.page) || said.page < 0 || said.page > 500) return fail(400, 'bad text');
        const { results } = await db.prepare(`SELECT id, author, name, about, tags, downloads, changed, uuid = ? AS mine FROM configs
            WHERE game = ? AND instr(lower(name || char(10) || author || char(10) || about || char(10) || tags), lower(?)) > 0 AND uuid NOT IN (${BLOCKED})
            ORDER BY downloads DESC, changed DESC, id LIMIT ? OFFSET ?`).bind(uuid, said.game, said.search.trim(), now, PAGE + 1, said.page * PAGE).all();
        return Response.json({ configs: results.slice(0, PAGE).map(c => ({ ...c, mine: c.mine === 1 })), more: results.length > PAGE });
    }
    if (said.do === 'get') {
        // shortcut: everyone can count one up as often as they like, count once per player when someone does
        const found = typeof said.id === 'string' && ID.test(said.id) && await db.prepare(`UPDATE configs SET downloads = downloads + 1
            WHERE id = ? AND uuid NOT IN (${BLOCKED}) RETURNING name, about, tags, data`).bind(said.id, now).first();
        return found ? Response.json({ ...found, data: parse(found.data) }) : fail(404, 'no such config');
    }
    if (!signed) return fail(403, 'not signed by this player');
    if (said.do === 'delete') {
        const { meta } = await db.prepare('DELETE FROM configs WHERE id = ? AND uuid = ?').bind(String(said.id), uuid).run();
        return meta.changes ? Response.json({}) : fail(404, 'no such config');
    }
    const { game, author, name, about, tags, data } = said, text = JSON.stringify(data) ?? '';
    if (said.do !== 'publish' || !GAME.test(game) || !AUTHOR.test(author) || !NAME.test(name) || !within(about, 50) || !within(tags, 60)
        || typeof data?.modules !== 'object' || text.length > LONGEST) return fail(400, 'bad text');
    if (await db.prepare(`${BLOCKED} AND uuid = ?`).bind(now, uuid).first()) return fail(403, 'blocked');
    const { meta } = await db.prepare(`INSERT INTO configs SELECT ?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, 0, ?9
        WHERE (SELECT COUNT(*) FROM configs WHERE uuid = ?2 AND NOT (game = ?4 AND name = ?5 COLLATE NOCASE)) < ${MINE}
        ON CONFLICT (uuid, game, name) DO UPDATE SET author = excluded.author, name = excluded.name, about = excluded.about, tags = excluded.tags, data = excluded.data, changed = excluded.changed`)
        .bind(crypto.randomUUID(), uuid, author, game, name, about, tags, text, now).run();
    return meta.changes ? Response.json({}) : fail(409, 'too many');
}
