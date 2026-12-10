package net.b3rt1c.music_streaming_backend.dto;

/**
 * Which outside catalogues can be searched, and which ones were connected with the official login.
 * Keys and login tokens stay on the server.
 */
public record DiscoverSetup(
    boolean spotify,
    boolean youtube,
    boolean soundcloud,
    boolean spotifyLogin,
    boolean youtubeLogin,
    boolean soundcloudLogin
) {
}
