package edu.utem.ftmk.transcriber.exception;

/**
 * TranscriberException
 *
 * Custom checked exception for the transcription pipeline.
 * Wraps all recoverable errors with a meaningful message so App.java
 * can report exactly which stage failed (e.g. yt-dlp extraction,
 * faster-whisper transcription, file writing).
 *
 * Usage:
 *   throw new TranscriberException("yt-dlp failed: non-zero exit code 1");
 *   throw new TranscriberException("Whisper not found", cause);
 *
 * Package : edu.utem.ftmk.transcriber.exception
 * Project : Instagram Audio Transcriber — UTEM FTMK
 */
public class TranscriberException extends Exception {

    private static final long serialVersionUID = 1L;

    /**
     * Constructs a TranscriberException with a descriptive message.
     *
     * @param message human-readable description of what went wrong
     */
    public TranscriberException(String message) {
        super(message);
    }

    /**
     * Constructs a TranscriberException wrapping an underlying cause.
     *
     * @param message human-readable description of what went wrong
     * @param cause   the original exception that triggered this failure
     */
    public TranscriberException(String message, Throwable cause) {
        super(message, cause);
    }
}
