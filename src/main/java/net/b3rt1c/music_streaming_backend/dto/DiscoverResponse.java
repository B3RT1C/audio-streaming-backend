package net.b3rt1c.music_streaming_backend.dto;

import java.util.List;

public record DiscoverResponse(
    List<DiscoverSource> sources,
    List<DiscoverItem> items
) {
}
