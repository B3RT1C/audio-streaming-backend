package net.b3rt1c.music_streaming_backend.dto;

import java.time.Instant;

/** One track from the listening history, newest first. Names come from the catalog as stored. */
public record StatsRecentResponse(
    Integer id,
    String name,
    String secondaryName,
    Instant lastPlayedAt
) {
}
