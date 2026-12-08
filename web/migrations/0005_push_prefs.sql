-- Réglages des notifications de notes, comme dans l'appli : fréquence, heures calmes (heure locale de
-- l'appareil, d'où le décalage UTC) et thème équipé (pour le titre de la notification). Rien de personnel.
ALTER TABLE push_subs ADD COLUMN freq_min INTEGER NOT NULL DEFAULT 30;
ALTER TABLE push_subs ADD COLUMN quiet INTEGER NOT NULL DEFAULT 0;
ALTER TABLE push_subs ADD COLUMN quiet_start INTEGER NOT NULL DEFAULT 22;
ALTER TABLE push_subs ADD COLUMN quiet_end INTEGER NOT NULL DEFAULT 7;
ALTER TABLE push_subs ADD COLUMN tz_offset INTEGER NOT NULL DEFAULT 60;
ALTER TABLE push_subs ADD COLUMN theme TEXT NOT NULL DEFAULT 'auto';
