package edu.utem.ftmk.tcp;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * FileAnalyzer
 *
 * Handles transcript file analysis.
 *
 * The analysis includes:
 * - number of tokens
 * - number of sentences
 * - file size in MB
 * - date created
 * - date modified
 */
public class FileAnalyzer {

    /**
     * Analyzes the selected transcript file
     * and returns the analysis result.
     */
    public AnalysisResult analyze(String filePath)
            throws IOException {

        // Create file object
        File file = new File(filePath);

        // Read file content
        String content =
                Files.readString(file.toPath());

        // Count number of tokens
        int tokenCount =
                content.split("\\s+").length;

        // Count number of sentences
        int sentenceCount =
                content.split("[.!?]+").length;

        // Calculate file size in MB
        double fileSizeMB =
                Math.round(
                        (file.length()
                                / (1024.0 * 1024.0))
                                * 1000.0
                ) / 1000.0;

        // Read file attributes
        BasicFileAttributes attributes =
                Files.readAttributes(
                        Path.of(filePath),
                        BasicFileAttributes.class
                );

        // Date and time format
        DateTimeFormatter formatter =
                DateTimeFormatter.ofPattern(
                        "yyyy-MM-dd HH:mm:ss"
                );

        // Get file creation date
        String dateCreated =
                attributes.creationTime()
                        .toInstant()
                        .atZone(
                                ZoneId.systemDefault()
                        )
                        .format(formatter);

        // Get last modified date
        String dateModified =
                attributes.lastModifiedTime()
                        .toInstant()
                        .atZone(
                                ZoneId.systemDefault()
                        )
                        .format(formatter);

        // Return analysis result object
        return new AnalysisResult(
                tokenCount,
                sentenceCount,
                fileSizeMB,
                dateCreated,
                dateModified
        );
    }
}