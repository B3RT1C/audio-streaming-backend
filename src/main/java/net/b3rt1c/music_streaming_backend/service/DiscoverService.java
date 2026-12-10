package net.b3rt1c.music_streaming_backend.service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import net.b3rt1c.music_streaming_backend.dto.DiscoverItem;
import net.b3rt1c.music_streaming_backend.dto.DiscoverKeyPatch;
import net.b3rt1c.music_streaming_backend.dto.DiscoverResponse;
import net.b3rt1c.music_streaming_backend.dto.DiscoverSetup;
import net.b3rt1c.music_streaming_backend.dto.DiscoverSource;
import net.b3rt1c.music_streaming_backend.error.ApiException;
import net.b3rt1c.music_streaming_backend.error.ErrorCodes;

/**
 * Looks up songs and recent releases on Spotify, YouTube and SoundCloud.
 * Only metadata and the page where that service plays the song. Nothing is downloaded.
 */
@Service
public class DiscoverService {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final int LIMIT = 8;
    private static final Duration TIMEOUT = Duration.ofSeconds(8);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private String spotifyId;
    private String spotifySecret;
    private String youtubeKey;
    private String youtubeClientId = "";
    private String youtubeClientSecret = "";
    private String soundcloudId;
    private String soundcloudSecret;
    private String spotifyRefresh = "";
    private String youtubeRefresh = "";
    private String soundcloudRefresh = "";
    private String spotifyToken = "";
    private Instant spotifyTokenUntil = Instant.EPOCH;
    private String youtubeToken = "";
    private Instant youtubeTokenUntil = Instant.EPOCH;
    private String soundcloudToken = "";
    private Instant soundcloudTokenUntil = Instant.EPOCH;

    public DiscoverService(
            @Value("${app.discover.spotify-client-id:}") String spotifyId,
            @Value("${app.discover.spotify-client-secret:}") String spotifySecret,
            @Value("${app.discover.youtube-api-key:}") String youtubeKey,
            @Value("${app.discover.soundcloud-client-id:}") String soundcloudId,
            @Value("${app.discover.soundcloud-client-secret:}") String soundcloudSecret
    ) {
        this.spotifyId = spotifyId == null ? "" : spotifyId.trim();
        this.spotifySecret = spotifySecret == null ? "" : spotifySecret.trim();
        this.youtubeKey = youtubeKey == null ? "" : youtubeKey.trim();
        this.soundcloudId = soundcloudId == null ? "" : soundcloudId.trim();
        this.soundcloudSecret = soundcloudSecret == null ? "" : soundcloudSecret.trim();
    }

    public synchronized DiscoverResponse search(String query) {
        String q = clean(query, "Escribe qué canción buscar.");
        List<DiscoverSource> sources = new ArrayList<>();
        List<DiscoverItem> items = new ArrayList<>();
        collect(sources, items, "spotify", spotifyConfigured(), () -> spotifyTracks("track:" + q));
        collect(sources, items, "youtube", youtubeConfigured(), () -> youtube(q, false));
        collect(sources, items, "soundcloud", soundcloudConfigured(), () -> soundcloudTracks(q));
        return new DiscoverResponse(sources, items);
    }

    public synchronized DiscoverResponse releases(String artist) {
        String name = clean(artist, "Falta el nombre del artista.");
        List<DiscoverSource> sources = new ArrayList<>();
        List<DiscoverItem> items = new ArrayList<>();
        collect(sources, items, "spotify", spotifyConfigured(), () -> spotifyReleases(name));
        collect(sources, items, "youtube", youtubeConfigured(), () -> youtube(name, true));
        collect(sources, items, "soundcloud", soundcloudConfigured(), () -> soundcloudReleases(name));
        return new DiscoverResponse(sources, items);
    }

    private void collect(
            List<DiscoverSource> sources,
            List<DiscoverItem> items,
            String id,
            boolean configured,
            SourceCall call
    ) {
        if (!configured) {
            sources.add(new DiscoverSource(id, false, ""));
            return;
        }
        try {
            items.addAll(call.fetch());
            sources.add(new DiscoverSource(id, true, ""));
        } catch (Exception ex) {
            sources.add(new DiscoverSource(id, true, "No se ha podido consultar."));
        }
    }

