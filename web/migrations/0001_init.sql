-- Base du site (ex-serveur des paris). Sur la base déjà en ligne, ce fichier est déjà marqué appliqué : seules les nouvelles migrations tournent.
CREATE TABLE IF NOT EXISTS ratelimit (
  key TEXT NOT NULL,
  minute INTEGER NOT NULL,
  count INTEGER NOT NULL,
  PRIMARY KEY (key, minute)
);
