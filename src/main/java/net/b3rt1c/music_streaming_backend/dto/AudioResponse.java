package net.b3rt1c.music_streaming_backend.dto;

import java.time.Instant;
import java.util.List;

import net.b3rt1c.music_streaming_backend.model.AudioData;
import net.b3rt1c.music_streaming_backend.util.TagNames;

public record AudioResponse(
    Integer id,
    String name,
    String title,
    String secondaryTitle,
    String artist,
    String album,
    String genre,
    Integer year,
    Integer durationSeconds,
    Integer trackNumber,
    String extension,
    String path,
    String contentHash,
    String originalFilename,
    Instant createdAt,
    List<String> tags,
    Double loudnessLufs,
    Double truePeakDb,
    boolean archived,
    boolean stored
) {
    public static AudioResponse from(AudioData audio) {
        return new AudioResponse(
            audio.getId(),
            audio.getName(),
            audio.getTitle(),
            audio.getSecondaryTitle(),
            audio.getArtist(),
            audio.getAlbum(),
            audio.getGenre(),
            audio.getYear(),
            audio.getDurationSeconds(),
            audio.getTrackNumber(),
            audio.getExtension(),
            audio.getPath(),
            audio.getContentHash(),
            audio.getOriginalFilename(),
            audio.getCreatedAt(),
            TagNames.sorted(audio.getTags()),
            audio.getLoudnessLufs(),
            audio.getTruePeakDb(),
            audio.isArchived(),
            audio.isStored()
        );
    }
}
