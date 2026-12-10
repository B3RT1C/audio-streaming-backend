package net.b3rt1c.music_streaming_backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class DiscoverServiceTest {

    @Test
    void missingKeysLeaveEverySourceUnconfigured() {
        DiscoverService service = new DiscoverService("", "", "", "", "");

        var found = service.search("radiohead");

        assertEquals(3, found.sources().size());
        assertTrue(found.sources().stream().noneMatch(source -> source.configured()));
        assertTrue(found.items().isEmpty());
    }

    @Test
    void savedKeysTurnASourceOnAndStayOffTheResponse() throws Exception {
        Path dir = java.nio.file.Files.createTempDirectory("discover-keys");
        Path file = dir.resolve("discover-keys.json");
        DiscoverService service = new DiscoverService("from-env", "from-env", "", "", "");
        DiscoverKeyStore store = new DiscoverKeyStore(service, file);

        var setup = store.update(new net.b3rt1c.music_streaming_backend.dto.DiscoverKeyPatch(
                "client", "secret", null, "", null, null, null, null, null, null));

        assertTrue(setup.spotify());
        assertTrue(!setup.youtube());
        assertTrue(!setup.soundcloud());
        String disk = java.nio.file.Files.readString(file);
        assertTrue(disk.contains("client"));
        assertTrue(!disk.contains("from-env"));

        DiscoverService restarted = new DiscoverService("other", "other", "yt", "", "");
        new DiscoverKeyStore(restarted, file);
        assertTrue(restarted.setup().spotify());
        assertTrue(!restarted.setup().youtube());
        assertEquals("client", restarted.snapshot().spotifyClientId());
    }

    @Test
    void loginStaysUntilTheAppIdIsCleared() throws Exception {
        Path dir = java.nio.file.Files.createTempDirectory("discover-login");
        Path file = dir.resolve("discover-keys.json");
        DiscoverService service = new DiscoverService("", "", "", "", "");
        DiscoverKeyStore store = new DiscoverKeyStore(service, file);
        store.update(new net.b3rt1c.music_streaming_backend.dto.DiscoverKeyPatch(
                "client", "secret", null, null, null, null, null, null, null, null));
        store.saveLogin("spotify", "refresh-1");

        store.update(new net.b3rt1c.music_streaming_backend.dto.DiscoverKeyPatch(
                null, "other-secret", null, null, null, null, null, null, null, null));
        assertTrue(service.setup().spotifyLogin());

        DiscoverService restarted = new DiscoverService("", "", "", "", "");
        new DiscoverKeyStore(restarted, file);
        assertTrue(restarted.setup().spotifyLogin());
        assertEquals("refresh-1", restarted.loginRefresh("spotify"));

        store.update(new net.b3rt1c.music_streaming_backend.dto.DiscoverKeyPatch(
                "", "", null, null, null, null, null, null, null, null));
        assertTrue(!service.setup().spotifyLogin());
    }

    @Test
    void aPastedTokenCountsAsLoggedIn() throws Exception {
        Path dir = java.nio.file.Files.createTempDirectory("discover-token");
        Path file = dir.resolve("discover-keys.json");
        DiscoverService service = new DiscoverService("", "", "", "", "");
        DiscoverKeyStore store = new DiscoverKeyStore(service, file);

        var setup = store.update(new net.b3rt1c.music_streaming_backend.dto.DiscoverKeyPatch(
                "client", "secret", null, null, null, null, null, "refresh-a-mano", null, null));

        assertTrue(setup.spotify());
        assertTrue(setup.spotifyLogin());
        assertEquals("refresh-a-mano", service.loginRefresh("spotify"));
    }
}