    private List<DiscoverItem> spotifyTracks(String q) throws Exception {
        String token = spotifyToken();
        String url = "https://api.spotify.com/v1/search?type=track&limit=" + LIMIT + "&q=" + enc(q);
        JsonNode root = getJson(url, "Bearer " + token);
        List<DiscoverItem> items = new ArrayList<>();
        for (JsonNode track : array(root.path("tracks").path("items"))) {
            items.add(spotifyItem(track));
        }
        return items;
    }

    private List<DiscoverItem> spotifyReleases(String artist) throws Exception {
        String token = spotifyToken();
        JsonNode found = getJson(
                "https://api.spotify.com/v1/search?type=artist&limit=1&q=" + enc("artist:\"" + artist + "\""),
                "Bearer " + token
        );
        JsonNode artists = found.path("artists").path("items");
        if (!artists.isArray() || artists.isEmpty()) {
            return List.of();
        }
        String id = artists.get(0).path("id").asString("");
        if (id.isBlank()) {
            return List.of();
        }
        JsonNode albums = getJson(
                "https://api.spotify.com/v1/artists/" + enc(id) + "/albums?include_groups=album,single&limit=" + LIMIT,
                "Bearer " + token
        );
        List<DiscoverItem> items = new ArrayList<>();
        for (JsonNode album : array(albums.path("items"))) {
            String name = album.path("name").asString("");
            if (name.isBlank()) {
                continue;
            }
            items.add(new DiscoverItem(
                    "spotify",
                    name,
                    artist,
                    album.path("album_type").asString(""),
                    album.path("external_urls").path("spotify").asString(""),
                    firstImage(album.path("images")),
                    album.path("release_date").asString("")
            ));
        }
        return items;
    }

    private DiscoverItem spotifyItem(JsonNode track) {
        StringBuilder artists = new StringBuilder();
        for (JsonNode artist : array(track.path("artists"))) {
            String name = artist.path("name").asString("");
            if (name.isBlank()) {
                continue;
            }
            if (!artists.isEmpty()) {
                artists.append(", ");
            }
            artists.append(name);
        }
        JsonNode album = track.path("album");
        return new DiscoverItem(
                "spotify",
                track.path("name").asString(""),
                artists.toString(),
                album.path("name").asString(""),
                track.path("external_urls").path("spotify").asString(""),
                firstImage(album.path("images")),
                album.path("release_date").asString("")
        );
    }

    private List<DiscoverItem> youtube(String q, boolean recent) throws Exception {
        StringBuilder url = new StringBuilder("https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&videoCategoryId=10&maxResults=");
        url.append(LIMIT).append("&q=").append(enc(q));
        String authorization = "";
        if (!youtubeRefresh.isBlank()) {
            authorization = "Bearer " + youtubeAccessToken();
        } else {
            url.append("&key=").append(enc(youtubeKey));
        }
        if (recent) {
            url.append("&order=date&publishedAfter=")
                    .append(enc(Instant.now().minus(120, ChronoUnit.DAYS).toString()));
        }
        JsonNode root = getJson(url.toString(), authorization);
        List<DiscoverItem> items = new ArrayList<>();
        for (JsonNode item : array(root.path("items"))) {
            String videoId = item.path("id").path("videoId").asString("");
            JsonNode snippet = item.path("snippet");
            String title = snippet.path("title").asString("");
            if (videoId.isBlank() || title.isBlank()) {
                continue;
            }
            JsonNode thumbs = snippet.path("thumbnails");
            String art = thumbs.path("medium").path("url").asString("");
            if (art.isBlank()) {
                art = thumbs.path("default").path("url").asString("");
            }
            items.add(new DiscoverItem(
                    "youtube",
                    title,
                    snippet.path("channelTitle").asString(""),
                    "",
                    "https://www.youtube.com/watch?v=" + videoId,
                    art,
                    snippet.path("publishedAt").asString("")
            ));
        }
        return items;
    }

