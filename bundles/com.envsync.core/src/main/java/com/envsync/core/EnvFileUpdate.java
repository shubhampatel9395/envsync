package com.envsync.core;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/** Apply explicit property edits without serializing the resolved environment. */
public final class EnvFileUpdate {
    private static final Pattern LINE = Pattern.compile("([^\\r\\n]*)(\\r\\n|\\r|\\n|\\z)");
    private static final Pattern ENTRY = Pattern.compile("\\s*(?:export\\s+)?([\\w.]+)\\s*=");

    private EnvFileUpdate() {}

    public static String edit(String original, Map<String, String> displayed,
            Map<String, String> edits, Map<String, String> sources, String target) throws IOException {
        var expected = new LinkedHashMap<>(EnvFileParser.parse(new StringReader(original)));
        var changes = new LinkedHashMap<String, String>();
        for (String key : displayed.keySet()) {
            if (Objects.equals(displayed.get(key), edits.get(key))) continue;
            if (!target.equals(sources.get(key)) || !expected.containsKey(key)) {
                throw new IOException("Edit inherited variables in their source file.");
            }
            changes.put(key, edits.get(key));
        }
        var out = new StringBuilder();
        var lines = LINE.matcher(original);
        var seen = new HashSet<String>();
        boolean continued = false;
        while (lines.find() && lines.start() < original.length()) {
            String line = lines.group(1);
            var entry = ENTRY.matcher(line);
            boolean assignment = !continued && entry.lookingAt();
            continued = line.stripTrailing().endsWith("\\");
            if (!assignment || !changes.containsKey(entry.group(1))) {
                out.append(lines.group());
                continue;
            }
            String key = entry.group(1);
            if (continued || !seen.add(key) || !expected.containsKey(key)
                    || !Objects.equals(expected.get(key), displayed.get(key))) {
                throw new IOException("Use Edit Source for multiline, computed or duplicate definitions.");
            }
            String raw = line.substring(entry.end());
            String comment = raw.substring(EnvFileParser.valueEnd(raw));
            String value = changes.get(key);
            if (value == null) {
                expected.remove(key);
                if (!comment.isEmpty()) out.append(comment).append(lines.group(2));
            } else {
                out.append(line, 0, entry.end()).append(quote(value)).append(comment).append(lines.group(2));
                expected.put(key, value);
            }
        }
        if (!seen.equals(changes.keySet())) throw new IOException("Missing assignment.");
        String newline = original.contains("\r\n") ? "\r\n" : original.contains("\r") ? "\r" : "\n";
        for (var addition : edits.entrySet()) {
            String key = addition.getKey();
            if (displayed.containsKey(key)) continue;
            if (continued || !key.matches("[A-Za-z_][A-Za-z0-9_]*") || expected.containsKey(key)) {
                throw new IOException("Ambiguous addition.");
            }
            if (!out.isEmpty() && "\r\n".indexOf(out.charAt(out.length() - 1)) < 0) out.append(newline);
            out.append(key).append('=').append(quote(addition.getValue())).append(newline);
            expected.put(key, addition.getValue());
        }
        if (!expected.equals(EnvFileParser.parse(new StringReader(out.toString())))) {
            throw new IOException("Unable to preserve environment file.");
        }
        return out.toString();
    }

    private static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\r", "\\r").replace("\n", "\\n") + "\"";
    }

    /** Null original means absent at load time. Never replace a newly created file. */
    public static void save(Path path, String original, String updated) throws IOException {
        if (original == null && !Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Destination already exists.");
        }
        Path staged = Files.createTempFile(path.getParent(), ".env..envsync-", ".tmp");
        try {
            if (original != null) {
                check(path, original);
                var acl = Files.getFileAttributeView(path, AclFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
                if (acl != null) Files.getFileAttributeView(staged, AclFileAttributeView.class).setAcl(acl.getAcl());
                var posix = Files.getFileAttributeView(path, PosixFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
                if (posix != null) Files.setPosixFilePermissions(staged, posix.readAttributes().permissions());
            }
            Files.writeString(staged, updated, LinkOption.NOFOLLOW_LINKS);
            if (original == null) {
                // Publish the complete file only if the directory entry is still absent.
                Files.createLink(path, staged);
            } else {
                check(path, original);
                Files.move(staged, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    private static void check(Path path, String original) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || !Files.isWritable(path)
                || !original.equals(Files.readString(path))) {
            throw new IOException("Source changed or is not writable.");
        }
    }
}
