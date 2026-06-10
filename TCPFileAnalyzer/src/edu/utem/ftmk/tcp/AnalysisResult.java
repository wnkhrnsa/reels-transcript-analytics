package edu.utem.ftmk.tcp;

import java.io.Serializable;

/**
 * AnalysisResult
 *
 * Serializable object used to store
 * transcript file analysis results.
 *
 * This object is transferred between
 * server and client through TCP/IP
 * communication.
 */
public class AnalysisResult
        implements Serializable {

    // Serialization ID
    private static final long serialVersionUID = 1L;

    // Number of tokens in file
    private int tokenCount;

    // Number of sentences in file
    private int sentenceCount;

    // File size in MB
    private double fileSizeMB;

    // File creation date
    private String dateCreated;

    // File last modified date
    private String dateModified;

    /**
     * Constructor for analysis result.
     */
    public AnalysisResult(int tokenCount,
                          int sentenceCount,
                          double fileSizeMB,
                          String dateCreated,
                          String dateModified) {

        this.tokenCount = tokenCount;
        this.sentenceCount = sentenceCount;
        this.fileSizeMB = fileSizeMB;
        this.dateCreated = dateCreated;
        this.dateModified = dateModified;
    }

    // Getter for token count
    public int getTokenCount() {
        return tokenCount;
    }

    // Getter for sentence count
    public int getSentenceCount() {
        return sentenceCount;
    }

    // Getter for file size
    public double getFileSizeMB() {
        return fileSizeMB;
    }

    // Getter for creation date
    public String getDateCreated() {
        return dateCreated;
    }

    // Getter for modified date
    public String getDateModified() {
        return dateModified;
    }

    /**
     * Displays formatted analysis result.
     */
    @Override
    public String toString() {

        return "\n\n======== FILE ANALYSIS RESULT ========"
                + "\nTokens          : " + tokenCount
                + "\nSentences       : " + sentenceCount
                + "\nFile Size (MB)  : " + fileSizeMB
                + "\nDate Created    : " + dateCreated
                + "\nDate Modified   : " + dateModified
                + "\n======================================\n";
    }
}