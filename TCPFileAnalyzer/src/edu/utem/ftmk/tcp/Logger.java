package edu.utem.ftmk.tcp;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDateTime;

/**
 * Logger
 *
 * Handles logging activities for both
 * client and server programs.
 *
 * Log messages are displayed in:
 * - console
 * - log files
 */
public class Logger {

    // Log file name
    private String logFile;

    // Constructor
    public Logger(String logFile) {
        this.logFile = logFile;
    }

    /**
     * Writes log messages to console
     * and log file.
     */
    public void log(String message) {

        String finalMessage =
                "[" + LocalDateTime.now() + "] "
                + message;

        // Display log in console
        System.out.println(finalMessage);

        // Write log into file
        try (PrintWriter writer =
                     new PrintWriter(
                             new FileWriter(logFile, true))) {

            writer.println(finalMessage);

        } catch (IOException e) {

            System.out.println(
                    "Failed to write log file."
            );
        }
    }
}