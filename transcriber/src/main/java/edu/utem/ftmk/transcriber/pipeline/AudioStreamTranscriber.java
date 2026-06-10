package edu.utem.ftmk.transcriber.pipeline;

import edu.utem.ftmk.transcriber.config.TranscriberConfig;
import edu.utem.ftmk.transcriber.env.EnvironmentResolver;
import edu.utem.ftmk.transcriber.exception.TranscriberException;
import edu.utem.ftmk.transcriber.process.ProcessResult;
import edu.utem.ftmk.transcriber.process.ProcessRunner;
import edu.utem.ftmk.transcriber.util.TranscriptionResult;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AudioStreamTranscriber
 *
 * Orchestrates the full pipeline for transcribing audio from an Instagram reel:
 *
 *   Step 1 — Validates that faster-whisper is importable by the resolved Python executable.
 *   Step 2 — Extracts the reel ID from the Instagram URL and builds the output file path.
 *   Step 3 — Creates the output directory if it does not exist.
 *   Step 4 — Invokes yt-dlp to download the reel audio as an MP3 file saved to:
 *               /Users/emalianakasmuri/insta-culinary/<reelId>.mp3
 *   Step 5 — Runs faster-whisper via a Python one-liner to transcribe the saved audio.
 *   Step 6 — Parses the transcription output and returns a TranscriptionResult.
 *
 * Unlike the earlier temp-file approach, downloaded audio files are KEPT on disk
 * so they can be reviewed or re-transcribed without re-downloading from Instagram.
 *
 * ── Dependencies ─────────────────────────────────────────────────────────────
 *   - yt-dlp         : downloads and converts Instagram reel audio to MP3
 *   - faster-whisper : local OpenAI Whisper implementation (pip install faster-whisper)
 *   - ffmpeg         : required by both yt-dlp and faster-whisper for audio processing
 *
 * ── Configuration (via TranscriberConfig) ────────────────────────────────────
 *   - pythonExecutable     : override the Python binary used (optional)
 *   - whisperModel         : Whisper model size, e.g. "base", "small", "medium"
 *   - language             : target language code, e.g. "ms" for Malay (null = auto-detect)
 *   - device               : "cpu" or "cuda"
 *   - computeType          : "int8", "float16", etc.
 *   - ytDlpTimeoutSeconds  : max seconds allowed for the yt-dlp download process
 *   - whisperTimeoutSeconds: max seconds allowed for the transcription process
 *
 * Package : edu.utem.ftmk.transcriber.pipeline
 * Project : Instagram Audio Transcriber — UTEM FTMK
 */
public class AudioStreamTranscriber {

    private static final Logger log = LoggerFactory.getLogger(AudioStreamTranscriber.class);

    /**
     * Absolute path to the directory where downloaded reel audio files are saved.
     * The directory is created automatically if it does not exist.
     * To change the save location, update this constant.
     */
    private static final String OUTPUT_DIR = "C:\\Users\\user\\OneDrive\\SEMESTER 4\\DAD Lab4\\transcriber\\insta-culinary";

    /**
     * Regex pattern to extract the reel ID (or post shortcode) from an Instagram URL.
     *
     * Matches both URL formats:
     *   /reel/ABC123def/   — Reels
     *   /p/ABC123def/      — Regular posts
     *
     * Capture group 1 holds the ID, e.g. "ABC123def".
     */
    private static final Pattern REEL_ID_PATTERN =
        Pattern.compile("/(?:reel|p)/([A-Za-z0-9_-]+)");

    /** Executes external processes (yt-dlp, Python) and captures their output. */
    private final ProcessRunner runner;

    /** Resolves paths to external tools (yt-dlp, Python) on the host system. */
    private final EnvironmentResolver envResolver;

    /** Provides runtime configuration such as model name, language, and timeouts. */
    private final TranscriberConfig config;

    // ── Constructor ───────────────────────────────────────────────────────────

