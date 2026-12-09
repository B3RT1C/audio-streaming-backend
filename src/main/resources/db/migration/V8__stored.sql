-- A song can be noted before its file is on the server.
ALTER TABLE audio_data ADD COLUMN stored boolean NOT NULL DEFAULT true;
