package net.b3rt1c.music_streaming_backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.b3rt1c.music_streaming_backend.error.ApiException;

class DiscoverLoginTest {

    @Test
    void missingAppIdSendsTheBrowserToTheOfficialLogin() {
        assertEquals(DiscoverLogin.SPOTIFY_LOGIN, DiscoverLogin.destination("spotify", "", "http://127.0.0.1:8080/discover/callback/spotify", "s", "c"));
        assertEquals(DiscoverLogin.YOUTUBE_LOGIN, DiscoverLogin.destination("youtube", "  ", "http://127.0.0.1:8080/discover/callback/youtube", "s", "c"));
        assertEquals(DiscoverLogin.SOUNDCLOUD_LOGIN, DiscoverLogin.destination("soundcloud", null, "http://127.0.0.1:8080/discover/callback/soundcloud", "s", "c"));
    }

    @Test
    void aStoredAppIdOpensTheOfficialAuthorizePage() {
        String url = DiscoverLogin.destination(
                "spotify",
                "app-id",
                "http://127.0.0.1:8080/discover/callback/spotify",
                "state-1",
                "challenge-1");
        assertTrue(url.startsWith("https://accounts.spotify.com/authorize?"));
        assertTrue(url.contains("client_id=app-id"));
        assertTrue(url.contains("code_challenge=challenge-1"));
        assertTrue(url.contains("state=state-1"));
        assertTrue(url.contains("redirect_uri=http%3A%2F%2F127.0.0.1%3A8080%2Fdiscover%2Fcallback%2Fspotify"));
    }

    @Test
    void callbackUsesTheSameHostAndPrefixAsTheConnectRequest() {
        assertEquals(
                "http://127.0.0.1:8080/discover/callback/spotify",
                DiscoverLogin.callbackUri("http://127.0.0.1:8080/discover/connect/spotify", "spotify"));
        assertEquals(
                "http://192.168.1.79:8088/musica/discover/callback/youtube",
                DiscoverLogin.callbackUri("http://192.168.1.79:8088/musica/discover/connect/youtube", "youtube"));
    }

    @Test
    void returnUrlMustStayOnLoopbackOrTheApiHost() {
        assertEquals(
                "http://127.0.0.1:4200/?view=more",
                DiscoverLogin.checkReturn("http://127.0.0.1:4200/?view=more", "127.0.0.1"));
        assertEquals(
                "http://192.168.1.79:8088/musica/?view=more",
                DiscoverLogin.checkReturn("http://192.168.1.79:8088/musica/?view=more", "192.168.1.79"));
        assertThrows(ApiException.class, () -> DiscoverLogin.checkReturn("https://evil.example/?view=more", "127.0.0.1"));
        assertThrows(ApiException.class, () -> DiscoverLogin.checkReturn("javascript:alert(1)", "127.0.0.1"));
    }
}
