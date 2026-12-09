package net.b3rt1c.music_streaming_backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
}
