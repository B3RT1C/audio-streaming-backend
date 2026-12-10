-- When the song was saved in this playlist. The manual order stays in sort_order.
ALTER TABLE playlist_items ADD COLUMN added_at TIMESTAMP WITH TIME ZONE;

-- Existing rows have no timestamp. Their id is the order they were inserted.
UPDATE playlist_items
SET added_at = TIMESTAMP '2020-01-01 00:00:00+00' + (id * INTERVAL '1' SECOND);

ALTER TABLE playlist_items ALTER COLUMN added_at SET NOT NULL;
