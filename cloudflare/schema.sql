-- Safe to run again. The table "looks" of the first version is no longer used.

-- Who has the client open. signed: 1 when the player proved the account, 0 for an account Mojang does not know.
CREATE TABLE IF NOT EXISTS players (
    uuid TEXT NOT NULL, signed INTEGER NOT NULL, name TEXT NOT NULL, discord TEXT, discord_name TEXT,
    look TEXT, dress TEXT, friends TEXT NOT NULL, since INTEGER NOT NULL, seen INTEGER NOT NULL,
    PRIMARY KEY (uuid, signed)) WITHOUT ROWID;

-- A login of the client that waits to be picked up. code: the SHA-256 of the client's code.
CREATE TABLE IF NOT EXISTS links (code TEXT PRIMARY KEY, discord TEXT NOT NULL, name TEXT NOT NULL, avatar TEXT, until INTEGER NOT NULL) WITHOUT ROWID;

-- The administrative list: only these Discord accounts open the staff panel.
CREATE TABLE IF NOT EXISTS staff (discord TEXT PRIMARY KEY, note TEXT NOT NULL) WITHOUT ROWID;

-- until: 0 for good. Nothing is ever deleted here, so it is also the record of who did what.
CREATE TABLE IF NOT EXISTS sanctions (
    id TEXT PRIMARY KEY, uuid TEXT NOT NULL, signed INTEGER NOT NULL, name TEXT NOT NULL, reason TEXT NOT NULL,
    until INTEGER NOT NULL, at INTEGER NOT NULL, staff TEXT NOT NULL, staff_name TEXT NOT NULL,
    lifted INTEGER, lifted_name TEXT, appeal TEXT, denied INTEGER, denied_name TEXT) WITHOUT ROWID;
CREATE INDEX IF NOT EXISTS sanctions_uuid ON sanctions (uuid);

-- token: the SHA-256 of the cookie.
CREATE TABLE IF NOT EXISTS sessions (token TEXT PRIMARY KEY, discord TEXT NOT NULL, name TEXT NOT NULL, until INTEGER NOT NULL) WITHOUT ROWID;

-- Configs that players share with everyone, see configs.js.
CREATE TABLE IF NOT EXISTS configs (
    id TEXT PRIMARY KEY, uuid TEXT NOT NULL, author TEXT NOT NULL, game TEXT NOT NULL, name TEXT NOT NULL COLLATE NOCASE,
    about TEXT NOT NULL, tags TEXT NOT NULL, data TEXT NOT NULL, downloads INTEGER NOT NULL, changed INTEGER NOT NULL,
    UNIQUE (uuid, game, name));
CREATE INDEX IF NOT EXISTS configs_list ON configs (game, downloads DESC, changed DESC);
