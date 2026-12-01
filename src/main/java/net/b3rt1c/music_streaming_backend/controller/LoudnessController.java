package net.b3rt1c.music_streaming_backend.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import net.b3rt1c.music_streaming_backend.repository.AudioDataRepository;

@RestController
@RequiredArgsConstructor
public class LoudnessController {
    private final AudioDataRepository audioDataRepository;

    /** Progress of the background loudness analysis. */
    @GetMapping("/loudness/status")
    public Map<String, Long> status() {
        return Map.of(
            "analyzed", audioDataRepository.countLoudnessAnalyzed(),
            "failed", audioDataRepository.countLoudnessFailed(),
            "pending", audioDataRepository.countLoudnessPending()
        );
    }
}
