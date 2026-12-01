-- Songs kept for review: still in the library, left out of normal playback.
ALTER TABLE audio_data ADD COLUMN archived boolean NOT NULL DEFAULT false;
