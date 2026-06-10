package edu.utem.ftmk.transcriber.env;

import edu.utem.ftmk.transcriber.exception.TranscriberException;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * EnvironmentResolver
 *
 * Detects the host operating system and resolves the full executable paths
 * for yt-dlp, ffmpeg, and the Python interpreter used to run faster-whisper.
 *
 * Key problems solved:
 *  1. Eclipse (GUI app on Windows) does not inherit the full system PATH —
 *     so tool names like "python" or "yt-dlp" are not found unless their
 *     directories are on the PATH injected here.
 *  2. Windows Store Python aliases (WindowsApps\python.exe) intercept
 *     the "python" command but are not real interpreters — they must be
 *     filtered out before trying candidate paths.
 *
 * This class is used by ProcessRunner to build every ProcessBuilder call
 * so that path resolution logic never leaks into pipeline classes.
 *
 * Package : edu.utem.ftmk.transcriber.env
 * Project : Instagram Audio Transcriber — UTEM FTMK
 */
public class EnvironmentResolver {

    private static final Logger log = LoggerFactory.getLogger(EnvironmentResolver.class);

    // ── OS detection ──────────────────────────────────────────────────────

    /** @return true if the JVM is running on a Windows host. */
    public boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    /** @return true if the JVM is running on a macOS host. */
    public boolean isMac() {
        return System.getProperty("os.name", "").toLowerCase().contains("mac");
    }

    // ── PATH construction ─────────────────────────────────────────────────

    /**
     * Builds an enhanced PATH string that supplements the process-level PATH
     * with well-known installation directories for Python, yt-dlp, and ffmpeg.
     *
     * This compensates for Eclipse launched as a GUI app not inheriting the
     * full shell PATH on either Windows or macOS.
     *
     * @return colon-separated (Unix) or semicolon-separated (Windows) PATH value
     */
    public String getEnhancedPath() {
        String existingPath = System.getenv("PATH");
        if (existingPath == null) existingPath = "";

        List<String> extra = new ArrayList<>();

        if (isWindows()) {
            String userHome = System.getProperty("user.home", "C:\\Users\\User");
            extra.addAll(Arrays.asList(
                // Python 3.11 default install locations
                "C:\\Python311",
                "C:\\Python311\\Scripts",
                "C:\\Python310",
                "C:\\Python310\\Scripts",
                // pip-installed scripts (yt-dlp, faster-whisper)
                userHome + "\\AppData\\Local\\Programs\\Python\\Python311",
                userHome + "\\AppData\\Local\\Programs\\Python\\Python311\\Scripts",
                userHome + "\\AppData\\Local\\Programs\\Python\\Python310",
                userHome + "\\AppData\\Local\\Programs\\Python\\Python310\\Scripts",
                // ffmpeg common locations
                "C:\\ffmpeg\\bin",
                userHome + "\\ffmpeg\\bin",
                // Scoop package manager
                userHome + "\\scoop\\shims",
                // Chocolatey package manager
                "C:\\ProgramData\\chocolatey\\bin"
            ));
        } else {
            // macOS / Linux common locations
            extra.addAll(Arrays.asList(
                "/usr/local/bin",
                "/opt/homebrew/bin",          // Apple Silicon Homebrew
                "/opt/homebrew/opt/python/libexec/bin",
                "/usr/bin",
                "/usr/local/sbin"
            ));
        }

        // Append extras that are not already present in the existing PATH
        StringBuilder sb = new StringBuilder(existingPath);
        String separator = isWindows() ? ";" : ":";
        for (String dir : extra) {
            if (!existingPath.contains(dir)) {
                sb.append(separator).append(dir);
            }
        }

        return sb.toString();
    }

    // ── Python resolution ─────────────────────────────────────────────────

    /**
     * Resolves the first working Python executable found on the system.
     *
     * Tries (in order): py, python, python3, then common full install paths.
     * Filters out Windows Store "WindowsApps" aliases that intercept the
     * "python" command but open the Store instead of running Python.
     *
     * @return full path (or short name) of a working Python executable
     * @throws TranscriberException if no Python interpreter can be found
     */
    public String resolvePython() throws TranscriberException {
        List<String> candidates = new ArrayList<>(Arrays.asList("py", "python", "python3"));

        // Add full-path candidates so they are checked even if PATH is incomplete
        if (isWindows()) {
            String userHome = System.getProperty("user.home", "C:\\Users\\User");
            candidates.addAll(Arrays.asList(
                "C:\\Python311\\python.exe",
                "C:\\Python310\\python.exe",
                userHome + "\\AppData\\Local\\Programs\\Python\\Python311\\python.exe",
                userHome + "\\AppData\\Local\\Programs\\Python\\Python310\\python.exe"
            ));
        } else {
            candidates.addAll(Arrays.asList(
                "/usr/local/bin/python3",
                "/opt/homebrew/bin/python3",
                "/usr/bin/python3"
            ));
        }

        for (String candidate : candidates) {
            if (isWindowsStoreAlias(candidate)) {
                log.debug("Skipping Windows Store Python alias: {}", candidate);
                continue;
            }
            if (isExecutable(candidate)) {
                log.info("Resolved Python executable: {}", candidate);
                return candidate;
            }
        }

        throw new TranscriberException(
            "Python interpreter not found. Ensure Python 3.x is installed and "
            + "not hidden by a Windows Store alias. Checked: " + candidates
        );
    }

