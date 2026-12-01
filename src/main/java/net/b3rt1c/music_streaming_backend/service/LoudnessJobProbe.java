package net.b3rt1c.music_streaming_backend.service;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Runs one analysis step on demand (tests and manual checks); the job itself runs in the background. */
@Component
@RequiredArgsConstructor
public class LoudnessJobProbe {
    private final LoudnessJob job;

    public void analyze(LoudnessAnalyzer analyzer, int audioId) throws InterruptedException {
        job.analyzeOne(analyzer, audioId);
    }
}
