package net.b3rt1c.music_streaming_backend.controller;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourceRegion;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;
import net.b3rt1c.music_streaming_backend.dto.ApiMessage;
import net.b3rt1c.music_streaming_backend.error.ApiException;
import net.b3rt1c.music_streaming_backend.error.ErrorCodes;
import net.b3rt1c.music_streaming_backend.dto.AudioMetadataPatch;
import net.b3rt1c.music_streaming_backend.dto.AudioResponse;
import net.b3rt1c.music_streaming_backend.dto.TagAssignment;
import net.b3rt1c.music_streaming_backend.model.AudioData;
import net.b3rt1c.music_streaming_backend.service.AudioDataService;
import net.b3rt1c.music_streaming_backend.service.AudioFileService;
import net.b3rt1c.music_streaming_backend.service.AudioIngestService;
import net.b3rt1c.music_streaming_backend.service.AudioQuery;
import net.b3rt1c.music_streaming_backend.service.AudioStreamService;
import net.b3rt1c.music_streaming_backend.service.CoverArtService;
import net.b3rt1c.music_streaming_backend.service.PlaylistService;
import net.b3rt1c.music_streaming_backend.util.SearchParams;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/audios")
@RequiredArgsConstructor
public class AudioController {
    private final AudioDataService audioDataService;
    private final AudioFileService audioFileService;
    private final AudioIngestService audioIngestService;
    private final AudioStreamService audioStreamService;
    private final CoverArtService coverArtService;
    private final PlaylistService playlistService;

    @GetMapping
    public List<AudioResponse> getAllAudiosInfo(
            @RequestParam(value = "q", required = false) String query,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "artist", required = false) String artist,
            @RequestParam(value = "tag", required = false) List<String> tags,
            @RequestParam(value = "artistTag", required = false) List<String> artistTags,
            @RequestParam(value = "playlistTag", required = false) List<String> playlistTags,
            @RequestParam(value = "f", required = false) List<String> filters,
            @RequestParam(value = "shuffle", required = false) String shuffle,
            @RequestParam(value = "seed", required = false) String seed) {
        boolean random = SearchParams.shuffle(shuffle);
        return audioDataService.search(new AudioQuery(
            query,
            title,
            artist,
            tags,
            artistTags,
            playlistTags,
            filters,
            random,
            SearchParams.seed(seed, random)
        )).stream()
            .map(AudioResponse::from)
            .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResourceRegion> getAudioFile(
            @PathVariable int id,
            @RequestHeader HttpHeaders headers) throws IOException {
        return audioStreamService.stream(requireStored(id), headers);
    }

    /** Playlist ids that contain this song, so a client can edit membership without loading every list. */
    @GetMapping("/{id}/playlists")
    public List<Integer> playlistIds(@PathVariable int id) {
        audioDataService.require(id);
        return playlistService.idsContaining(id);
    }

    /**
     * Embedded cover picture of the file, or 404 when it has none. Browsers may cache it.
     * {@code size} (32-1024) returns a smaller JPEG for lists; omit it for the original.
     */
    @GetMapping("/{id}/cover")
    public ResponseEntity<byte[]> getCover(
            @PathVariable int id,
            @RequestParam(value = "size", required = false) Integer size) throws IOException {
        AudioData audioData = requireStored(id);
        Resource resource = audioFileService.getAudioFile(
            audioData.getPath(),
            audioData.getStorageKey(),
            audioData.getExtension()
        );
        java.nio.file.Path file = resource.exists() && resource.isFile() ? resource.getFile().toPath() : null;
        return coverArtService.load(file, size)
            .map(cover -> ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(cover.mimeType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePrivate())
                .body(cover.data()))
            .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                .cacheControl(CacheControl.maxAge(Duration.ofHours(12)).cachePrivate())
                .build());
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AudioResponse> createWithoutFile(@RequestBody JsonNode body) {
        if (body == null || !body.isObject()) {
            throw ApiException.badRequest(ErrorCodes.INVALID_BODY, "Metadata body must be a JSON object");
        }
        AudioData created = audioDataService.createWithoutFile(
            text(body, "title"),
            text(body, "artist"),
            text(body, "album")
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(AudioResponse.from(created));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiMessage> uploadAudio(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "name", required = false) String name) {
        audioIngestService.upload(file, name);
        return ResponseEntity.status(HttpStatus.CREATED).body(new ApiMessage("File received"));
    }

    @PatchMapping("/{id}")
    public AudioResponse updateMetadata(@PathVariable int id, @RequestBody JsonNode body) {
        return AudioResponse.from(audioDataService.updateMetadata(id, AudioMetadataPatch.parse(body)));
    }

    @PutMapping("/{id}/tags")
    public AudioResponse replaceTags(@PathVariable int id, @RequestBody JsonNode body) {
        return AudioResponse.from(audioDataService.replaceTags(id, TagAssignment.parse(body)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteAudio(@PathVariable int id) {
        AudioData audio = audioDataService.require(id);
        audioDataService.deleteWithPlaylistItems(id);
        if (audio.isStored()) {
            audioFileService.deleteAudioFile(audio.getPath(), audio.getStorageKey(), audio.getExtension());
        }
        return ResponseEntity.noContent().build();
    }

    private AudioData requireStored(int id) {
        AudioData audio = audioDataService.require(id);
        if (!audio.isStored()) {
            throw ApiException.notFound("Audio file is not on the server");
        }
        return audio;
    }

    private static String text(JsonNode body, String field) {
        JsonNode node = body.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isString()) {
            throw ApiException.badRequest(ErrorCodes.INVALID_BODY, field + " must be a string");
        }
        return node.asString();
    }
}
