package net.b3rt1c.music_streaming_backend.dto;

/**
 * Keys for the outside catalogues. A null field means "leave it as it is".
 * An empty string turns that value off.
 */
public record DiscoverKeyPatch(
    String spotifyClientId,
    String spotifyClientSecret,
    String youtubeApiKey,
    String soundcloudClientId,
    String soundcloudClientSecret,
    String youtubeClientId,
    String youtubeClientSecret,
    String spotifyRefreshToken,
    String youtubeRefreshToken,
    String soundcloudRefreshToken
) {
}