    // ── yt-dlp resolution ─────────────────────────────────────────────────

    /**
     * Resolves the yt-dlp executable path.
     *
     * @return full path or short name of the yt-dlp executable
     * @throws TranscriberException if yt-dlp cannot be found
     */
    public String resolveYtDlp() throws TranscriberException {
        List<String> candidates = new ArrayList<>(Arrays.asList("yt-dlp"));

        if (isWindows()) {
            String userHome = System.getProperty("user.home", "C:\\Users\\User");
            candidates.addAll(Arrays.asList(
                "C:\\Python311\\Scripts\\yt-dlp.exe",
                "C:\\Python310\\Scripts\\yt-dlp.exe",
                userHome + "\\AppData\\Local\\Programs\\Python\\Python311\\Scripts\\yt-dlp.exe",
                userHome + "\\AppData\\Local\\Programs\\Python\\Python310\\Scripts\\yt-dlp.exe",
                userHome + "\\scoop\\shims\\yt-dlp.exe",
                "C:\\ProgramData\\chocolatey\\bin\\yt-dlp.exe"
            ));
        } else {
            candidates.addAll(Arrays.asList(
                "/usr/local/bin/yt-dlp",
                "/opt/homebrew/bin/yt-dlp"
            ));
        }

        for (String candidate : candidates) {
            if (isExecutable(candidate)) {
                log.info("Resolved yt-dlp executable: {}", candidate);
                return candidate;
            }
        }

        throw new TranscriberException(
            "yt-dlp not found. Install with: pip install yt-dlp  Checked: " + candidates
        );
    }

    // ── ffmpeg resolution ─────────────────────────────────────────────────

    /**
     * Resolves the ffmpeg executable path.
     * ffmpeg is required by faster-whisper for audio decoding.
     *
     * @return full path or short name of the ffmpeg executable
     * @throws TranscriberException if ffmpeg cannot be found
     */
    public String resolveFfmpeg() throws TranscriberException {
        List<String> candidates = new ArrayList<>(Arrays.asList("ffmpeg"));

        if (isWindows()) {
            candidates.addAll(Arrays.asList(
                "C:\\ffmpeg\\bin\\ffmpeg.exe",
                System.getProperty("user.home", "C:\\Users\\User") + "\\ffmpeg\\bin\\ffmpeg.exe",
                "C:\\ProgramData\\chocolatey\\bin\\ffmpeg.exe"
            ));
        } else {
            candidates.addAll(Arrays.asList(
                "/usr/local/bin/ffmpeg",
                "/opt/homebrew/bin/ffmpeg",
                "/usr/bin/ffmpeg"
            ));
        }

        for (String candidate : candidates) {
            if (isExecutable(candidate)) {
                log.info("Resolved ffmpeg executable: {}", candidate);
                return candidate;
            }
        }

        throw new TranscriberException(
            "ffmpeg not found. Install from https://ffmpeg.org/download.html  Checked: " + candidates
        );
    }

    // ── Private helpers ───────────────────────────────────────────────────

    /**
     * Returns true if the candidate looks like a Windows Store placeholder.
     * Store aliases live under a path containing "WindowsApps" and open the
     * Microsoft Store rather than launching Python.
     */
    private boolean isWindowsStoreAlias(String candidate) {
        if (!isWindows()) return false;
        // Resolve the short command via WHERE to check its real path
        if (!candidate.contains("\\")) {
            // Short name — check if WHERE resolves it to WindowsApps
            try {
                ProcessBuilder pb = new ProcessBuilder("where", candidate);
                pb.environment().put("PATH", getEnhancedPath());
                Process p = pb.start();
                String output = new String(p.getInputStream().readAllBytes()).trim();
                p.waitFor();
                return output.toLowerCase().contains("windowsapps");
            } catch (Exception e) {
                return false;
            }
        }
        // Full path — check directly
        return candidate.toLowerCase().contains("windowsapps");
    }

    /**
     * Returns true if the candidate executable exists and is runnable.
     * For short names (no path separator), attempts a --version probe via
     * ProcessBuilder to confirm the command is found on the resolved PATH.
     */
    private boolean isExecutable(String candidate) {
        if (StringUtils.isBlank(candidate)) return false;

        // Full-path candidate — check the file directly
        if (candidate.contains("/") || candidate.contains("\\")) {
            File f = new File(candidate);
            return f.exists() && f.canExecute();
        }

        // Short name candidate — try running it with --version
        try {
            ProcessBuilder pb = new ProcessBuilder(candidate, "--version");
            pb.environment().put("PATH", getEnhancedPath());
            pb.redirectErrorStream(true);
            Process p = pb.start();
            p.getInputStream().transferTo(java.io.OutputStream.nullOutputStream());
            int exit = p.waitFor();
            return exit == 0 || exit == 1; // some tools exit 1 on --version
        } catch (Exception e) {
            return false;
        }
    }
}
