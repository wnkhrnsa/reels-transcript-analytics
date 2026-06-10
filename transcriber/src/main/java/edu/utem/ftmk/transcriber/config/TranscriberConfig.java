package edu.utem.ftmk.transcriber.config;

/**
 * TranscriberConfig
 *
 * Centralises all configurable settings for the transcription pipeline.
 * Default values are tuned for Malay/English code-switching content
 * (e.g. Khairul Aming Instagram videos).
 *
 * Callers may use the builder-style setters to override defaults before
 * passing the config instance to other pipeline classes.
 *
 * Package : edu.utem.ftmk.transcriber.config
 * Project : Instagram Audio Transcriber — UTEM FTMK
 */
public class TranscriberConfig {

    // ── Whisper settings ──────────────────────────────────────────────────

    /**
     * faster-whisper model size.
     * Supported values: tiny, base, small, medium, large-v2, large-v3
     * Recommendation: "medium" for good Malay accuracy; "base" for speed.
     */
    private String whisperModel = "medium";

    /**
     * BCP-47 language code passed to faster-whisper.
     * "ms" = Malay. faster-whisper also handles Malay/English code-switching
     * reasonably well when set to "ms".
     */
    private String language = "ms";

    /**
     * Compute type for faster-whisper inference.
     * "int8" runs on CPU without a GPU; use "float16" if CUDA is available.
     */
    private String computeType = "int8";

    /**
     * Device for faster-whisper: "cpu" or "cuda".
     */
    private String device = "cpu";
    private String pythonExecutable = null; // null = auto-detect via EnvironmentResolver


    // ── Output settings ───────────────────────────────────────────────────

    /**
     * Directory where .txt transcription files are written.
     * Defaults to a "transcriptions" folder in the current working directory.
     */
    private String outputDirectory = "transcriptions";

    /**
     * File encoding for the output .txt file.
     */
    private String outputEncoding = "UTF-8";

    // ── Process timeout settings ──────────────────────────────────────────

    /**
     * Maximum time in seconds to wait for yt-dlp stream URL extraction.
     * Increase if Instagram responses are slow.
     */
    private int ytDlpTimeoutSeconds = 60;

    /**
     * Maximum time in seconds to wait for faster-whisper transcription.
     * Longer videos or larger models need more time.
     */
    private int whisperTimeoutSeconds = 600;
    private int maxThreads = 4;

    // ── Constructor ───────────────────────────────────────────────────────

    /** Creates a TranscriberConfig with sensible defaults. */
    public TranscriberConfig() {
        // defaults set via field initialisers above
    }

    // ── Getters ───────────────────────────────────────────────────────────

    public String getWhisperModel()         { return whisperModel; }
    public String getLanguage()             { return language; }
    public String getComputeType()          { return computeType; }
    public String getDevice()               { return device; }
    public String getOutputDirectory()      { return outputDirectory; }
    public String getOutputEncoding()       { return outputEncoding; }
    public int    getYtDlpTimeoutSeconds()  { return ytDlpTimeoutSeconds; }
    public int    getWhisperTimeoutSeconds(){ return whisperTimeoutSeconds; }
    public String getPythonExecutable() { return pythonExecutable; }
    public int getMaxThreads() {
        return maxThreads;
    }

    // ── Setters (builder-style) ───────────────────────────────────────────

    public TranscriberConfig setWhisperModel(String whisperModel) {
        this.whisperModel = whisperModel;
        return this;
    }

    public TranscriberConfig setLanguage(String language) {
        this.language = language;
        return this;
    }

    public TranscriberConfig setComputeType(String computeType) {
        this.computeType = computeType;
        return this;
    }

    public TranscriberConfig setDevice(String device) {
        this.device = device;
        return this;
    }

    public TranscriberConfig setOutputDirectory(String outputDirectory) {
        this.outputDirectory = outputDirectory;
        return this;
    }

    public TranscriberConfig setOutputEncoding(String outputEncoding) {
        this.outputEncoding = outputEncoding;
        return this;
    }

    public TranscriberConfig setYtDlpTimeoutSeconds(int ytDlpTimeoutSeconds) {
        this.ytDlpTimeoutSeconds = ytDlpTimeoutSeconds;
        return this;
    }

    public TranscriberConfig setWhisperTimeoutSeconds(int whisperTimeoutSeconds) {
        this.whisperTimeoutSeconds = whisperTimeoutSeconds;
        return this;
    }
    
    public TranscriberConfig setPythonExecutable(String pythonExecutable) {
        this.pythonExecutable = pythonExecutable;
        return this;
    }
    
    public TranscriberConfig setMaxThreads(int maxThreads) {
        this.maxThreads = maxThreads;
        return this;
    }
    // ── Debug helper ──────────────────────────────────────────────────────

    @Override
    public String toString() {
        return "TranscriberConfig{"
                + "whisperModel='" + whisperModel + '\''
                + ", language='" + language + '\''
                + ", computeType='" + computeType + '\''
                + ", device='" + device + '\''
                + ", outputDirectory='" + outputDirectory + '\''
                + ", outputEncoding='" + outputEncoding + '\''
                + ", ytDlpTimeoutSeconds=" + ytDlpTimeoutSeconds
                + ", whisperTimeoutSeconds=" + whisperTimeoutSeconds
                + '}';
    }
}
