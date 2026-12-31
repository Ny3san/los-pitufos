/**
 * Tells open clients at once that someone changed, so that they ask again: it carries uuids and nothing else, what
 * they show still only comes from POST /sync. One Durable Object for everybody, asleep while nothing happens.
 *   GET /watch   a WebSocket; the client sends the uuids it cares about, and gets back the one that changed
 */
import { UUID, parse } from './shared.js';

/** What a socket keeps through a sleep is limited to 2048 bytes. */
const MOST = 50;
const hub = env => env.HUB.get(env.HUB.idFromName('all'));

export const watch = (request, env) => hub(env).fetch(request);

/** A lost notice only means the others see it with their next question. */
export async function notify(env, uuid) {
    try {
        if (env.HUB) await hub(env).fetch('https://hub/notify', { method: 'POST', body: uuid });
    } catch (e) {
        console.error('notify', e);
    }
}

export class Hub {
    constructor(ctx) { this.ctx = ctx; }

    async fetch(request) {
        if (request.method === 'POST') {
            const uuid = await request.text();
            for (const socket of this.ctx.getWebSockets()) if (socket.deserializeAttachment()?.includes(uuid)) socket.send(uuid);
            return new Response();
        }
        const [theirs, ours] = Object.values(new WebSocketPair());
        this.ctx.acceptWebSocket(ours);
        return new Response(null, { status: 101, webSocket: theirs });
    }

    webSocketMessage(socket, text) {
        const ids = typeof text === 'string' && text.length <= 2000 ? parse(text) : null;
        if (Array.isArray(ids) && ids.length <= MOST && ids.every(id => typeof id === 'string' && UUID.test(id))) socket.serializeAttachment(ids);
    }

    webSocketClose(socket) {
        try { socket.close(); } catch { /* already closed */ }
    }
}
