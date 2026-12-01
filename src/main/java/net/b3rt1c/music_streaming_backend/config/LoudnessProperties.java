package net.b3rt1c.music_streaming_backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Getter;
import lombok.Setter;

/** Background loudness analysis with ffmpeg (ebur128). Files are only read. */
@Component
@ConfigurationProperties(prefix = "app.loudness")
@Getter
@Setter
public class LoudnessProperties {
    private boolean enabled = true;
    /** ffmpeg executable; blank or missing disables the job. */
    private String ffmpeg = "ffmpeg";
    /** Pause between two analyses, to keep the machine responsive. */
    private long pauseMillis = 1500;
    /** Wait before looking again when nothing is pending (new uploads). */
    private long idleMillis = 600_000;
    /** Wait before the first analysis after start-up. */
    private long startDelayMillis = 60_000;
}
