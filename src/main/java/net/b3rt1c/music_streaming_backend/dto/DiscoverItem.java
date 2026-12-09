package net.b3rt1c.music_streaming_backend.dto;

public record DiscoverItem(
    String source,
    String title,
    String artist,
    String album,
    String url,
    String artworkUrl,
    String releasedAt
) {
}
