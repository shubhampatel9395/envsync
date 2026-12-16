package com.envsync.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** Literal Spring profile hints only. Never evaluate expressions or log configuration values. */
public final class SpringProfiles {
    private static final String PROPERTY = "spring.profiles.active";
    private static final String ENV = "SPRING_PROFILES_ACTIVE";

    private SpringProfiles() {}

    public record Hints(String program, String boot, String vm, String environment, String inherited) {
        public static Hints project() {
            return new Hints(null, null, null, null, System.getenv(ENV));
        }
    }

    public static String argument(String[] args, String prefix) {
        String option = prefix + PROPERTY;
        String found = null;
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if ("--".equals(arg)) break;
            if (arg.startsWith(option + "=")) found = arg.substring(option.length() + 1);
            else if (arg.equals(option) && i + 1 < args.length && !args[i + 1].startsWith("-")) found = args[++i];
        }
        return found;
    }

    static String detect(Path root, Map<String, Path> files, Hints hints) {
        String selected = first(hints.program(), hints.boot(), hints.vm());
        if (selected != null) return selected;
        for (String name : List.of(".env.local", ".env")) {
            Path file = files.get(name);
            if (file == null) continue;
            try {
                var entries = EnvFileParser.parse(file);
                selected = first(entries.get(ENV), entries.get(PROPERTY));
                if (selected != null) return selected;
            } catch (IOException | EnvFileParser.EnvParseException ignored) {
                // The normal load path reports invalid active files without leaking their contents.
            }
        }
        selected = first(hints.environment(), hints.inherited());
        if (selected != null) return selected;
        for (Path dir : List.of(root.resolve("config"), root, root.resolve("src/main/resources"))) {
            for (String extension : List.of("properties", "yml", "yaml")) {
                Path file = dir.resolve("application." + extension);
                if (!Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)) continue;
                try (var reader = Files.newBufferedReader(file)) {
                    if (extension.equals("properties")) {
                        var properties = new Properties();
                        properties.load(reader);
                        selected = first(properties.getProperty(PROPERTY));
                    } else {
                        selected = first(yaml(reader));
                    }
                    if (selected != null) return selected;
                } catch (IOException | IllegalArgumentException ignored) {
                    // A malformed optional configuration is not a profile hint.
                }
            }
        }
        return ProfileResolver.BASE;
    }

    private static String first(String... candidates) {
        for (String candidate : candidates) {
            if (candidate == null || candidate.isBlank()) continue;
            String value = unquote(candidate.strip());
            if (value.startsWith("[") && value.endsWith("]")) value = value.substring(1, value.length() - 1);
            String name = unquote(value.split(",", 2)[0].strip());
            if ("default".equals(name)) return ProfileResolver.BASE;
            if (ProfileResolver.isProfileName(name)) return name;
        }
        return null;
    }

    private static String unquote(String value) {
        if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\""))
                || (value.startsWith("'") && value.endsWith("'")))) {
            return value.substring(1, value.length() - 1).strip();
        }
        return value;
    }

    // Support dotted keys, nested mappings and the first list item without adding a YAML dependency.
    private static String yaml(java.io.BufferedReader reader) throws IOException {
        record Parent(int indent, String path) {}
        var parents = new ArrayDeque<Parent>();
        String line;
        while ((line = reader.readLine()) != null) {
            String text = line.stripLeading();
            if (text.isBlank() || text.startsWith("#")) continue;
            int indent = line.length() - text.length();
            text = text.replaceFirst("\\s+#.*$", "").stripTrailing();
            if (text.equals("---")) {
                parents.clear();
                continue;
            }
            while (!parents.isEmpty() && parents.peek().indent() >= indent) parents.pop();
            String parent = parents.isEmpty() ? "" : parents.peek().path();
            if (PROPERTY.equals(parent) && text.startsWith("- ")) return text.substring(2);
            int colon = text.indexOf(':');
            if (colon < 1) continue;
            String key = (parent.isEmpty() ? "" : parent + ".") + unquote(text.substring(0, colon).strip());
            String value = text.substring(colon + 1).strip();
            if (value.isEmpty()) parents.push(new Parent(indent, key));
            else if (key.equals(PROPERTY)) return value;
        }
        return null;
    }
}
