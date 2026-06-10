package edu.utem.ftmk.transcriber.pipeline;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import edu.utem.ftmk.transcriber.config.TranscriberConfig;
import edu.utem.ftmk.transcriber.env.EnvironmentResolver;
import edu.utem.ftmk.transcriber.exception.TranscriberException;
import edu.utem.ftmk.transcriber.process.ProcessResult;
import edu.utem.ftmk.transcriber.process.ProcessRunner;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.List;

/**
 * InstagramStreamExtractor
 *
 * Extracts a direct audio/video stream URL from an Instagram post URL
 * using yt-dlp, WITHOUT downloading the video file to disk.
 *
 * ── How it works ──────────────────────────────────────────────────────────
 *
 *   1. Calls yt-dlp with --dump-json to fetch Instagram post metadata as JSON.
 *   2. Parses the JSON using Gson to extract the best available stream URL.
 *      Priority: "url" field → first entry in "formats" array (best quality).
 *   3. Returns the direct HTTPS stream URL to the caller (AudioStreamTranscriber).
 *
 * No file is written to disk at any point. The stream URL is a temporary
 * CDN link provided by Instagram via yt-dlp.
 *
 * ── yt-dlp command issued ─────────────────────────────────────────────────
 *
 *   yt-dlp --dump-json --no-playlist <instagramUrl>
 *
 * Package : edu.utem.ftmk.transcriber.pipeline
 * Project : Instagram Audio Transcriber — UTEM FTMK
 */
public class InstagramStreamExtractor {

    private static final Logger log = LoggerFactory.getLogger(InstagramStreamExtractor.class);

    private final ProcessRunner      runner;
    private final EnvironmentResolver envResolver;
    private final TranscriberConfig  config;

    /**
     * Constructs an InstagramStreamExtractor.
     *
     * @param runner      shared subprocess executor
     * @param envResolver provides the resolved yt-dlp executable path
     * @param config      provides the yt-dlp timeout setting
     */
    public InstagramStreamExtractor(ProcessRunner runner,
                                     EnvironmentResolver envResolver,
                                     TranscriberConfig config) {
        this.runner      = runner;
        this.envResolver = envResolver;
        this.config      = config;
    }

    // ── Public API ────────────────────────────────────────────────────────

    /**
     * Extracts the best direct stream URL from an Instagram post.
     *
     * @param instagramUrl full Instagram post or reel URL
     * @return direct HTTPS stream URL suitable for passing to faster-whisper
     * @throws TranscriberException if yt-dlp fails, the URL is unreachable,
     *                              the post is private, or no stream URL can
     *                              be found in the JSON output
     */
    public String extract(String instagramUrl) throws TranscriberException {

        validateInput(instagramUrl);

        String ytDlpPath = envResolver.resolveYtDlp();
        log.info("Extracting stream URL from: {}", instagramUrl);

        // Build the yt-dlp command
        // --dump-json    : print metadata JSON to stdout, do NOT download
        // --no-playlist  : process only the single post, not a profile feed
        List<String> command = Arrays.asList(
            ytDlpPath,
            "--dump-json",
            "--no-playlist",
            instagramUrl
        );

        ProcessResult result = runner.run(config.getYtDlpTimeoutSeconds(), command);

        if (!result.isSuccess()) {
            throw new TranscriberException(buildYtDlpErrorMessage(result, instagramUrl));
        }

        String json = result.getStdout().trim();
        if (StringUtils.isBlank(json)) {
            throw new TranscriberException(
                "yt-dlp produced no output for URL: " + instagramUrl
                + ". The post may be private or the URL may be invalid."
            );
        }

        return parseStreamUrl(json, instagramUrl);
    }

    // ── Private helpers ───────────────────────────────────────────────────

    /**
     * Validates that the input URL is non-blank and looks like an Instagram URL.
     */
    private void validateInput(String url) throws TranscriberException {
        if (StringUtils.isBlank(url)) {
            throw new TranscriberException("Instagram URL must not be blank.");
        }
        if (!url.toLowerCase().contains("instagram.com")) {
            throw new TranscriberException(
                "URL does not appear to be an Instagram URL: " + url
            );
        }
    }