    private List<DiscoverItem> soundcloudTracks(String q) throws Exception {
        JsonNode root = getJson(
                "https://api.soundcloud.com/tracks?limit=" + LIMIT + "&q=" + enc(q),
                "OAuth " + soundcloudToken()
        );
        return soundcloudItems(root);
    }

    private List<DiscoverItem> soundcloudReleases(String artist) throws Exception {
        JsonNode users = getJson(
                "https://api.soundcloud.com/users?limit=1&q=" + enc(artist),
                "OAuth " + soundcloudToken()
        );
        JsonNode first = firstOf(users);
        String id = first.path("id").asString("");
        if (id.isBlank()) {
            return List.of();
        }
        JsonNode tracks = getJson(
                "https://api.soundcloud.com/users/" + enc(id) + "/tracks?limit=" + LIMIT,
                "OAuth " + soundcloudToken()
        );
        return soundcloudItems(tracks);
    }

    private List<DiscoverItem> soundcloudItems(JsonNode root) {
        List<DiscoverItem> items = new ArrayList<>();
        for (JsonNode track : array(root.isArray() ? root : root.path("collection"))) {
            String title = track.path("title").asString("");
            String url = track.path("permalink_url").asString("");
            if (title.isBlank() || url.isBlank()) {
                continue;
            }
            items.add(new DiscoverItem(
                    "soundcloud",
                    title,
                    track.path("user").path("username").asString(""),
                    "",
                    url,
                    track.path("artwork_url").asString(""),
                    track.path("release_date").asString("")
            ));
            if (items.size() >= LIMIT) {
                break;
            }
        }
        return items;
    }

    private String spotifyToken() throws Exception {
        if (!spotifyToken.isBlank() && Instant.now().isBefore(spotifyTokenUntil)) {
            return spotifyToken;
        }
        if (!spotifyRefresh.isBlank()) {
            return refreshAccess(
                    "spotify",
                    "https://accounts.spotify.com/api/token",
                    "grant_type=refresh_token&refresh_token=" + enc(spotifyRefresh) + "&client_id=" + enc(spotifyId),
                    basic(spotifyId, spotifySecret)
            );
        }
        String basic = basic(spotifyId, spotifySecret);
        JsonNode body = postForm("https://accounts.spotify.com/api/token", basic, "grant_type=client_credentials");
        return cacheAccess("spotify", body);
    }

    private String youtubeAccessToken() throws Exception {
        if (!youtubeToken.isBlank() && Instant.now().isBefore(youtubeTokenUntil)) {
            return youtubeToken;
        }
        String form = "grant_type=refresh_token&refresh_token=" + enc(youtubeRefresh) + "&client_id=" + enc(youtubeClientId);
        if (!youtubeClientSecret.isBlank()) {
            form += "&client_secret=" + enc(youtubeClientSecret);
        }
        return refreshAccess("youtube", "https://oauth2.googleapis.com/token", form, "");
    }

    private String soundcloudToken() throws Exception {
        if (!soundcloudToken.isBlank() && Instant.now().isBefore(soundcloudTokenUntil)) {
            return soundcloudToken;
        }
        if (!soundcloudRefresh.isBlank()) {
            String form = "grant_type=refresh_token&refresh_token=" + enc(soundcloudRefresh) + "&client_id=" + enc(soundcloudId);
            if (!soundcloudSecret.isBlank()) {
                form += "&client_secret=" + enc(soundcloudSecret);
            }
            return refreshAccess("soundcloud", "https://secure.soundcloud.com/oauth/token", form, "");
        }
        String basic = basic(soundcloudId, soundcloudSecret);
        JsonNode body = postForm("https://secure.soundcloud.com/oauth/token", basic, "grant_type=client_credentials");
        return cacheAccess("soundcloud", body);
    }

    private String refreshAccess(String source, String url, String form, String authorization) throws Exception {
        JsonNode body = postForm(url, authorization, form);
        String rotated = body.path("refresh_token").asString("");
        if (!rotated.isBlank()) {
            rememberRefresh(source, rotated);
        }
        return cacheAccess(source, body);
    }

