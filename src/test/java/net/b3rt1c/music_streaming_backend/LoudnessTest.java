package net.b3rt1c.music_streaming_backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import net.b3rt1c.music_streaming_backend.model.AudioData;
import net.b3rt1c.music_streaming_backend.repository.AudioDataRepository;
import net.b3rt1c.music_streaming_backend.service.AudioFileService;
import net.b3rt1c.music_streaming_backend.service.LoudnessAnalyzer;
import net.b3rt1c.music_streaming_backend.service.LoudnessJobProbe;

@SpringBootTest
@AutoConfigureMockMvc
class LoudnessTest {
    @Autowired
    MockMvc mockMvc;
    @Autowired
    AudioDataRepository audioDataRepository;
    @Autowired
    AudioFileService audioFileService;
    @Autowired
    LoudnessJobProbe probe;

    @Test
    void parsesTheEbur128Summary() {
        String out = """
            [Parsed_ebur128_0 @ 0x1] t: 1.2 TARGET:-23 LUFS M: -20.0 S:-120.7 I: -19.0 LUFS LRA: 0.0 LU
            [Parsed_ebur128_0 @ 0x1] Summary:

              Integrated loudness:
                I:          -9.4 LUFS
                Threshold: -19.6 LUFS

              True peak:
                Peak:        0.8 dBFS
            """;
        LoudnessAnalyzer.Result result = LoudnessAnalyzer.parse(out);
        assertEquals(-9.4, result.integratedLufs());
        assertEquals(0.8, result.truePeakDb());
        assertNull(LoudnessAnalyzer.parse("Summary:\n I: -inf LUFS\n Peak: -inf dBFS").integratedLufs());
    }

    @Test
    void storesTheAnalysisExposesItAndReportsProgress() throws Exception {
        AudioData audio = new AudioData("loud", UUID.randomUUID().toString(), "mp3", audioFileService.databaseDirectory());
        audio.setTitle("Loud");
        audio = audioDataRepository.save(audio);
        Path file = audioFileService.resolveStoredFile(audio.getPath(), audio.getStorageKey(), audio.getExtension());
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[] {1, 2, 3});
        AudioData missing = new AudioData("missing", UUID.randomUUID().toString(), "mp3", audioFileService.databaseDirectory());
        missing.setTitle("Missing");
        missing = audioDataRepository.save(missing);

        LoudnessAnalyzer fake = new LoudnessAnalyzer("unused") {
            @Override
            public Result analyze(Path path, Integer durationSeconds) {
                return new Result(-8.5, 0.3);
            }
        };
        probe.analyze(fake, audio.getId());
        probe.analyze(fake, missing.getId());

        mockMvc.perform(get("/audios"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[?(@.id == " + audio.getId() + ")].loudnessLufs").value(org.hamcrest.Matchers.hasItem(-8.5)))
            .andExpect(jsonPath("$[?(@.id == " + audio.getId() + ")].truePeakDb").value(org.hamcrest.Matchers.hasItem(0.3)));
        AudioData failed = audioDataRepository.findById(missing.getId()).orElseThrow();
        assertNull(failed.getLoudnessLufs());
        mockMvc.perform(get("/loudness/status"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.analyzed").isNumber())
            .andExpect(jsonPath("$.failed").isNumber())
            .andExpect(jsonPath("$.pending").isNumber());
        Files.deleteIfExists(file);
    }
}
