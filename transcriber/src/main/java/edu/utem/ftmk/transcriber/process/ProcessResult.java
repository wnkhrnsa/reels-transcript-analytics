package edu.utem.ftmk.transcriber.process;

/**
 * ProcessResult
 *
 * Immutable value object that captures the complete output of a subprocess
 * invocation made by ProcessRunner.
 *
 * Holds:
 *  - stdout  : standard output captured from the subprocess
 *  - stderr  : standard error captured from the subprocess
 *  - exitCode: OS exit code (0 = success by convention)
 *
 * Callers inspect exitCode to decide whether the subprocess succeeded, then
 * read stdout or stderr for the relevant content.
 *
 * Package : edu.utem.ftmk.transcriber.process
 * Project : Instagram Audio Transcriber — UTEM FTMK
 */
public class ProcessResult {

    private final String stdout;
    private final String stderr;
    private final int    exitCode;

    /**
     * Constructs a ProcessResult.
     *
     * @param stdout   captured standard output (never null)
     * @param stderr   captured standard error  (never null)
     * @param exitCode OS process exit code
     */
    public ProcessResult(String stdout, String stderr, int exitCode) {
        this.stdout   = stdout   != null ? stdout   : "";
        this.stderr   = stderr   != null ? stderr   : "";
        this.exitCode = exitCode;
    }

    // ── Accessors ─────────────────────────────────────────────────────────

    /** @return the text written to stdout by the subprocess */
    public String getStdout()   { return stdout; }

    /** @return the text written to stderr by the subprocess */
    public String getStderr()   { return stderr; }

    /** @return the OS exit code; 0 typically indicates success */
    public int    getExitCode() { return exitCode; }

    /** @return true if the exit code is 0 */
    public boolean isSuccess()  { return exitCode == 0; }

    // ── Debug helper ──────────────────────────────────────────────────────

    @Override
    public String toString() {
        return "ProcessResult{"
                + "exitCode=" + exitCode
                + ", stdout='" + truncate(stdout, 200) + '\''
                + ", stderr='" + truncate(stderr, 200) + '\''
                + '}';
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
