ALTER TABLE ratelimit ADD COLUMN exp INTEGER NOT NULL DEFAULT 0;
CREATE INDEX IF NOT EXISTS web_sessions_last_seen ON web_sessions(last_seen);