    private JsonNode getJson(String url, String authorization) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT).GET();
        if (!authorization.isBlank()) {
            builder.header("Authorization", authorization);
        }
        HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("http " + response.statusCode());
        }
        return JSON.readTree(response.body());
    }

    private JsonNode postForm(String url, String authorization, String form) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/x-www-form-urlencoded");
        if (!authorization.isBlank()) {
            builder.header("Authorization", authorization);
        }
        HttpRequest request = builder.POST(HttpRequest.BodyPublishers.ofString(form)).build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("http " + response.statusCode());
        }
        return JSON.readTree(response.body());
    }

    private static String firstImage(JsonNode images) {
        for (JsonNode image : array(images)) {
            String url = image.path("url").asString("");
            if (!url.isBlank()) {
                return url;
            }
        }
        return "";
    }

    private static JsonNode firstOf(JsonNode node) {
        JsonNode list = node.isArray() ? node : node.path("collection");
        if (list.isArray() && !list.isEmpty()) {
            return list.get(0);
        }
        return list.path("none");
    }

    private static List<JsonNode> array(JsonNode node) {
        if (node == null || !node.isArray()) {
            return List.of();
        }
        List<JsonNode> values = new ArrayList<>();
        node.forEach(values::add);
        return values;
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String clean(String value, String message) {
        String text = value == null ? "" : value.trim();
        if (text.length() < 2) {
            throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, message);
        }
        return text.length() > 120 ? text.substring(0, 120) : text;
    }

    public synchronized DiscoverSetup setup() {
        return new DiscoverSetup(
                spotifyConfigured(),
                youtubeConfigured(),
                soundcloudConfigured(),
                !spotifyRefresh.isBlank(),
                !youtubeRefresh.isBlank(),
                !soundcloudRefresh.isBlank()
        );
    }

    /** Current keys, for writing them to disk. Never send this to the browser. */
    public synchronized DiscoverKeyPatch snapshot() {
        return new DiscoverKeyPatch(
                spotifyId,
                spotifySecret,
                youtubeKey,
                soundcloudId,
                soundcloudSecret,
                youtubeClientId,
                youtubeClientSecret,
                null,
                null,
                null
        );
    }

    public synchronized String clientId(String source) {
        return switch (source) {
            case "spotify" -> spotifyId;
            case "youtube" -> youtubeClientId;
            case "soundcloud" -> soundcloudId;
            default -> "";
        };
    }

    public synchronized String loginRefresh(String source) {
        return switch (source) {
            case "spotify" -> spotifyRefresh;
            case "youtube" -> youtubeRefresh;
            case "soundcloud" -> soundcloudRefresh;
            default -> "";
        };
    }

    /** Replaces every key. Empty strings turn that value off. A changed app id also drops that login. */
    public synchronized void apply(DiscoverKeyPatch keys) {
        String nextSpotify = blank(keys.spotifyClientId());
        String nextYoutubeClient = blank(keys.youtubeClientId());
        String nextSoundcloud = blank(keys.soundcloudClientId());
        if (!nextSpotify.equals(spotifyId)) {
            spotifyRefresh = "";
        }
        if (!nextYoutubeClient.equals(youtubeClientId)) {
            youtubeRefresh = "";
        }
        if (!nextSoundcloud.equals(soundcloudId)) {
            soundcloudRefresh = "";
        }
        spotifyId = nextSpotify;
        spotifySecret = blank(keys.spotifyClientSecret());
        youtubeKey = blank(keys.youtubeApiKey());
        youtubeClientId = nextYoutubeClient;
        youtubeClientSecret = blank(keys.youtubeClientSecret());
        soundcloudId = nextSoundcloud;
        soundcloudSecret = blank(keys.soundcloudClientSecret());
        clearAccessTokens();
    }

    public synchronized void restoreLogin(String spotify, String youtube, String soundcloud) {
        spotifyRefresh = blank(spotify);
        youtubeRefresh = blank(youtube);
        soundcloudRefresh = blank(soundcloud);
        clearAccessTokens();
    }

    public synchronized void rememberRefresh(String source, String refresh) {
        switch (source) {
            case "spotify" -> spotifyRefresh = blank(refresh);
            case "youtube" -> youtubeRefresh = blank(refresh);
            case "soundcloud" -> soundcloudRefresh = blank(refresh);
            default -> throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "unknown source");
        }
    }

    /**
     * Trades the official login code for a refresh token and keeps the access token for this process.
     * The caller stores the refresh token on disk.
     */
    public synchronized String completeAuthorization(String source, String code, String redirectUri, String verifier) throws Exception {
        String id = clientId(source);
        String secret = secretOf(source);
        String form = "grant_type=authorization_code&code=" + enc(code)
                + "&redirect_uri=" + enc(redirectUri)
                + "&client_id=" + enc(id)
                + "&code_verifier=" + enc(verifier);
        String url;
        String authorization = "";
        if ("spotify".equals(source)) {
            url = "https://accounts.spotify.com/api/token";
            authorization = basic(id, secret);
        } else if ("youtube".equals(source)) {
            url = "https://oauth2.googleapis.com/token";
            if (!secret.isBlank()) {
                form += "&client_secret=" + enc(secret);
            }
        } else if ("soundcloud".equals(source)) {
            url = "https://secure.soundcloud.com/oauth/token";
            if (!secret.isBlank()) {
                form += "&client_secret=" + enc(secret);
            }
        } else {
            throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "unknown source");
        }
        JsonNode body = postForm(url, authorization, form);
        String refresh = body.path("refresh_token").asString("");
        if (refresh.isBlank() || body.path("access_token").asString("").isBlank()) {
            throw new IllegalStateException(source);
        }
        rememberRefresh(source, refresh);
        cacheAccess(source, body);
        return refresh;
    }

    private String secretOf(String source) {
        return switch (source) {
            case "spotify" -> spotifySecret;
            case "youtube" -> youtubeClientSecret;
            case "soundcloud" -> soundcloudSecret;
            default -> "";
        };
    }

    private String cacheAccess(String source, JsonNode body) {
        String access = body.path("access_token").asString("");
        int seconds = body.path("expires_in").asInt(3600);
        Instant until = Instant.now().plusSeconds(Math.max(60, seconds - 60L));
        if (access.isBlank()) {
            throw new IllegalStateException(source);
        }
        switch (source) {
            case "spotify" -> {
                spotifyToken = access;
                spotifyTokenUntil = until;
            }
            case "youtube" -> {
                youtubeToken = access;
                youtubeTokenUntil = until;
            }
            case "soundcloud" -> {
                soundcloudToken = access;
                soundcloudTokenUntil = until;
            }
            default -> throw new IllegalStateException(source);
        }
        return access;
    }

    private void clearAccessTokens() {
        spotifyToken = "";
        spotifyTokenUntil = Instant.EPOCH;
        youtubeToken = "";
        youtubeTokenUntil = Instant.EPOCH;
        soundcloudToken = "";
        soundcloudTokenUntil = Instant.EPOCH;
    }

    private static String basic(String id, String secret) {
        if (secret == null || secret.isBlank()) {
            return "";
        }
        return "Basic " + Base64.getEncoder().encodeToString((id + ":" + secret).getBytes(StandardCharsets.UTF_8));
    }

    private static String blank(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean spotifyConfigured() {
        return (!spotifyId.isBlank() && !spotifySecret.isBlank()) || !spotifyRefresh.isBlank();
    }

    private boolean youtubeConfigured() {
        return !youtubeKey.isBlank() || !youtubeRefresh.isBlank();
    }

    private boolean soundcloudConfigured() {
        return (!soundcloudId.isBlank() && !soundcloudSecret.isBlank()) || !soundcloudRefresh.isBlank();
    }

    @FunctionalInterface
    private interface SourceCall {
        List<DiscoverItem> fetch() throws Exception;
    }
}
