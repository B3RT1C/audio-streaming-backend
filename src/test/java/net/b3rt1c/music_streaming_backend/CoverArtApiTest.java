package net.b3rt1c.music_streaming_backend;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import net.b3rt1c.music_streaming_backend.model.AudioData;
import net.b3rt1c.music_streaming_backend.repository.AudioDataRepository;

@SpringBootTest
@AutoConfigureMockMvc
class CoverArtApiTest {

    private static final byte[] JPEG = {
        (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1, 1, 0, 0, 1,
        0, 1, 0, 0, (byte) 0xFF, (byte) 0xD9
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AudioDataRepository audioDataRepository;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.update("DELETE FROM play_events");
        jdbc.update("DELETE FROM audio_tags");
        jdbc.update("DELETE FROM playlist_items");
        audioDataRepository.deleteAll();
    }

    @Test
    void servesTheEmbeddedCoverWithCacheHeaders() throws Exception {
        mockMvc.perform(multipart("/audios")
                .file(new MockMultipartFile("file", "portada.mp3", "audio/mpeg", Mp3Fixture.withCover("Portada", JPEG))))
            .andExpect(status().isCreated());
        int id = idOf("Portada");

        mockMvc.perform(get("/audios/" + id + "/cover"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/jpeg"))
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "max-age=604800, private"))
            .andExpect(content().bytes(JPEG));
    }

    @Test
    void shrinksALargeCoverWhenASizeIsRequested() throws Exception {
        java.awt.image.BufferedImage big = new java.awt.image.BufferedImage(600, 400, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(big, "png", out);
        byte[] png = out.toByteArray();
        mockMvc.perform(multipart("/audios")
                .file(new MockMultipartFile("file", "grande.mp3", "audio/mpeg", Mp3Fixture.withCover("Grande", png))))
            .andExpect(status().isCreated());
        int id = idOf("Grande");

        byte[] thumb = mockMvc.perform(get("/audios/" + id + "/cover").param("size", "96"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/jpeg"))
            .andReturn().getResponse().getContentAsByteArray();
        java.awt.image.BufferedImage read = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(thumb));
        org.junit.jupiter.api.Assertions.assertEquals(96, read.getWidth());
        org.junit.jupiter.api.Assertions.assertEquals(64, read.getHeight());

        mockMvc.perform(get("/audios/" + id + "/cover"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
            .andExpect(content().bytes(png));
    }

    @Test
    void answers404WhenTheFileHasNoPicture() throws Exception {
        mockMvc.perform(multipart("/audios")
                .file(new MockMultipartFile("file", "sin.mp3", "audio/mpeg",
                    Mp3Fixture.withTags("Sin portada", "Nadie", "Nada", "1"))))
            .andExpect(status().isCreated());
        int id = idOf("Sin portada");

        mockMvc.perform(get("/audios/" + id + "/cover"))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/audios/999999/cover"))
            .andExpect(status().isNotFound());
    }

    private int idOf(String title) {
        return audioDataRepository.findAll().stream()
            .filter(audio -> title.equals(audio.getTitle()))
            .map(AudioData::getId)
            .findFirst()
            .orElseThrow();
    }
}
