package net.b3rt1c.music_streaming_backend.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Runs `ffmpeg ... -af ebur128=peak=true -f null -` on one file and reads the summary. */
public class LoudnessAnalyzer {
    private static final Pattern INTEGRATED = Pattern.compile("^\\s*I:\\s+(-?[0-9.]+|-inf)\\s+LUFS", Pattern.MULTILINE);
    private static final Pattern PEAK = Pattern.compile("^\\s*Peak:\\s+(-?[0-9.]+|-inf)\\s+dBFS", Pattern.MULTILINE);

    public record Result(Double integratedLufs, Double truePeakDb) {
    }

    private final String ffmpeg;

    public LoudnessAnalyzer(String ffmpeg) {
        this.ffmpeg = ffmpeg;
    }

    public Result analyze(Path file, Integer durationSeconds) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(List.of(
            ffmpeg, "-hide_banner", "-nostats", "-threads", "1", "-i", file.toString(),
            "-map", "0:a:0", "-af", "ebur128=peak=true", "-f", "null", "-"
        ));
        builder.redirectErrorStream(true);
        Process process = builder.start();
        byte[] output;
        try (InputStream in = process.getInputStream()) {
            output = in.readAllBytes();
        }
        long timeout = 120 + (durationSeconds == null ? 600 : durationSeconds / 5L);
        if (!process.waitFor(timeout, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IOException("ffmpeg timed out");
        }
        if (process.exitValue() != 0) {
            throw new IOException("ffmpeg exit " + process.exitValue());
        }
        return parse(new String(output, StandardCharsets.UTF_8));
    }

    /** Reads the last "I:" and "Peak:" of the ebur128 summary. Silence (-inf) gives null loudness. */
    public static Result parse(String ffmpegOutput) {
        int summary = ffmpegOutput.lastIndexOf("Summary:");
        String text = summary >= 0 ? ffmpegOutput.substring(summary) : ffmpegOutput;
        return new Result(lastNumber(INTEGRATED, text), lastNumber(PEAK, text));
    }

    private static Double lastNumber(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        String value = null;
        while (matcher.find()) {
            value = matcher.group(1);
        }
        if (value == null || value.equals("-inf")) {
            return null;
        }
        double number = Double.parseDouble(value);
        return Double.isFinite(number) && number > -70 ? number : null;
    }
}
