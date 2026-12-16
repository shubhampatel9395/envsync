package com.envsync.eclipse;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.regex.Pattern;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.runtime.CoreException;

import com.envsync.core.EnvFileParser;

/** A single original assignment. Keep formatting, inline comments and all other lines intact. */
public final class SourceEdit {
    private static final Pattern LINE = Pattern.compile("([^\\r\\n]*)(\\r\\n|\\r|\\n|\\z)");
    private final IFile file;
    private final String original;
    private final int start;
    private final int end;
    private final String delimiter;

    SourceEdit(IFile file, String original, String key) throws IOException {
        this.file = file;
        this.original = original;
        var prefix = Pattern.compile("\\s*(?:export\\s+)?" + Pattern.quote(key) + "\\s*=");
        var lines = LINE.matcher(original);
        int valueStart = -1;
        boolean continued = false;
        while (lines.find() && lines.start() < original.length()) {
            String line = lines.group(1);
            if (!continued) {
                var match = prefix.matcher(line);
                if (match.lookingAt()) valueStart = lines.start() + match.end();
            }
            continued = line.stripTrailing().endsWith("\\");
            if (valueStart >= 0 && !continued) {
                start = valueStart;
                end = start + EnvFileParser.valueEnd(original.substring(start, lines.end(1)));
                delimiter = original.contains("\r\n") ? "\r\n" : original.contains("\n") ? "\n"
                        : original.contains("\r") ? "\r" : System.lineSeparator();
                return;
            }
        }
        throw new IOException("Cannot locate the original assignment.");
    }

    public String rawValue() { return original.substring(start, end); }

    public static String validate(String value) {
        String[] lines = value.split("\\r\\n|\\r|\\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].stripTrailing().endsWith("\\") != (i < lines.length - 1)) {
                return "Use a trailing backslash only between continuation lines.";
            }
        }
        return null;
    }

    public void save(String value) throws IOException, CoreException {
        if (validate(value) != null) throw new IllegalArgumentException("Invalid continuation.");
        if (file.isLinked() || file.getLocation() == null) throw new IOException("Not a local source.");
        file.refreshLocal(IResource.DEPTH_ZERO, null);
        var path = file.getLocation().toFile().toPath();
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || !Files.isWritable(path)
                || !original.equals(Files.readString(path))) {
            throw new IOException("Source changed or is not writable.");
        }
        String updated = original.substring(0, start) + value.replaceAll("\\r\\n|\\r|\\n", delimiter)
                + original.substring(end);
        if (updated.equals(original)) return;
        EnvFileParser.parse(new StringReader(updated));
        file.setContents(new ByteArrayInputStream(updated.getBytes(StandardCharsets.UTF_8)),
                IResource.KEEP_HISTORY, null);
    }
}
