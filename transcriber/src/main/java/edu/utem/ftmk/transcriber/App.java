package edu.utem.ftmk.transcriber;

import edu.utem.ftmk.transcriber.config.TranscriberConfig;
import edu.utem.ftmk.transcriber.env.EnvironmentResolver;
import edu.utem.ftmk.transcriber.exception.TranscriberException;
import edu.utem.ftmk.transcriber.pipeline.AudioStreamTranscriber;
import edu.utem.ftmk.transcriber.pipeline.InstagramStreamExtractor;
import edu.utem.ftmk.transcriber.process.ProcessRunner;
import edu.utem.ftmk.transcriber.util.TranscriptionFileWriter;
import edu.utem.ftmk.transcriber.util.TranscriptionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
/**
 * App
 *
 * Entry point for the Instagram Audio Transcriber.
 *
 * ── How to run ────────────────────────────────────────────────────────────
 *
 * Option 1 — Hard-code the URL (recommended during development):
 *   Set INSTAGRAM_URL constant below and run App.java directly from Eclipse.
 *
 * Option 2 — Pass as a command-line argument:
 *   java -jar transcriber-1.0.0-SNAPSHOT.jar https://www.instagram.com/reel/...
 *
 * Option 3 — Eclipse Run Configuration:
 *   Run > Run Configurations > Arguments tab > Program arguments:
 *     https://www.instagram.com/reel/...
 *
 * ── Pipeline ──────────────────────────────────────────────────────────────
 *
 *   App
 *    ├─ TranscriberConfig         load settings (model, language, output dir)
 *    ├─ EnvironmentResolver       resolve python / yt-dlp / ffmpeg paths
 *    ├─ ProcessRunner             shared subprocess executor
 *    ├─ InstagramStreamExtractor  yt-dlp → direct stream URL
 *    ├─ AudioStreamTranscriber    faster-whisper → TranscriptionResult
 *    └─ TranscriptionFileWriter   TranscriptionResult → .txt file
 *
 * Package : edu.utem.ftmk.transcriber
 * Project : Instagram Audio Transcriber — UTEM FTMK
 */
public class App {

    private static final Logger log = LoggerFactory.getLogger(App.class);

    // ─────────────────────────────────────────────────────────────────────
    // ★  SPECIFY YOUR INSTAGRAM URL HERE (for development / quick testing)
    // ─────────────────────────────────────────────────────────────────────
    private static final List<String> INSTAGRAM_URLS = List.of(
    	    "https://www.instagram.com/reel/CO6oY2-J0sm/?igsh=amg4MDVzOXhkNHF5",
    	    "https://www.instagram.com/reel/DApSZI-y0tV/?igsh=cmVybnFzcXprMTBs",
    	    "https://www.instagram.com/reel/DRLleWzk946/?igsh=cGdtNWpnMWgwODNz",
    	    "https://www.instagram.com/reel/CuunyS8gS2d/?igsh=MTRuM3FtaDliZ3ZlMA==",
    	    "https://www.instagram.com/reel/CVEkI-MjIHQ/?igsh=MWRhbjZybHB5bTlkZw=="
    	);
    // ─────────────────────────────────────────────────────────────────────

