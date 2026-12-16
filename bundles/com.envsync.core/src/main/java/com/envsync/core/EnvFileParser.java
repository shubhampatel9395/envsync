package com.envsync.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses .env files into a Map of key-value pairs.
 * Supports:
 * - Basic KEY=VALUE pairs
 * - Quoted values (single and double quotes)
 * - Escape sequences (\n, \t, \\, \", \')
 * - Comments (# at start of line or after whitespace)
 * - Line continuations (backslash at end of line, trailing whitespace allowed)
 * - export KEY=VALUE syntax
 * - Variable references ${VAR} and ${VAR:-default}
 */
public final class EnvFileParser {

    // Match KEY=VALUE, capturing value including leading/trailing spaces
    // DOTALL so . matches newlines for multiline values from line continuation
    // MULTILINE so ^ and $ match start/end of entire input (not per-line)
    private static final Pattern LINE_PATTERN = Pattern.compile(
        "^\\s*(?:export\\s+)?(spring[.]profiles[.]active|[A-Za-z_][A-Za-z0-9_]*)\\s*=(.*)$",
        Pattern.DOTALL | Pattern.MULTILINE
    );
    private static final Pattern COMMENT_PATTERN = Pattern.compile("^\\s*#");
    private static final Pattern INLINE_COMMENT_PATTERN = Pattern.compile("\\s+#.*$");

    private EnvFileParser() {}

    /**
     * Parse a .env file from a Path.
     */
    public static Map<String, String> parse(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return parse(reader);
        }
    }

    /**
     * Parse a .env file from a Reader.
     */
    public static Map<String, String> parse(Reader reader) throws IOException {
        Map<String, String> result = new LinkedHashMap<>();
        try (BufferedReader br = new BufferedReader(reader)) {
            String line;
            StringBuilder continuedLine = new StringBuilder();
            int lineNumber = 0;

            while ((line = br.readLine()) != null) {
                lineNumber++;

                // Check for line continuation: backslash as last non-whitespace character
                // Trailing whitespace before backslash is NOT part of the value
                int lastNonWs = -1;
                for (int i = line.length() - 1; i >= 0; i--) {
                    if (!Character.isWhitespace(line.charAt(i))) {
                        lastNonWs = i;
                        break;
                    }
                }

                boolean hasContinuation = (lastNonWs >= 0 && line.charAt(lastNonWs) == '\\');

                if (hasContinuation) {
                    // Strip trailing whitespace from the content before the backslash
                    int contentEnd = lastNonWs;
                    while (contentEnd > 0 && Character.isWhitespace(line.charAt(contentEnd - 1))) {
                        contentEnd--;
                    }
                    // Append content (without trailing whitespace or backslash) + newline
                    continuedLine.append(line, 0, contentEnd).append('\n');
                    continue;
                }

                if (continuedLine.length() > 0) {
                    // This is the final line of a continuation sequence
                    // Use the raw line (with trailing spaces) for the value
                    line = continuedLine.append(line).toString();
                    continuedLine.setLength(0);
                }
                // else: use line as-is (with trailing spaces preserved)

                // Skip empty lines and comments (use lookingAt for prefix match)
                // But we need to check on the stripped version for comment detection
                String strippedForComment = line.stripLeading();
                if (line.isBlank() || COMMENT_PATTERN.matcher(strippedForComment).lookingAt()) {
                    continue;
                }

                Matcher matcher = LINE_PATTERN.matcher(line);
                if (!matcher.matches()) {
                    throw new EnvParseException("Invalid assignment at line " + lineNumber);
                }

                String key = matcher.group(1);
                String rawValue = matcher.group(2);

                rawValue = rawValue.substring(0, valueEnd(rawValue));

                String value = parseValue(rawValue);

                // Only set if not already set (first win, like dotenv)
                result.putIfAbsent(key, value);
            }
        }
        return Collections.unmodifiableMap(result);
    }

    /** Offset of a trailing inline comment, excluding hashes inside a quoted value. */
    public static int valueEnd(String raw) {
        int from = 0;
        if (raw.startsWith("\"") || raw.startsWith("'")) {
            for (int i = 1; i < raw.length(); i++) {
                if (raw.charAt(i) == '\\') i++;
                else if (raw.charAt(i) == raw.charAt(0)) {
                    from = i + 1;
                    break;
                }
            }
        }
        Matcher comment = INLINE_COMMENT_PATTERN.matcher(raw);
        return comment.find(from) ? comment.start() : raw.length();
    }

    private static String parseValue(String raw) {
        // Check if quoted
        boolean wasQuoted = (raw.startsWith("\"") && raw.endsWith("\"")) ||
                           (raw.startsWith("'") && raw.endsWith("'"));

        if (wasQuoted) {
            raw = raw.substring(1, raw.length() - 1);
        } else {
            // For unquoted, preserve ALL whitespace including leading/trailing
            // The regex captures everything after =, so raw has exact value
        }

        // Handle escape sequences
        return unescape(raw);
    }

    private static String unescape(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(i + 1);
                switch (next) {
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case 'r' -> sb.append('\r');
                    case '\\' -> sb.append('\\');
                    case '"' -> sb.append('"');
                    case '\'' -> sb.append('\'');
                    default -> sb.append(next);
                }
                i++;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * Interpolate all values in a map using VariableInterpolator.
     * Supports ${VAR}, ${VAR:-default}, ${VAR:+alt}, ${VAR:?error} syntax.
     * Handles recursive references with cycle detection.
     */
    public static Map<String, String> interpolateAll(Map<String, String> env) {
        try {
            return VariableInterpolator.interpolateAll(env);
        } catch (VariableInterpolator.InterpolationException e) {
            throw new EnvParseException(e.getMessage(), e);
        }
    }

    /**
     * Interpolate a single value using VariableInterpolator.
     */
    public static String interpolate(String value, Map<String, String> env) {
        try {
            return VariableInterpolator.interpolate(value, env);
        } catch (VariableInterpolator.InterpolationException e) {
            throw new EnvParseException(e.getMessage(), e);
        }
    }

    /**
     * Exception thrown when parsing fails.
     */
    public static class EnvParseException extends RuntimeException {
        private static final long serialVersionUID = 2791718838861487522L;

		public EnvParseException(String message) {
            super(message);
        }

        public EnvParseException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
