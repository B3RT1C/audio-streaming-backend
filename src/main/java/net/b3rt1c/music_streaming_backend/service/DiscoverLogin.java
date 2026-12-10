package net.b3rt1c.music_streaming_backend.service;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Set;

import net.b3rt1c.music_streaming_backend.error.ApiException;
import net.b3rt1c.music_streaming_backend.error.ErrorCodes;

/** Official login addresses for Spotify, YouTube and SoundCloud. No audio is involved. */
public final class DiscoverLogin {
    public static final String SPOTIFY_LOGIN = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fdeveloper.spotify.com%2Fdashboard";
    public static final String YOUTUBE_LOGIN = "https://accounts.google.com/AccountChooser?continue=https%3A%2F%2Fconsole.cloud.google.com%2Fapis%2Fcredentials";
    public static final String SOUNDCLOUD_LOGIN = "https://soundcloud.com/signin";

    private static final Set<String> SOURCES = Set.of("spotify", "youtube", "soundcloud");
    private static final SecureRandom RANDOM = new SecureRandom();

    private DiscoverLogin() {
    }

    public static boolean known(String source) {
        return SOURCES.contains(source);
    }

    /** Where the browser should go: the account login, or the authorize page when the app id is already stored. */
    public static String destination(String source, String clientId, String redirectUri, String state, String challenge) {
        if (!known(source)) {
            throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "unknown source");
        }
        if (clientId == null || clientId.isBlank()) {
            return officialLogin(source);
        }
        return authorize(source, clientId.trim(), redirectUri, state, challenge);
    }

    public static String officialLogin(String source) {
        return switch (source) {
            case "spotify" -> SPOTIFY_LOGIN;
            case "youtube" -> YOUTUBE_LOGIN;
            case "soundcloud" -> SOUNDCLOUD_LOGIN;
            default -> throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "unknown source");
        };
    }

    public static String callbackUri(String requestUrl, String source) {
        URI uri = URI.create(requestUrl);
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        int marker = path.indexOf("/discover/connect/");
        if (marker < 0 || uri.getScheme() == null || uri.getRawAuthority() == null) {
            throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "connect url");
        }
        String callbackPath = path.substring(0, marker) + "/discover/callback/" + source;
        return uri.getScheme() + "://" + uri.getRawAuthority() + callbackPath;
    }

    /** Only the local page, or the same host that received the connect request, may be used as the way back. */
    public static String checkReturn(String returnTo, String apiHost) {
        if (returnTo == null || returnTo.isBlank() || returnTo.length() > 500) {
            throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "returnTo");
        }
        URI uri;
        try {
            uri = URI.create(returnTo.trim());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "returnTo");
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null || uri.getUserInfo() != null) {
            throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "returnTo");
        }
        if (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https")) {
            throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "returnTo");
        }
        boolean loopback = host.equals("127.0.0.1") || host.equalsIgnoreCase("localhost");
        boolean sameHost = apiHost != null && host.equalsIgnoreCase(apiHost);
        if (!loopback && !sameHost) {
            throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "returnTo");
        }
        return returnTo.trim();
    }

    public static String withResult(String returnTo, String key, String value) {
        String separator = returnTo.contains("?") ? "&" : "?";
        return returnTo + separator + enc(key) + "=" + enc(value);
    }

    public static String verifier() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String challenge(String verifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("pkce");
        }
    }

    public static String hostOf(String requestUrl) {
        URI uri = URI.create(requestUrl);
        return uri.getHost() == null ? "" : uri.getHost();
    }

    private static String authorize(String source, String clientId, String redirectUri, String state, String challenge) {
        String redirect = enc(redirectUri);
        String id = enc(clientId);
        return switch (source) {
            case "spotify" -> "https://accounts.spotify.com/authorize?response_type=code&client_id=" + id
                    + "&redirect_uri=" + redirect
                    + "&state=" + enc(state)
                    + "&code_challenge_method=S256&code_challenge=" + enc(challenge)
                    + "&scope=" + enc("user-read-private");
            case "youtube" -> "https://accounts.google.com/o/oauth2/v2/auth?response_type=code&client_id=" + id
                    + "&redirect_uri=" + redirect
                    + "&state=" + enc(state)
                    + "&code_challenge_method=S256&code_challenge=" + enc(challenge)
                    + "&scope=" + enc("https://www.googleapis.com/auth/youtube.readonly")
                    + "&access_type=offline&prompt=consent&include_granted_scopes=true";
            case "soundcloud" -> "https://secure.soundcloud.com/authorize?response_type=code&client_id=" + id
                    + "&redirect_uri=" + redirect
                    + "&state=" + enc(state)
                    + "&code_challenge_method=S256&code_challenge=" + enc(challenge);
            default -> throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "unknown source");
        };
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