    public static void main(String[] args) {
    	
        // ── 1. Resolve the Instagram URL ──────────────────────────────────
    	log.info("=== Instagram Audio Transcriber — UTEM FTMK ===");


        // ── 2. Build shared components ────────────────────────────────────
        TranscriberConfig   config      = buildConfig();
        ExecutorService executor = Executors.newFixedThreadPool(config.getMaxThreads());
        AtomicInteger completed = new AtomicInteger(0);
        AtomicInteger failed = new AtomicInteger(0);

        int totalTasks = INSTAGRAM_URLS.size();
        EnvironmentResolver envResolver = new EnvironmentResolver();
        ProcessRunner       runner      = new ProcessRunner();   // no-arg constructor

        log.info("Config     : {}", config);

        // ── 3. Run the pipeline ───────────────────────────────────────────

        	for (String instagramUrl : INSTAGRAM_URLS) {

        	    executor.submit(() -> {

        	        try {

        	            log.info("Processing URL : {}", instagramUrl);
        	            log.info("THREAD : {}", Thread.currentThread().getName());
        	            InstagramStreamExtractor extractor =
        	                    new InstagramStreamExtractor(runner, envResolver, config);

        	            String streamUrl = extractor.extract(instagramUrl);

        	            AudioStreamTranscriber transcriber =
        	                    new AudioStreamTranscriber(runner, envResolver, config);

        	            TranscriptionResult result =
        	                    transcriber.transcribe(instagramUrl, streamUrl);

        	            TranscriptionFileWriter writer =
        	                    new TranscriptionFileWriter(config);

        	            File outputFile = writer.write(result);

        	            log.info("SUCCESS : {}", outputFile.getAbsolutePath());
        	            
        	            int done = completed.incrementAndGet();

        	            int pending = totalTasks - (done + failed.get());

        	            log.info(
        	            	    "\n"
        	            	    + "============= PROGRESS =============\n"
        	            	    + "Completed : {}/{}\n"
        	            	    + "Failed    : {}\n"
        	            	    + "Pending   : {}\n"
        	            	    + "====================================",
        	            	    done,
        	            	    totalTasks,
        	            	    failed.get(),
        	            	    pending
        	            	);

        	        } catch (Exception e) {

        	            log.error("FAILED for URL: {}", instagramUrl, e);
        	            
        	            int fail = failed.incrementAndGet();

        	            int pending = totalTasks - (completed.get() + fail);

        	            log.info(
        	            	    "\n"
        	            	    + "============= PROGRESS =============\n"
        	            	    + "Completed : {}/{}\n"
        	            	    + "Failed    : {}\n"
        	            	    + "Pending   : {}\n"
        	            	    + "====================================",
        	            	    completed.get(),
        	            	    totalTasks,
        	            	    fail,
        	            	    pending
        	            	);

        	        }

        	    });
        	   
        	}
        	
        	executor.shutdown();

    	    try {

    	        if (!executor.awaitTermination(1, TimeUnit.HOURS)) {

    	            executor.shutdownNow();

    	        }

    	    } catch (InterruptedException e) {

    	        executor.shutdownNow();
    	        Thread.currentThread().interrupt();
    	    }
        }
	


    // ── Private helpers ───────────────────────────────────────────────────

    /**
     * Resolves the Instagram URL in priority order:
     *   1. Command-line argument (args[0])
     *   2. INSTAGRAM_URL constant defined above
     */
    

    /**
     * Builds a TranscriberConfig with project defaults.
     *
     * ── Model choice guide ─────────────────────────────────────────────
     *   tiny   — fastest,  lowest accuracy
     *   base   — fast,     acceptable for clear audio
     *   small  — balanced  (good starting point for testing)
     *   medium — slower,   best Malay accuracy        ← default
     *   large  — slowest,  highest accuracy (needs more RAM)
     * ──────────────────────────────────────────────────────────────────
     */
    private static TranscriberConfig buildConfig() {
        return new TranscriberConfig()
                .setPythonExecutable("python")
                .setWhisperModel("medium")   // change to "small" for faster testing
                .setLanguage("ms")           // "ms" = Malay; null = auto-detect
                .setDevice("cpu")
                .setComputeType("int8")
                .setOutputDirectory("transcriptions")
                .setOutputEncoding("UTF-8")
                .setYtDlpTimeoutSeconds(60)
                .setWhisperTimeoutSeconds(1800)  // 30 min — allows model download + transcription
        		.setMaxThreads(4);
    }

    /** Prints usage instructions to stdout. */
    private static void printUsage() {
        System.out.println();
        System.out.println("Usage:");
        System.out.println("  Option 1 — Edit INSTAGRAM_URL constant in App.java and run from Eclipse.");
        System.out.println("  Option 2 — java -jar transcriber-1.0.0-SNAPSHOT.jar <instagram-url>");
        System.out.println();
        System.out.println("Example:");
        System.out.println("  java -jar transcriber-1.0.0-SNAPSHOT.jar https://www.instagram.com/reel/ABC123/");
        System.out.println();
    }
}
