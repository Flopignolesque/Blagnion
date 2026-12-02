-- Comptes : pseudo + empreinte du jeton, rien d'autre (aucun identifiant de la fac).
CREATE TABLE users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  pseudo TEXT NOT NULL UNIQUE COLLATE NOCASE,
  token_hash TEXT NOT NULL UNIQUE,
  allow_bets INTEGER NOT NULL DEFAULT 1,
  balance INTEGER NOT NULL DEFAULT 30 CHECK (balance >= 0),
  last_daily TEXT,
  created INTEGER NOT NULL
);

CREATE TABLE groups (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL,
  code TEXT NOT NULL UNIQUE,
  created_by INTEGER NOT NULL,
  created INTEGER NOT NULL
);

CREATE TABLE members (
  group_id INTEGER NOT NULL,
  user_id INTEGER NOT NULL,
  joined INTEGER NOT NULL,
  PRIMARY KEY (group_id, user_id)
);
CREATE INDEX members_user ON members(user_id);

CREATE TABLE create_log (user_id INTEGER NOT NULL, ts INTEGER NOT NULL);
CREATE INDEX create_log_user ON create_log(user_id, ts);

CREATE TABLE bets (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  group_id INTEGER NOT NULL,
  creator_id INTEGER NOT NULL,
  kind TEXT NOT NULL,            -- note | promo | libre
  question TEXT NOT NULL,
  eval_id TEXT,
  module_code TEXT,
  stat TEXT,                     -- promo : moy | min | max
  target_id INTEGER,             -- note : membre visé
  tolerance REAL,
  choices TEXT,                  -- libre : JSON
  status TEXT NOT NULL DEFAULT 'open',  -- open | resolved | cancelled
  result TEXT,
  closes_at INTEGER NOT NULL,
  created INTEGER NOT NULL
);
CREATE INDEX bets_group ON bets(group_id, status);

CREATE TABLE wagers (
  bet_id INTEGER NOT NULL,
  user_id INTEGER NOT NULL,
  prediction TEXT NOT NULL,
  stake INTEGER NOT NULL,
  odds REAL NOT NULL,
  payout INTEGER,
  created INTEGER NOT NULL,
  PRIMARY KEY (bet_id, user_id)
);

CREATE TABLE reports (
  bet_id INTEGER NOT NULL,
  user_id INTEGER NOT NULL,
  value TEXT NOT NULL,
  created INTEGER NOT NULL,
  PRIMARY KEY (bet_id, user_id)
);

CREATE TABLE events (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL,
  type TEXT NOT NULL,
  payload TEXT NOT NULL,
  created INTEGER NOT NULL
);
CREATE INDEX events_user ON events(user_id, id);

CREATE TABLE owned_shop (
  user_id INTEGER NOT NULL,
  theme_id TEXT NOT NULL,
  PRIMARY KEY (user_id, theme_id)
);

CREATE TABLE trades (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  from_id INTEGER NOT NULL,
  to_id INTEGER NOT NULL,
  give_coins INTEGER NOT NULL DEFAULT 0,
  give_themes TEXT NOT NULL DEFAULT '[]',
  want_coins INTEGER NOT NULL DEFAULT 0,
  want_themes TEXT NOT NULL DEFAULT '[]',
  status TEXT NOT NULL DEFAULT 'pending',  -- pending | accepted | declined | cancelled
  created INTEGER NOT NULL
);
CREATE INDEX trades_to ON trades(to_id, status);
CREATE INDEX trades_from ON trades(from_id, status);

-- Blackjack solo : une partie en cours max par joueur.
CREATE TABLE bj_games (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL,
  state TEXT NOT NULL,
  status TEXT NOT NULL,          -- playing | done
  created INTEGER NOT NULL
);
CREATE INDEX bj_games_user ON bj_games(user_id, status);

-- Tables de blackjack multijoueur (verrou optimiste via version).
CREATE TABLE bj_tables (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  group_id INTEGER NOT NULL,
  host_id INTEGER NOT NULL,
  state TEXT NOT NULL,
  version INTEGER NOT NULL DEFAULT 0,
  status TEXT NOT NULL DEFAULT 'open',
  updated INTEGER NOT NULL
);
CREATE INDEX bj_tables_group ON bj_tables(group_id, status);

-- Classement : instantané quotidien, uniquement pseudo + solde.
CREATE TABLE leaderboard (day TEXT NOT NULL, pseudo TEXT NOT NULL, balance INTEGER NOT NULL);

CREATE TABLE ratelimit (
  key TEXT NOT NULL,
  minute INTEGER NOT NULL,
  count INTEGER NOT NULL,
  PRIMARY KEY (key, minute)
);
