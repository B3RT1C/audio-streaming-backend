package net.b3rt1c.music_streaming_backend.service;

import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import net.b3rt1c.music_streaming_backend.error.ApiException;
import net.b3rt1c.music_streaming_backend.error.ErrorCodes;

/** Starts the official account login and stores the refresh token when the browser comes back. */
@Service
public class DiscoverLoginService {
    private final DiscoverService discover;
    private final DiscoverKeyStore keys;
    private final Map<String, Pending> pending = new ConcurrentHashMap<>();

    public DiscoverLoginService(DiscoverService discover, DiscoverKeyStore keys) {
        this.discover = discover;
        this.keys = keys;
    }

    public String start(String source, String returnTo, String requestUrl) {
        if (!DiscoverLogin.known(source)) {
            throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "unknown source");
        }
        String back = DiscoverLogin.checkReturn(returnTo, DiscoverLogin.hostOf(requestUrl));
        String clientId = discover.clientId(source);
        if (clientId.isBlank()) {
            return DiscoverLogin.officialLogin(source);
        }
        String verifier = DiscoverLogin.verifier();
        String state = DiscoverLogin.verifier();
        String callback = DiscoverLogin.callbackUri(requestUrl, source);
        pending.put(state, new Pending(source, verifier, callback, back, Instant.now().plus(10, ChronoUnit.MINUTES)));
        return DiscoverLogin.destination(source, clientId, callback, state, DiscoverLogin.challenge(verifier));
    }

    public String finish(String source, String code, String state, String error) throws IOException {
        Pending login = state == null ? null : pending.remove(state);
        if (login == null || login.until().isBefore(Instant.now()) || !login.source().equals(source)) {
            throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "login");
        }
        if ((error != null && !error.isBlank()) || code == null || code.isBlank()) {
            return DiscoverLogin.withResult(login.returnTo(), "discoverError", source);
        }
        try {
            String refresh = discover.completeAuthorization(source, code, login.redirectUri(), login.verifier());
            keys.saveLogin(source, refresh);
            return DiscoverLogin.withResult(login.returnTo(), "discoverConnected", source);
        } catch (IOException ex) {
            throw ex;
        } catch (Exception ex) {
            return DiscoverLogin.withResult(login.returnTo(), "discoverError", source);
        }
    }

    private record Pending(String source, String verifier, String redirectUri, String returnTo, Instant until) {
    }
}
