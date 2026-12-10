package net.b3rt1c.music_streaming_backend.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import net.b3rt1c.music_streaming_backend.dto.DiscoverKeyPatch;
import net.b3rt1c.music_streaming_backend.dto.DiscoverResponse;
import net.b3rt1c.music_streaming_backend.dto.DiscoverSetup;
import net.b3rt1c.music_streaming_backend.error.ApiException;
import net.b3rt1c.music_streaming_backend.error.ErrorCodes;
import net.b3rt1c.music_streaming_backend.service.DiscoverKeyStore;
import net.b3rt1c.music_streaming_backend.service.DiscoverLogin;
import net.b3rt1c.music_streaming_backend.service.DiscoverLoginService;
import net.b3rt1c.music_streaming_backend.service.DiscoverService;

@RestController
@RequestMapping("/discover")
@RequiredArgsConstructor
public class DiscoverController {
    private final DiscoverService discover;
    private final DiscoverKeyStore keys;
    private final DiscoverLoginService login;

    @GetMapping("/search")
    public DiscoverResponse search(@RequestParam("q") String query) {
        return discover.search(query);
    }

    @GetMapping("/releases")
    public DiscoverResponse releases(@RequestParam("artist") String artist) {
        return discover.releases(artist);
    }

    @GetMapping("/setup")
    public DiscoverSetup setup() {
        return keys.setup();
    }

    @PutMapping("/setup")
    public DiscoverSetup update(@RequestBody DiscoverKeyPatch patch) throws java.io.IOException {
        return keys.update(patch == null ? new DiscoverKeyPatch(null, null, null, null, null, null, null, null, null, null) : patch);
    }

    @GetMapping("/connect/{source}")
    public void connect(
            @PathVariable("source") String source,
            @RequestParam("returnTo") String returnTo,
            HttpServletRequest request,
            HttpServletResponse response
    ) throws java.io.IOException {
        response.sendRedirect(login.start(source, returnTo, request.getRequestURL().toString()));
    }

    @GetMapping("/callback/{source}")
    public void callback(
            @PathVariable("source") String source,
            @RequestParam(value = "code", required = false) String code,
            @RequestParam(value = "state", required = false) String state,
            @RequestParam(value = "error", required = false) String error,
            HttpServletResponse response
    ) throws java.io.IOException {
        response.sendRedirect(login.finish(source, code, state, error));
    }

    @PostMapping("/disconnect/{source}")
    public DiscoverSetup disconnect(@PathVariable("source") String source) throws java.io.IOException {
        if (!DiscoverLogin.known(source)) {
            throw ApiException.badRequest(ErrorCodes.INVALID_QUERY, "unknown source");
        }
        return keys.disconnect(source);
    }
}
