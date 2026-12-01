package net.b3rt1c.music_streaming_backend.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.annotation.PreDestroy;
import net.b3rt1c.music_streaming_backend.config.LoudnessProperties;
import net.b3rt1c.music_streaming_backend.model.AudioData;
import net.b3rt1c.music_streaming_backend.repository.AudioDataRepository;

/**
 * Analyses the loudness of every track in a single low-priority background thread, one file at a time.
 * Resumable by design: pending rows are the ones without loudness_analyzed_at. Shortest tracks first,
 * so long DJ sets and compilations are analysed last. Audio files are only read.
 */
@Service
public class LoudnessJob {
    private static final Logger log = LoggerFactory.getLogger(LoudnessJob.class);

    private final AudioDataRepository audioDataRepository;
    private final AudioFileService audioFileService;
    private final LoudnessProperties properties;
    private final TransactionTemplate transactions;
    private volatile Thread worker;
    private volatile boolean stopping;

    public LoudnessJob(
            AudioDataRepository audioDataRepository,
            AudioFileService audioFileService,
            LoudnessProperties properties,
            PlatformTransactionManager transactionManager) {
        this.audioDataRepository = audioDataRepository;
        this.audioFileService = audioFileService;
        this.properties = properties;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!properties.isEnabled() || properties.getFfmpeg() == null || properties.getFfmpeg().isBlank()) {
            log.info("Loudness analysis disabled");
            return;
        }
        Thread thread = new Thread(this::run, "loudness-analysis");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        worker = thread;
        thread.start();
    }

    @PreDestroy
    public void stop() {
        stopping = true;
        Thread thread = worker;
        if (thread != null) {
            thread.interrupt();
        }
    }

    private void run() {
        LoudnessAnalyzer analyzer = new LoudnessAnalyzer(properties.getFfmpeg());
        try {
            Thread.sleep(properties.getStartDelayMillis());
            while (!stopping) {
                List<Integer> next = audioDataRepository.findLoudnessPending(PageRequest.of(0, 1));
                if (next.isEmpty()) {
                    Thread.sleep(properties.getIdleMillis());
                    continue;
                }
                analyzeOne(analyzer, next.get(0));
                Thread.sleep(properties.getPauseMillis());
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException unexpected) {
            log.warn("Loudness analysis stopped: {}", unexpected.toString());
        }
    }

    void analyzeOne(LoudnessAnalyzer analyzer, int id) throws InterruptedException {
        AudioData audio = audioDataRepository.findById(id).orElse(null);
        if (audio == null) {
            return;
        }
        LoudnessAnalyzer.Result result = null;
        try {
            Path file = audioFileService.resolveStoredFile(audio.getPath(), audio.getStorageKey(), audio.getExtension());
            if (Files.isReadable(file)) {
                result = analyzer.analyze(file, audio.getDurationSeconds());
            }
        } catch (InterruptedException interrupted) {
            throw interrupted;
        } catch (Exception failure) {
            log.debug("Loudness analysis failed for {}: {}", id, failure.toString());
        }
        LoudnessAnalyzer.Result saved = result;
        transactions.executeWithoutResult(status -> audioDataRepository.findById(id).ifPresent(row -> {
            row.setLoudnessLufs(saved == null ? null : saved.integratedLufs());
            row.setTruePeakDb(saved == null ? null : saved.truePeakDb());
            row.setLoudnessAnalyzedAt(Instant.now());
            audioDataRepository.save(row);
        }));
    }
}
