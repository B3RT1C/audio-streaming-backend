package net.b3rt1c.music_streaming_backend.service;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import net.b3rt1c.music_streaming_backend.dto.DiscoverKeyPatch;
import net.b3rt1c.music_streaming_backend.dto.DiscoverSetup;

/**
 * Remembers catalogue keys next to the music folder, outside the repository.
 * A saved file replaces the environment variables, so Ajustes can change them without a restart.
 */
@Service
public class DiscoverKeyStore {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final DiscoverService discover;
    private final Path file;

    @Autowired
    public DiscoverKeyStore(DiscoverService discover, AudioFileService files) {
        this(discover, keysFile(files.storageDirectory()));
    }

    DiscoverKeyStore(DiscoverService discover, Path file) {
        this.discover = discover;
        this.file = file;
        loadSavedKeys();
    }

    void loadSavedKeys() {
        Saved saved = read(file);
        if (saved == null) {
            return;
        }
        discover.apply(saved.keys());
        discover.restoreLogin(saved.spotifyRefresh(), saved.youtubeRefresh(), saved.soundcloudRefresh());
    }

    public DiscoverSetup setup() {
        return discover.setup();
    }

    public DiscoverSetup update(DiscoverKeyPatch patch) throws IOException {
        DiscoverKeyPatch current = discover.snapshot();
        DiscoverKeyPatch next = new DiscoverKeyPatch(
                keep(patch.spotifyClientId(), current.spotifyClientId()),
                keep(patch.spotifyClientSecret(), current.spotifyClientSecret()),
                keep(patch.youtubeApiKey(), current.youtubeApiKey()),
                keep(patch.soundcloudClientId(), current.soundcloudClientId()),
                keep(patch.soundcloudClientSecret(), current.soundcloudClientSecret()),
                keep(patch.youtubeClientId(), current.youtubeClientId()),
                keep(patch.youtubeClientSecret(), current.youtubeClientSecret()),
                null,
                null,
                null
        );
        discover.apply(next);
        rememberToken(patch.spotifyRefreshToken(), "spotify");
        rememberToken(patch.youtubeRefreshToken(), "youtube");
        rememberToken(patch.soundcloudRefreshToken(), "soundcloud");
        writeCurrent();
        return discover.setup();
    }

    public DiscoverSetup saveLogin(String source, String refresh) throws IOException {
        discover.rememberRefresh(source, refresh);
        writeCurrent();
        return discover.setup();
    }

    public DiscoverSetup disconnect(String source) throws IOException {
        discover.rememberRefresh(source, "");
        writeCurrent();
        return discover.setup();
    }

    static Path keysFile(Path storageDir) {
        Path parent = storageDir.toAbsolutePath().normalize().getParent();
        Path dir = parent == null ? storageDir : parent;
        return dir.resolve("discover-keys.json");
    }

    private void writeCurrent() throws IOException {
        DiscoverKeyPatch keys = discover.snapshot();
        Saved saved = new Saved(
                keys,
                discover.loginRefresh("spotify"),
                discover.loginRefresh("youtube"),
                discover.loginRefresh("soundcloud")
        );
        write(file, saved);
    }

    static Saved read(Path file) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            JsonNode node = JSON.readTree(Files.readString(file));
            DiscoverKeyPatch keys = new DiscoverKeyPatch(
                    text(node, "spotifyClientId"),
                    text(node, "spotifyClientSecret"),
                    text(node, "youtubeApiKey"),
                    text(node, "soundcloudClientId"),
                    text(node, "soundcloudClientSecret"),
                    text(node, "youtubeClientId"),
                    text(node, "youtubeClientSecret"),
                    null,
                    null,
                    null
            );
            return new Saved(keys, text(node, "spotifyRefreshToken"), text(node, "youtubeRefreshToken"), text(node, "soundcloudRefreshToken"));
        } catch (Exception ex) {
            return null;
        }
    }

    static void write(Path file, Saved saved) throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path tmp = file.resolveSibling(file.getFileName().toString() + ".tmp");
        DiscoverKeyPatch keys = saved.keys();
        String json = JSON.writeValueAsString(java.util.Map.of(
                "spotifyClientId", keys.spotifyClientId(),
                "spotifyClientSecret", keys.spotifyClientSecret(),
                "youtubeApiKey", keys.youtubeApiKey(),
                "soundcloudClientId", keys.soundcloudClientId(),
                "soundcloudClientSecret", keys.soundcloudClientSecret(),
                "youtubeClientId", keys.youtubeClientId(),
                "youtubeClientSecret", keys.youtubeClientSecret(),
                "spotifyRefreshToken", saved.spotifyRefresh(),
                "youtubeRefreshToken", saved.youtubeRefresh(),
                "soundcloudRefreshToken", saved.soundcloudRefresh()
        ));
        Files.writeString(tmp, json);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    record Saved(DiscoverKeyPatch keys, String spotifyRefresh, String youtubeRefresh, String soundcloudRefresh) {
    }

    /** A pasted token replaces the saved login. Null leaves the current one. */
    private void rememberToken(String incoming, String source) {
        if (incoming != null) {
            discover.rememberRefresh(source, incoming);
        }
    }

    private static String keep(String incoming, String current) {
        return incoming == null ? current : incoming.trim();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return "";
        }
        return value.asString("").trim();
    }
}
