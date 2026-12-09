package net.b3rt1c.music_streaming_backend.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import net.b3rt1c.music_streaming_backend.dto.DiscoverResponse;
import net.b3rt1c.music_streaming_backend.service.DiscoverService;

@RestController
@RequestMapping("/discover")
@RequiredArgsConstructor
public class DiscoverController {
    private final DiscoverService discover;

    @GetMapping("/search")
    public DiscoverResponse search(@RequestParam("q") String query) {
        return discover.search(query);
    }

    @GetMapping("/releases")
    public DiscoverResponse releases(@RequestParam("artist") String artist) {
        return discover.releases(artist);
    }
}