    /**
     * Constructs an AudioStreamTranscriber with its required collaborators.
     *
     * @param runner      shared subprocess executor used to run yt-dlp and Python
     * @param envResolver resolves absolute paths to yt-dlp and Python on this machine
     * @param config      runtime configuration (model, language, timeouts, etc.)
     */
    public AudioStreamTranscriber(ProcessRunner runner,
                                   EnvironmentResolver envResolver,
                                   TranscriberConfig config) {
        this.runner      = runner;
        this.envResolver = envResolver;
        this.config      = config;
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Transcribes the audio of an Instagram reel from its URL.
     *
     * The reel audio is saved to OUTPUT_DIR using the reel ID as the filename,
     * e.g. /Users/emalianakasmuri/insta-culinary/ABC123def.mp3
     *
     * @param instagramUrl the full Instagram reel or post URL
     *                     (e.g. https://www.instagram.com/reel/ABC123def/)
     * @param streamUrl    the direct CDN stream URL previously extracted by
     *                     InstagramStreamExtractor — used for metadata only,
     *                     not for the actual download
     * @return a TranscriptionResult containing the transcribed text, source URLs,
     *         model name, and detected/configured language
     * @throws TranscriberException if any step in the pipeline fails (validation,
     *                              download, or transcription)
     */
    public TranscriptionResult transcribe(String instagramUrl, String streamUrl)
            throws TranscriberException {

        // Reject blank inputs before doing any real work
        validateInputs(instagramUrl, streamUrl);

        // Resolve the Python and yt-dlp executables for this machine
        String pythonPath = resolvePython();
        String ytDlpPath  = envResolver.resolveYtDlp();

        // Log configuration for traceability during debugging
        log.info("Python executable : {}", pythonPath);
        log.info("yt-dlp executable : {}", ytDlpPath);
        log.info("Whisper model     : {}", config.getWhisperModel());
        log.info("Language          : {}", config.getLanguage());
        log.info("Device            : {}", config.getDevice());
        log.info("Compute type      : {}", config.getComputeType());

        // Ensure faster-whisper is importable before wasting time on a download
        validateFasterWhisperInstalled(pythonPath);

        // Derive a clean filename from the Instagram URL
        String reelId     = extractReelId(instagramUrl);
        String outputPath = buildOutputFilePath(reelId);

        // Create /Users/emalianakasmuri/insta-culinary/ if it does not yet exist
        ensureOutputDirectory();

        log.info("Reel ID           : {}", reelId);
        log.info("Output audio file : {}", outputPath);

        // Download the reel audio via yt-dlp and save it to disk
        downloadAudio(ytDlpPath, instagramUrl, outputPath);

        // Run faster-whisper to transcribe the saved audio file
        log.info("Starting transcription (this may take several minutes)...");
        ProcessResult result = runTranscription(pythonPath, outputPath);

        // Parse faster-whisper's stdout into a structured TranscriptionResult
        try {

            return buildTranscriptionResult(
                result,
                instagramUrl,
                streamUrl
            );

        } finally {

            File tempAudio = new File(outputPath);

            if (tempAudio.exists()) {

                boolean deleted = tempAudio.delete();

                log.info("Temporary audio deleted: {}", deleted);

            }
        }
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Returns the Python executable to use for running faster-whisper.
     *
     * If a Python path is explicitly set in TranscriberConfig (e.g. via
     * transcriber.properties), that value takes precedence. Otherwise,
     * EnvironmentResolver scans the system PATH and common install locations
     * to auto-detect a working Python binary.
     *
     * @return absolute or relative path to the Python executable
     * @throws TranscriberException if no Python executable can be resolved
     */
    private String resolvePython() throws TranscriberException {
        String configured = config.getPythonExecutable();
        if (configured != null && !configured.isBlank()) {
            log.debug("Using configured Python: {}", configured);
            return configured;
        }
        return envResolver.resolvePython();
    }

    /**
     * Validates that neither the Instagram URL nor the stream URL is blank.
     *
     * The stream URL is produced by InstagramStreamExtractor. If it is blank,
     * extraction has already failed upstream and transcription cannot proceed.
     *
     * @param instagramUrl the Instagram reel URL provided by the caller
     * @param streamUrl    the CDN stream URL from InstagramStreamExtractor
     * @throws TranscriberException if either value is null or blank
     */
    private void validateInputs(String instagramUrl, String streamUrl)
            throws TranscriberException {
        if (StringUtils.isBlank(instagramUrl)) {
            throw new TranscriberException("Instagram URL must not be blank.");
        }
        if (StringUtils.isBlank(streamUrl)) {
            throw new TranscriberException(
                "Stream URL is blank - InstagramStreamExtractor may have failed."
            );
        }
    }

    /**
     * Extracts the reel ID (shortcode) from an Instagram URL using REEL_ID_PATTERN.
     *
     * Supported URL formats:
     *   https://www.instagram.com/reel/ABC123def/?igsh=xxx  →  ABC123def
     *   https://www.instagram.com/p/ABC123def/              →  ABC123def
     *
     * If neither pattern matches (e.g. an unusual URL structure), the method falls back
     * to sanitizing the full URL into a filesystem-safe string so the pipeline can
     * continue without crashing.
     *
     * @param instagramUrl the full Instagram URL
     * @return the reel ID string, safe for use as a filename
     */
    private String extractReelId(String instagramUrl) {
        Matcher matcher = REEL_ID_PATTERN.matcher(instagramUrl);
        if (matcher.find()) {
            return matcher.group(1);
        }

        // Fallback: strip the scheme and replace all non-alphanumeric characters
        // so the URL can still be used as a filename without causing OS errors
        log.warn("Could not extract reel ID from URL, using sanitized fallback: {}", instagramUrl);
        return instagramUrl
            .replaceAll("https?://", "")
            .replaceAll("[^A-Za-z0-9_-]", "_")
            .replaceAll("_+", "_")       // collapse consecutive underscores
            .replaceAll("^_|_$", "");    // strip leading/trailing underscores
    }

    /**
     * Builds the full output file path for the downloaded audio.
     *
     * Pattern: /Users/emalianakasmuri/insta-culinary/<reelId>.mp3
     *
     * @param reelId the reel ID extracted from the Instagram URL
     * @return the absolute file path where the MP3 will be saved
     */
    private String buildOutputFilePath(String reelId) {
        return OUTPUT_DIR + File.separator + reelId + ".mp3";
    }

    /**
     * Creates the OUTPUT_DIR directory (and any missing parent directories) if
     * it does not already exist.
     *
     * Uses Files.createDirectories() which is a no-op if the directory is
     * already present, making it safe to call on every transcription run.
     *
     * @throws TranscriberException if the directory cannot be created due to
     *                              insufficient permissions or an I/O error
     */
    private void ensureOutputDirectory() throws TranscriberException {
        try {
            Files.createDirectories(Path.of(OUTPUT_DIR));
            log.debug("Output directory ready: {}", OUTPUT_DIR);
        } catch (IOException e) {
            throw new TranscriberException(
                "Failed to create output directory: " + OUTPUT_DIR + " — " + e.getMessage(), e
            );
        }
    }

    /**
     * Verifies that faster-whisper is installed and importable by the given Python executable.
     *
     * Runs: python -c "import faster_whisper"
     *
     * A non-zero exit code means the package is missing or the wrong Python binary
     * is being used. This check runs before the yt-dlp download to fail fast and
     * avoid wasting time downloading a video that cannot be transcribed.
     *
     * @param pythonPath path to the Python executable to test
     * @throws TranscriberException if faster-whisper cannot be imported
     */
    private void validateFasterWhisperInstalled(String pythonPath)
            throws TranscriberException {

        log.debug("Validating faster-whisper installation...");
        List<String> command = Arrays.asList(pythonPath, "-c", "import faster_whisper");
        ProcessResult result = runner.run(30, command);

        if (!result.isSuccess()) {
            throw new TranscriberException(
                "faster-whisper is not installed or not importable by: " + pythonPath
                + "\nInstall it with: pip install faster-whisper"
                + (result.getStderr().isBlank() ? "" : "\nDetails: " + result.getStderr().trim())
            );
        }
        log.debug("faster-whisper is available.");
    }

    /**
     * Downloads the reel audio from Instagram using yt-dlp and saves it as an MP3.
     *
     * yt-dlp command issued:
     *   yt-dlp --extract-audio --audio-format mp3 --output <outputTemplate> <instagramUrl>
     *
     * The --output template uses .%(ext)s instead of .mp3 because yt-dlp first
     * downloads the source format (e.g. .mp4) and then converts it; writing directly
     * to .mp3 would cause a filename collision during the conversion step.
     *
     * The file is kept on disk after this method returns so it can be reviewed
     * or re-transcribed without re-downloading.
     *
     * @param ytDlpPath    path to the yt-dlp executable
     * @param instagramUrl the Instagram reel URL to download from
     * @param outputPath   the expected final path of the saved MP3 file
     * @throws TranscriberException if yt-dlp exits with a non-zero code, or if
     *                              the expected output file is not found after download
     */
    private void downloadAudio(String ytDlpPath,
                                String instagramUrl,
                                String outputPath) throws TranscriberException {

        log.info("--- Downloading audio via yt-dlp ---");

        // Use %(ext)s so yt-dlp can manage the intermediate file extension
        // during the audio extraction and conversion process
        String outputTemplate = outputPath.replace(".mp3", ".%(ext)s");

        List<String> command = Arrays.asList(
            ytDlpPath,
            "--ffmpeg-location", "C:\\Users\\user\\AppData\\Local\\Microsoft\\WinGet\\Packages\\yt-dlp.FFmpeg_Microsoft.Winget.Source_8wekyb3d8bbwe\\ffmpeg-N-123778-g3b55818764-win64-gpl\\bin\\ffmpeg.exe",
            "--extract-audio",          // strip video stream, keep audio only
            "--audio-format", "mp3",    // convert audio to MP3
            "--output", outputTemplate, // save to insta-culinary/<reelId>.mp3
            instagramUrl
        );

        ProcessResult result = runner.run(config.getYtDlpTimeoutSeconds(), command);

        if (!result.isSuccess()) {
            throw new TranscriberException(
                "yt-dlp audio download failed (exit code " + result.getExitCode() + ")"
                + (result.getStderr().isBlank() ? "" : "\n" + result.getStderr().trim())
            );
        }

        // Confirm the file actually exists — yt-dlp can exit 0 but still fail silently
        File outputFile = new File(outputPath);
        if (!outputFile.exists()) {
            throw new TranscriberException(
                "yt-dlp completed but audio file was not found at: " + outputPath
            );
        }

        log.info("Audio saved to: {} ({} bytes)", outputPath, outputFile.length());
    }

    /**
     * Runs faster-whisper on the given audio file via a Python one-liner.
     *
     * Delegates to buildPythonScript() for the actual script content and
     * passes it to Python via the -c flag.
     *
     * @param pythonPath    path to the Python executable
     * @param audioFilePath absolute path to the MP3 file to transcribe
     * @return the raw ProcessResult containing stdout (transcription) and stderr
     * @throws TranscriberException if the process cannot be started
     */
    private ProcessResult runTranscription(String pythonPath, String audioFilePath)
            throws TranscriberException {

        String pythonScript = buildPythonScript(audioFilePath);
        log.debug("Python script:\n{}", pythonScript);

        List<String> command = Arrays.asList(pythonPath, "-c", pythonScript);
        return runner.run(config.getWhisperTimeoutSeconds(), command);
    }

    /**
     * Builds the Python one-liner that loads a WhisperModel and transcribes the audio.
     *
     * Output written to stdout (captured by ProcessRunner):
     *   Line 1   : "Detected language: ms (probability: 0.98)"
     *   Line 2..N: transcribed text segments, one per line
     *
     * Backslashes and double quotes in audioFilePath are escaped to prevent the
     * path from breaking the Python string literal — important on Windows where
     * paths contain backslashes (e.g. C:\\Users\\...).
     *
     * @param audioFilePath absolute path to the MP3 audio file
     * @return a single-line Python script string ready to pass to python -c
     */
    private String buildPythonScript(String audioFilePath) {

        String safePath = audioFilePath.replace("\\", "\\\\");

        String lang = config.getLanguage();
        String langParam =
            (lang == null || lang.isBlank()) ? "None" : "'" + lang + "'";

        return
            "from faster_whisper import WhisperModel; "
          + "model = WhisperModel("
          + "'" + config.getWhisperModel() + "', "
          + "device='" + config.getDevice() + "', "
          + "compute_type='" + config.getComputeType() + "'"
          + "); "
          + "segments, info = model.transcribe("
          + "'" + safePath + "', "
          + "language=" + langParam + ", "
          + "beam_size=5"
          + "); "
          + "print(f'Detected language: {info.language} "
          + "(probability: {info.language_probability:.2f})'); "
          + "[print(segment.text.strip()) for segment in segments]";
    }

    /**
     * Parses the stdout from faster-whisper into a structured TranscriptionResult.
     *
     * Expected stdout format:
     *   Detected language: ms (probability: 0.98)
     *   Boleh ke kalau nak buat nasi lemak tanpa santan?
     *   Sebenarnya boleh, tapi rasa dia memang lain sikit.
     *   ...
     *
     * Lines beginning with "Detected language:" are separated from the transcribed
     * text lines. An empty transcription is allowed (logged as a warning) since
     * some reels may have very quiet or non-speech audio.
     *
     * @param result       the raw process output from runTranscription()
     * @param instagramUrl original Instagram URL (stored in TranscriptionResult)
     * @param streamUrl    CDN stream URL (stored in TranscriptionResult)
     * @return a fully populated TranscriptionResult
     * @throws TranscriberException if faster-whisper exited with a non-zero code
     */
    private TranscriptionResult buildTranscriptionResult(ProcessResult result,
                                                          String instagramUrl,
                                                          String streamUrl)
            throws TranscriberException {

        if (!result.isSuccess()) {
            throw new TranscriberException(
                "faster-whisper exited with code " + result.getExitCode()
                + buildWhisperErrorHint(result.getStderr())
            );
        }

        String rawOutput        = result.getStdout().trim();
        String transcribedText  = extractTranscribedText(rawOutput);
        String detectedLanguage = extractDetectedLanguage(rawOutput);

        log.info("Detected language info : {}", detectedLanguage);
        log.info("Transcribed text length: {} characters",
                 transcribedText != null ? transcribedText.length() : 0);

        if (StringUtils.isBlank(transcribedText)) {
            log.warn("Transcription produced no text - audio may be silent or inaudible.");
        }

        return new TranscriptionResult(
            transcribedText,
            instagramUrl,
            streamUrl,
            config.getWhisperModel(),
            config.getLanguage()
        );
    }

    /**
     * Extracts only the transcribed speech lines from faster-whisper's raw stdout.
     *
     * Filters out the "Detected language:" header line and blank lines, then
     * joins the remaining lines with newline separators.
     *
     * @param rawOutput the full stdout string from the faster-whisper process
     * @return the transcribed text, or an empty string if there is no speech output
     */
    private String extractTranscribedText(String rawOutput) {
        if (StringUtils.isBlank(rawOutput)) return "";
        String[] lines = rawOutput.split("\\r?\\n");
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            if (line.startsWith("Detected language:")) continue; // skip the header line
            if (!line.isBlank()) {
                if (text.length() > 0) text.append("\n");
                text.append(line.trim());
            }
        }
        return text.toString();
    }

    /**
     * Extracts the "Detected language: ..." line from faster-whisper's stdout.
     *
     * Returns "unknown" if the line is not present, which can happen if
     * faster-whisper exits early or produces unexpected output.
     *
     * @param rawOutput the full stdout string from the faster-whisper process
     * @return the detected language line, or "unknown"
     */
    private String extractDetectedLanguage(String rawOutput) {
        if (StringUtils.isBlank(rawOutput)) return "unknown";
        for (String line : rawOutput.split("\\r?\\n")) {
            if (line.startsWith("Detected language:")) return line.trim();
        }
        return "unknown";
    }

    /**
     * Builds a human-readable error hint from faster-whisper's stderr output.
     *
     * Scans for known error keywords and maps them to actionable guidance.
     * Falls back to including the raw stderr if no known pattern is matched,
     * so developers always have something useful to inspect.
     *
     * @param stderr the stderr string captured from the faster-whisper process
     * @return a formatted hint string to append to the exception message,
     *         or an empty string if stderr is blank
     */
    private String buildWhisperErrorHint(String stderr) {
        if (StringUtils.isBlank(stderr)) return "";
        String lower = stderr.toLowerCase();
        if (lower.contains("no module named"))
        	return "\nfaster-whisper module not found. Run: pip install faster-whisper";
        if (lower.contains("ffmpeg"))
        	return "\nffmpeg error. Ensure ffmpeg is installed.";
        if (lower.contains("out of memory"))
        	return "\nOut of memory. Switch to a smaller model in TranscriberConfig.";
        if (lower.contains("no such file"))
        	return "\nAudio file not found. The yt-dlp download may have failed.";
        return "\nfaster-whisper stderr: " + stderr.trim();
    }
}
