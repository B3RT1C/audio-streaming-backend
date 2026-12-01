-- 0.5.6: loudness analysis (EBU R128) so clients can level the volume. Audio files are never modified.
ALTER TABLE audio_data ADD COLUMN loudness_lufs double precision;
ALTER TABLE audio_data ADD COLUMN true_peak_db double precision;
-- Set when the analysis ran, also when it failed (loudness_lufs stays null), so a bad file is not retried forever.
ALTER TABLE audio_data ADD COLUMN loudness_analyzed_at timestamp with time zone;
CREATE INDEX audio_data_loudness_pending_idx ON audio_data (duration_seconds, id) WHERE loudness_analyzed_at IS NULL;
