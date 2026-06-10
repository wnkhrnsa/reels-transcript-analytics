package edu.utem.ftmk.transcriber.process;

import edu.utem.ftmk.transcriber.exception.TranscriberException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.util.List;
import java.util.concurrent.*;

/**
 * Runs external OS processes with timeout, real-time logging, and output capture.
 *
 * Package : edu.utem.ftmk.transcriber.process
 * Project : Instagram Audio Transcriber - UTEM FTMK
 */
public class ProcessRunner {

    private static final Logger log = LoggerFactory.getLogger(ProcessRunner.class);

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------

    /**
     * Run a command with a custom timeout (seconds) and return a ProcessResult.
     *
     * Signature: run(timeoutSeconds, command) — matches AudioStreamTranscriber calls.
     *
     * The timeout is intentionally generous (set via TranscriberConfig):
     *   - faster-whisper downloads the model on first run (~150–900 MB)
     *   - A 1.2 GHz Intel Core i7 with no GPU processes ~1 min audio per 1–2 min
     */
    public ProcessResult run(long timeoutSeconds, List<String> command)
            throws TranscriberException {

        log.info("Launching process (timeout={}s): {}", timeoutSeconds,
                 String.join(" ", command));

        ProcessBuilder pb = new ProcessBuilder(command);
        pb.environment().putAll(getEnhancedEnvironment());
        pb.redirectErrorStream(false); // keep stdout and stderr separate

        Process process;
        try {
            process = pb.start();
        } catch (IOException e) {
            throw new TranscriberException(
                    "Failed to start process: " + command.get(0), e);
        }

        // Capture stdout and stderr on background daemon threads.
        // This prevents pipe-buffer deadlocks when the process produces large output.
        StringBuilder stdoutBuf = new StringBuilder();
        StringBuilder stderrBuf = new StringBuilder();

        Future<?> stdoutFuture = captureStream(process.getInputStream(), stdoutBuf, false);
        Future<?> stderrFuture = captureStream(process.getErrorStream(),  stderrBuf, true);

        boolean finished;
        try {
            finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            throw new TranscriberException(
                    "Process interrupted: " + command.get(0), e);
        }

        // Let stream-reader threads flush any remaining buffered output.
        waitForFuture(stdoutFuture);
        waitForFuture(stderrFuture);

        if (!finished) {
            process.destroyForcibly();
            throw new TranscriberException(
                    "Process timed out after " + timeoutSeconds + "s: " + command.get(0));
        }

        int    exitCode = process.exitValue();
        String stdout   = stdoutBuf.toString().trim();
        String stderr   = stderrBuf.toString().trim();

        log.debug("Process finished — exit code: {}", exitCode);

        // faster-whisper prints normal progress (model load, segment timestamps)
        // to stderr.  Log at DEBUG so it appears in Eclipse console without
        // being mistaken for an error.
        if (!stderr.isEmpty()) {
            log.debug("Process stderr:\n{}", stderr);
        }

        return new ProcessResult(stdout, stderr, exitCode);
    }

    // -----------------------------------------------------------------------
    // Private helpers
    // -----------------------------------------------------------------------

    /**
     * Reads all lines from {@code stream} into {@code buffer} on a daemon thread.
     * stderr lines are also forwarded to SLF4J at DEBUG level so you can watch
     * faster-whisper / yt-dlp progress live in the Eclipse console.
     */
    private Future<?> captureStream(InputStream stream,
                                    StringBuilder buffer,
                                    boolean isStderr) {

        ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, isStderr ? "stderr-reader" : "stdout-reader");
            t.setDaemon(true);
            return t;
        });

        Future<?> future = exec.submit(() -> {
            try (BufferedReader reader =
                         new BufferedReader(new InputStreamReader(stream))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    buffer.append(line).append(System.lineSeparator());
                    if (isStderr) {
                        log.debug("[proc] {}", line);
                    }
                }
            } catch (IOException e) {
                log.warn("Stream read error: {}", e.getMessage());
            }
        });

        exec.shutdown();
        return future;
    }

    private void waitForFuture(Future<?> future) {
        try {
            future.get(10, TimeUnit.SECONDS);
        } catch (TimeoutException | InterruptedException | ExecutionException e) {
            // Non-fatal — stream reader may have already finished.
        }
    }

    /**
     * Returns an environment map that merges the current process environment
     * with common Python / conda / Homebrew / ffmpeg install paths.
     *
     * Eclipse launched as a GUI app does NOT inherit the full shell PATH,
     * so without this injection Java cannot find python, ffmpeg, or yt-dlp.
     */
    private java.util.Map<String, String> getEnhancedEnvironment() {
        java.util.Map<String, String> env =
                new java.util.HashMap<>(System.getenv());

        String existingPath = env.getOrDefault("PATH", "");
        String user         = System.getProperty("user.name");
        String home         = System.getProperty("user.home");

        String extraPaths = String.join(File.pathSeparator,
                // macOS — Homebrew (Apple Silicon & Intel) + Anaconda/Miniconda
                "/opt/homebrew/bin",
                "/opt/homebrew/sbin",
                "/usr/local/bin",
                "/usr/local/sbin",
                "/Users/" + user + "/anaconda3/bin",
                "/Users/" + user + "/miniconda3/bin",
                "/Users/" + user + "/opt/anaconda3/bin",
                // Windows — common Python 3.11 install locations
                home + "\\AppData\\Local\\Programs\\Python\\Python311",
                home + "\\AppData\\Local\\Programs\\Python\\Python311\\Scripts",
                home + "\\AppData\\Roaming\\Python\\Python311\\Scripts",
                "C:\\Python311",
                "C:\\Python311\\Scripts",
                // Standard UNIX system dirs
                "/usr/bin",
                "/bin"
        );

        env.put("PATH", extraPaths + File.pathSeparator + existingPath);
        return env;
    }
}