    /**
     * Parses the yt-dlp JSON output to find the best direct stream URL.
     *
     * Search order:
     *  1. Top-level "url" field  — present when yt-dlp selects a single stream
     *  2. "formats" array        — present for multi-format responses; picks the
     *                              last entry which yt-dlp lists in ascending
     *                              quality order (best quality last)
     *  3. "manifest_url"         — HLS/DASH manifest fallback
     *
     * @param json         raw JSON string from yt-dlp stdout
     * @param instagramUrl original URL (for error messages)
     * @return the extracted stream URL
     * @throws TranscriberException if no URL can be found in the JSON
     */
    private String parseStreamUrl(String json, String instagramUrl)
            throws TranscriberException {

        JsonObject root;
        try {
            root = JsonParser.parseString(json).getAsJsonObject();
        } catch (JsonSyntaxException | IllegalStateException e) {
            throw new TranscriberException(
                "Failed to parse yt-dlp JSON output for: " + instagramUrl
                + " — " + e.getMessage(), e
            );
        }

        // ── Priority 1: top-level "url" field ─────────────────────────────
        if (root.has("url") && !root.get("url").isJsonNull()) {
            String url = root.get("url").getAsString().trim();
            if (!url.isBlank()) {
                log.debug("Stream URL found via top-level 'url' field.");
                return url;
            }
        }

        // ── Priority 2: last entry in "formats" array (best quality) ──────
        if (root.has("formats") && root.get("formats").isJsonArray()) {
            var formats = root.getAsJsonArray("formats");
            // Iterate in reverse to get the highest-quality format first
            for (int i = formats.size() - 1; i >= 0; i--) {
                var format = formats.get(i).getAsJsonObject();
                if (format.has("url") && !format.get("url").isJsonNull()) {
                    String url = format.get("url").getAsString().trim();
                    if (!url.isBlank() && url.startsWith("http")) {
                        log.debug("Stream URL found in formats[{}].", i);
                        return url;
                    }
                }
            }
        }

        // ── Priority 3: "manifest_url" (HLS / DASH) ───────────────────────
        if (root.has("manifest_url") && !root.get("manifest_url").isJsonNull()) {
            String url = root.get("manifest_url").getAsString().trim();
            if (!url.isBlank()) {
                log.debug("Stream URL found via 'manifest_url' field.");
                return url;
            }
        }

        throw new TranscriberException(
            "Could not find any stream URL in yt-dlp output for: " + instagramUrl
            + ". The post may be a photo, a private video, or a Stories clip "
            + "that requires authentication."
        );
    }

    /**
     * Builds a meaningful error message from a failed yt-dlp ProcessResult.
     * Inspects stderr for known error patterns to give actionable guidance.
     */
    private String buildYtDlpErrorMessage(ProcessResult result, String url) {
        String stderr = result.getStderr().toLowerCase();
        String base   = "yt-dlp failed (exit code " + result.getExitCode() + ") for URL: " + url;

        if (stderr.contains("private") || stderr.contains("login required")) {
            return base + "\nThe post is private or requires Instagram login. "
                       + "Consider using --cookies-from-browser with yt-dlp.";
        }
        if (stderr.contains("not found") || stderr.contains("404")) {
            return base + "\nThe post was not found. It may have been deleted or the URL is incorrect.";
        }
        if (stderr.contains("unsupported url")) {
            return base + "\nyt-dlp does not support this URL format. "
                       + "Ensure it is a valid Instagram post, reel, or video URL.";
        }
        if (stderr.contains("network") || stderr.contains("connection")) {
            return base + "\nNetwork error. Check your internet connection.";
        }

        // Generic fallback with raw stderr for developer inspection
        return base + (result.getStderr().isBlank()
                ? ""
                : "\nyt-dlp stderr: " + result.getStderr().trim());
    }
}
