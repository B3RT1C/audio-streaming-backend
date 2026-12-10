package net.b3rt1c.music_streaming_backend.dto;

import java.time.Instant;

public record PlaylistItemResponse(int position, int audioId, AudioResponse audio, Instant addedAt) {
}
