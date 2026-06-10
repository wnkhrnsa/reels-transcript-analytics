package edu.utem.ftmk.transcriber.util;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * TranscriptionResult
 *
 * Plain data object (POJO) that carries the outcome of a single transcription
 * run through the pipeline.
 *
 * Populated by AudioStreamTranscriber and consumed by TranscriptionFileWriter.
 * Holds the transcribed text, the source Instagram URL, a timestamp, and a
 * status flag so downstream code can distinguish success from partial failure.
 *
 * Package : edu.utem.ftmk.transcriber.util
 * Project : Instagram Audio Transcriber — UTEM FTMK
 */
public class TranscriptionResult {

    // ── Status enum ───────────────────────────────────────────────────────

    /** Represents the outcome status of a transcription attempt. */
    public enum Status {
        /** Transcription completed successfully with text output. */
        SUCCESS,
        /** Transcription ran but produced no output (silent video, etc.). */
        EMPTY,
        /** Transcription failed — errorMessage will contain details. */
        FAILED
    }

    // ── Fields ────────────────────────────────────────────────────────────

    /** The raw transcribed text returned by faster-whisper. */
    private String transcribedText;

    /** The Instagram post URL that was processed. */
    private String sourceUrl;

    /** The direct stream URL extracted by yt-dlp (for reference/debug). */
    private String streamUrl;

    /** Timestamp when the transcription completed. */
    private LocalDateTime completedAt;

    /** Status of the transcription run. */
    private Status status;

    /** Human-readable error message if status is FAILED, otherwise null. */
    private String errorMessage;

    /** Whisper model used for this transcription (for record-keeping). */
    private String modelUsed;

    /** Language code used (e.g. "ms" for Malay). */
    private String languageUsed;

    // ── Constructors ──────────────────────────────────────────────────────

    /** No-arg constructor for manual construction. */
    public TranscriptionResult() {
        this.completedAt = LocalDateTime.now();
        this.status      = Status.FAILED;
    }

    /**
     * Convenience constructor for a successful result.
     *
     * @param transcribedText text output from faster-whisper
     * @param sourceUrl       original Instagram URL
     * @param streamUrl       direct stream URL from yt-dlp
     * @param modelUsed       Whisper model size used
     * @param languageUsed    language code used
     */
    public TranscriptionResult(String transcribedText,
                                String sourceUrl,
                                String streamUrl,
                                String modelUsed,
                                String languageUsed) {
        this.transcribedText = transcribedText;
        this.sourceUrl       = sourceUrl;
        this.streamUrl       = streamUrl;
        this.modelUsed       = modelUsed;
        this.languageUsed    = languageUsed;
        this.completedAt     = LocalDateTime.now();
        this.status = (transcribedText == null || transcribedText.isBlank())
                      ? Status.EMPTY
                      : Status.SUCCESS;
    }

    // ── Getters ───────────────────────────────────────────────────────────

    public String         getTranscribedText() { return transcribedText; }
    public String         getSourceUrl()       { return sourceUrl; }
    public String         getStreamUrl()       { return streamUrl; }
    public LocalDateTime  getCompletedAt()     { return completedAt; }
    public Status         getStatus()          { return status; }
    public String         getErrorMessage()    { return errorMessage; }
    public String         getModelUsed()       { return modelUsed; }
    public String         getLanguageUsed()    { return languageUsed; }

    // ── Setters ───────────────────────────────────────────────────────────

    public void setTranscribedText(String transcribedText) {
        this.transcribedText = transcribedText;
        if (transcribedText == null || transcribedText.isBlank()) {
            this.status = Status.EMPTY;
        } else if (this.status != Status.FAILED) {
            this.status = Status.SUCCESS;
        }
    }

    public void setSourceUrl(String sourceUrl)       { this.sourceUrl = sourceUrl; }
    public void setStreamUrl(String streamUrl)       { this.streamUrl = streamUrl; }
    public void setCompletedAt(LocalDateTime ts)     { this.completedAt = ts; }
    public void setStatus(Status status)             { this.status = status; }
    public void setModelUsed(String modelUsed)       { this.modelUsed = modelUsed; }
    public void setLanguageUsed(String languageUsed) { this.languageUsed = languageUsed; }

    /**
     * Marks this result as FAILED and stores an error message.
     *
     * @param message description of what went wrong
     */
    public void markFailed(String message) {
        this.status       = Status.FAILED;
        this.errorMessage = message;
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    /** @return true only when status is SUCCESS and text is non-blank */
    public boolean isSuccess() {
        return status == Status.SUCCESS
               && transcribedText != null
               && !transcribedText.isBlank();
    }

    /**
     * Formats the completion timestamp as a readable string.
     *
     * @return e.g. "2025-04-03 14:22:05"
     */
    public String getFormattedTimestamp() {
        if (completedAt == null) return "unknown";
        return completedAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    // ── Debug helper ──────────────────────────────────────────────────────

    @Override
    public String toString() {
        return "TranscriptionResult{"
                + "status=" + status
                + ", completedAt=" + getFormattedTimestamp()
                + ", model='" + modelUsed + '\''
                + ", language='" + languageUsed + '\''
                + ", sourceUrl='" + sourceUrl + '\''
                + ", textLength=" + (transcribedText != null ? transcribedText.length() : 0)
                + (errorMessage != null ? ", error='" + errorMessage + '\'' : "")
                + '}';
    }
}
