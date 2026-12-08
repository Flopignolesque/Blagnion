-- Notifications web push (site installé sur iPhone) : un abonnement par session web (appareil).
-- Seulement l'adresse du service de push et ses clés publiques ; rien sur les notes.
CREATE TABLE IF NOT EXISTS push_subs (
  pub_id TEXT PRIMARY KEY,
  endpoint TEXT NOT NULL,
  p256dh TEXT NOT NULL,
  auth TEXT NOT NULL,
  notes_notify INTEGER NOT NULL DEFAULT 0,  -- option « notifications site fermé » pour les notes
  last_event_id INTEGER NOT NULL DEFAULT 0,
  last_notes_check INTEGER NOT NULL DEFAULT 0,
  failures INTEGER NOT NULL DEFAULT 0,
  created INTEGER NOT NULL
);
