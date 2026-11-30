package net.b3rt1c.music_streaming_backend.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.tag.Tag;
import org.jaudiotagger.tag.images.Artwork;
import org.springframework.stereotype.Service;

/**
 * Reads the picture embedded in an audio file (ID3 APIC, MP4 covr, FLAC/Vorbis picture).
 * Nothing is cached or written: the file is the only source of truth.
 */
@Service
public class CoverArtService {

    public record Cover(byte[] data, String mimeType) {
    }

    public Optional<Cover> read(Path file) {
        if (file == null || !Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            AudioFile audioFile = AudioFileIO.read(file.toFile());
            Tag tag = audioFile.getTag();
            if (tag == null) {
                return Optional.empty();
            }
            Artwork artwork = tag.getFirstArtwork();
            if (artwork == null) {
                return Optional.empty();
            }
            byte[] data = artwork.getBinaryData();
            if (data == null || data.length == 0) {
                return Optional.empty();
            }
            return Optional.of(new Cover(data, mimeType(artwork.getMimeType(), data)));
        } catch (Exception | LinkageError exception) {
            return Optional.empty();
        }
    }

    static String mimeType(String declared, byte[] data) {
        if (data.length >= 3 && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8) {
            return "image/jpeg";
        }
        if (data.length >= 8 && (data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G') {
            return "image/png";
        }
        if (data.length >= 12 && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
            return "image/webp";
        }
        if (declared != null && declared.startsWith("image/")) {
            return declared;
        }
        return "image/jpeg";
    }
}
