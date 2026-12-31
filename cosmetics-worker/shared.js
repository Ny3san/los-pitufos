export const DAY = 86_400_000, UUID = /^[0-9a-f]{32}$/;
/** A client says once a minute that it is open; after this long without a word it is closed. */
export const ONLINE = 150_000;
export const fail = (status, error) => Response.json({ error }, { status });
export const parse = text => { try { return JSON.parse(text); } catch { return null; } };
/** Text of a player: nothing invisible, no colour codes. */
export const plainText = (s, most) => typeof s === 'string' && s.trim().length > 0 && s.length <= most && !/[\u00a7\p{Cc}\p{Cf}]/u.test(s);
