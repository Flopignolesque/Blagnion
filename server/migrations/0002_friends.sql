-- Amis, profil résumé (compteurs de collection, thème équipé), dernière activité.
ALTER TABLE users ADD COLUMN last_seen INTEGER;
ALTER TABLE users ADD COLUMN profile TEXT;

CREATE TABLE friends (
  user_id INTEGER NOT NULL,      -- celui qui a envoyé la demande
  friend_id INTEGER NOT NULL,    -- celui qui la reçoit
  status TEXT NOT NULL DEFAULT 'pending',  -- pending | accepted
  created INTEGER NOT NULL,
  PRIMARY KEY (user_id, friend_id)
);
CREATE INDEX friends_to ON friends(friend_id, status);
