package edu.utem.ftmk.transcriber.util;

import edu.utem.ftmk.transcriber.config.TranscriberConfig;
import edu.utem.ftmk.transcriber.exception.TranscriberException;
import org.apache.commons.io.FileUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.time.format.DateTimeFormatter;

/**
 * TranscriptionFileWriter
 *
 * Writes a completed TranscriptionResult to a UTF-8 encoded .txt file in
 * the output directory declared in TranscriberConfig.
 *
 * Output file name format:
 *   transcription_<yyyyMMdd_HHmmss>.txt
 *
 * File content format:
 *   Line 1  : Source URL
 *   Line 2  : Stream URL
 *   Line 3  : Completed timestamp
 *   Line 4  : Model and language used
 *   Line 5  : blank separator
 *   Line 6+ : transcribed text
 *
 * The output directory is created automatically if it does not exist.
 *
 * Package : edu.utem.ftmk.transcriber.util
 * Project : Instagram Audio Transcriber — UTEM FTMK
 */
public class TranscriptionFileWriter {

    private static final Logger log = LoggerFactory.getLogger(TranscriptionFileWriter.class);

    private static final DateTimeFormatter FILE_TS_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final TranscriberConfig config;

    /**
     * Constructs a TranscriptionFileWriter.
     *
     * @param config provides the output directory path and file encoding
     */
    public TranscriptionFileWriter(TranscriberConfig config) {
        this.config = config;
    }

    // ── Public API ────────────────────────────────────────────────────────

    /**
     * Writes the transcription result to a .txt file.
     *
     * @param result a completed TranscriptionResult (status SUCCESS or EMPTY)
     * @return the File that was written
     * @throws TranscriberException if the result is null, failed, or the
     *                              file cannot be written to disk
     */
    public File write(TranscriptionResult result) throws TranscriberException {

        validateResult(result);

        File outputDir  = ensureOutputDirectory();
        File outputFile = buildOutputFile(outputDir, result);
        String content  = buildFileContent(result);

        try {
            FileUtils.writeStringToFile(
                outputFile,
                content,
                Charset.forName(config.getOutputEncoding())
            );
        } catch (IOException e) {
            throw new TranscriberException(
                "Failed to write transcription file: " + outputFile.getAbsolutePath()
                + " — " + e.getMessage(), e
            );
        }

        log.info("Transcription saved to: {}", outputFile.getAbsolutePath());
        return outputFile;
    }

    // ── Private helpers ───────────────────────────────────────────────────

    /**
     * Validates that the result is in a writable state.
     */
    private void validateResult(TranscriptionResult result) throws TranscriberException {
        if (result == null) {
            throw new TranscriberException("TranscriptionResult is null — nothing to write.");
        }
        if (result.getStatus() == TranscriptionResult.Status.FAILED) {
            throw new TranscriberException(
                "Cannot write a FAILED transcription result. Error: "
                + result.getErrorMessage()
            );
        }
    }

    /**
     * Ensures the output directory exists, creating it if necessary.
     *
     * @return the output directory as a File
     * @throws TranscriberException if the directory cannot be created
     */
    private File ensureOutputDirectory() throws TranscriberException {
        File dir = new File(config.getOutputDirectory());
        if (!dir.exists()) {
            boolean created = dir.mkdirs();
            if (!created) {
                throw new TranscriberException(
                    "Could not create output directory: " + dir.getAbsolutePath()
                );
            }
            log.info("Created output directory: {}", dir.getAbsolutePath());
        }
        return dir;
    }

    /**
     * Builds the output .txt File using a timestamp-based filename.
     */
    private File buildOutputFile(File outputDir, TranscriptionResult result) {
        String timestamp = result.getCompletedAt() != null
                ? result.getCompletedAt().format(FILE_TS_FORMAT)
                : "unknown";
        String filename  = "transcription_" + timestamp + ".txt";
        return new File(outputDir, filename);
    }

    /**
     * Builds the full text content written to the .txt file.
     * Includes a metadata header followed by the transcribed text.
     */
    private String buildFileContent(TranscriptionResult result) {
        String lineSep = System.lineSeparator();
        StringBuilder sb = new StringBuilder();

        sb.append("=== Instagram Audio Transcription ===").append(lineSep);
        sb.append("Source URL   : ").append(orBlank(result.getSourceUrl())).append(lineSep);
        sb.append("Stream URL   : ").append(orBlank(result.getStreamUrl())).append(lineSep);
        sb.append("Completed At : ").append(result.getFormattedTimestamp()).append(lineSep);
        sb.append("Model        : ").append(orBlank(result.getModelUsed())).append(lineSep);
        sb.append("Language     : ").append(orBlank(result.getLanguageUsed())).append(lineSep);
        sb.append("Status       : ").append(result.getStatus()).append(lineSep);
        sb.append("=====================================").append(lineSep);
        sb.append(lineSep);

        if (result.getStatus() == TranscriptionResult.Status.EMPTY) {
            sb.append("[No speech detected in the audio]").append(lineSep);
        } else {
            sb.append(result.getTranscribedText()).append(lineSep);
        }

        return sb.toString();
    }

    private static String orBlank(String s) {
        return s != null ? s : "";
    }
}
