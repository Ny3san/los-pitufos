import { fail } from './shared.js';

/**
 * The newest build for the injector, from the GitHub release RELEASE_TAG of REPO:
 *   GET /download/<file>/version   the id of the file there (a new upload gets a new id)
 *   GET /download/<file>           the file
 * The repository is private, so the Worker asks GitHub with a read-only token: npx wrangler secret put GITHUB_TOKEN.
 */
const FILES = new Set(['pitufos.dll', 'injector.exe', 'pitufos-linux']);

// shortcut: one GitHub call per injector start, no cache; the token allows 5000 an hour, add the Cache API past that
export async function download(request, url, env, get = fetch) {
    const [, word, name, version] = url.pathname.split('/');
    if (word !== 'download' || request.method !== 'GET') return null;
    if (!FILES.has(name) || (version !== undefined && version !== 'version')) return fail(404, 'not found');
    if (!env.GITHUB_TOKEN) return fail(503, 'no token');
    const headers = { authorization: `Bearer ${env.GITHUB_TOKEN}`, 'user-agent': 'pitufos-worker', 'x-github-api-version': '2022-11-28' };
    const api = `https://api.github.com/repos/${env.REPO}/releases`;
    const release = await get(`${api}/tags/${env.RELEASE_TAG}`, { headers });
    if (!release.ok) return fail(502, 'no release');
    const asset = (await release.json()).assets?.find(a => a.name === name);
    if (!asset) return fail(404, 'not in the release');
    if (version) return new Response(String(asset.id), { headers: { 'content-type': 'text/plain', 'cache-control': 'no-store' } });
    // GitHub answers with a signed address elsewhere, which refuses the token
    const moved = await get(`${api}/assets/${asset.id}`, { headers: { ...headers, accept: 'application/octet-stream' }, redirect: 'manual' });
    const file = moved.status >= 300 && moved.status < 400 ? await get(moved.headers.get('location')) : moved;
    if (!file.ok) return fail(502, 'download failed');
    return new Response(file.body, { headers: { 'content-type': 'application/octet-stream', 'content-disposition': `attachment; filename="${name}"`, 'x-version': String(asset.id) } });
}
