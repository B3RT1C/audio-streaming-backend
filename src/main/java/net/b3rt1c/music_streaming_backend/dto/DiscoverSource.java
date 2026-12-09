package net.b3rt1c.music_streaming_backend.dto;

public record DiscoverSource(
    String id,
    boolean configured,
    String error
) {
}
