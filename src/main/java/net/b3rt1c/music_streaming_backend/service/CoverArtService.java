package net.b3rt1c.music_streaming_backend.service;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.tag.Tag;
import org.jaudiotagger.tag.images.Artwork;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

import org.springframework.stereotype.Service;

/**
 * Reads the picture embedded in an audio file (ID3 APIC, MP4 covr, FLAC/Vorbis picture).
 * Results stay in memory, keyed by the file's path, size and modification time, so a
 * replaced file is read again. Nothing is written next to the audio.
 */
@Service
public class CoverArtService {
    private static final int CACHE_LIMIT = 160;
    /** Cover reads parse the audio file. Keep them few so a stream is not stuck behind a library of thumbs. */
    private final Semaphore reads = new Semaphore(2);
    private final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>();
    private final Map<String, Optional<Cover>> cache = Collections.synchronizedMap(
        new LinkedHashMap<>(128, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Optional<Cover>> eldest) {
                return size() > CACHE_LIMIT;
            }
        }
    );

    public record Cover(byte[] data, String mimeType) {
    }

    /**
     * Cover for {@code file}, optionally already shrunk. Parallel requests for the same file share one read.
     */
    public Optional<Cover> load(Path file, Integer size) {
        if (file == null || !Files.isRegularFile(file)) {
            return Optional.empty();
        }
        final String fileKey;
        try {
            fileKey = file.toAbsolutePath().normalize()
                + "|" + Files.getLastModifiedTime(file).toMillis()
                + "|" + Files.size(file);
        } catch (IOException exception) {
            return Optional.empty();
        }
        String variant = fileKey + "|" + (size == null ? "full" : size);
        Optional<Cover> hit = cache.get(variant);
        if (hit != null) {
            return hit;
        }
        synchronized (locks.computeIfAbsent(fileKey, key -> new Object())) {
            hit = cache.get(variant);
            if (hit != null) {
                return hit;
            }
            String rawKey = fileKey + "|raw";
            Optional<Cover> raw = cache.get(rawKey);
            if (raw == null) {
                raw = readLimited(file);
                if (raw == null) {
                    return Optional.empty();
                }
                remember(rawKey, raw);
            }
            Optional<Cover> result = raw.map(cover -> size == null ? cover : thumbnail(cover, size));
            remember(variant, result);
            return result;
        }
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

    /** {@code null} when the read was interrupted, so a transient failure is not cached as "no cover". */
    private Optional<Cover> readLimited(Path file) {
        try {
            reads.acquire();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return null;
        }
        try {
            return read(file);
        } finally {
            reads.release();
        }
    }

    private void remember(String key, Optional<Cover> cover) {
        cache.put(key, cover);
    }

    public static final int MIN_SIZE = 32;
    public static final int MAX_SIZE = 1024;

    /**
     * Square-bounded JPEG thumbnail no larger than {@code size} pixels per side.
     * Returns the original cover when it is already small enough or cannot be decoded.
     */
    public Cover thumbnail(Cover cover, int size) {
        int bound = Math.max(MIN_SIZE, Math.min(MAX_SIZE, size));
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(cover.data()));
            if (source == null) {
                return cover;
            }
            int width = source.getWidth();
            int height = source.getHeight();
            if (width <= bound && height <= bound) {
                return cover;
            }
            double scale = Math.min((double) bound / width, (double) bound / height);
            int targetWidth = Math.max(1, (int) Math.round(width * scale));
            int targetHeight = Math.max(1, (int) Math.round(height * scale));
            BufferedImage target = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = target.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
            } finally {
                graphics.dispose();
            }
            byte[] jpeg = writeJpeg(target);
            return jpeg.length > 0 && jpeg.length < cover.data().length ? new Cover(jpeg, "image/jpeg") : cover;
        } catch (Exception | LinkageError exception) {
            return cover;
        }
    }

    private static byte[] writeJpeg(BufferedImage image) throws java.io.IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(stream);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.82f);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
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
