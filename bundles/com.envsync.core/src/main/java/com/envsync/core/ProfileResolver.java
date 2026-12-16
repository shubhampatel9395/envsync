package com.envsync.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Resolves one file profile. Modes cannot collide with valid profile names. */
public final class ProfileResolver {
    public static final String AUTO = "@auto";
    public static final String BASE = "@base";
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]*(?:[.][A-Za-z0-9_-]+)*");

    private ProfileResolver() {}

    public record ResolutionResult(List<Path> filesToLoad, String activeProfile,
            Map<String, Path> allDiscoveredFiles, boolean missingProfile) {}

    public static boolean isProfileName(String name) {
        return name != null && name.length() <= 250 && NAME.matcher(name).matches()
                && !"local".equalsIgnoreCase(name) && !"example".equalsIgnoreCase(name)
                && !"default".equalsIgnoreCase(name);
    }

    public static String normalize(String selection) {
        if (selection == null || selection.isBlank()) return AUTO;
        return "default".equals(selection) ? BASE : selection;
    }

    public static ResolutionResult resolve(Path root, String selection) {
        return resolve(root, selection, SpringProfiles.Hints.project());
    }

    public static ResolutionResult resolve(Path root, String selection, SpringProfiles.Hints hints) {
        Map<String, Path> files = discoverEnvFiles(root);
        String requested = normalize(selection);
        if (AUTO.equals(requested)) requested = SpringProfiles.detect(root, files, hints);
        Path profile = isProfileName(requested) ? files.get(".env." + requested) : null;
        List<Path> order = new ArrayList<>();
        if (files.containsKey(".env.local")) order.add(files.get(".env.local"));
        if (profile != null) order.add(profile);
        if (files.containsKey(".env")) order.add(files.get(".env"));
        // Keep the existing ENVSYNC_PROFILE runtime contract without loading .env.default.
        return new ResolutionResult(List.copyOf(order), profile == null ? "default" : requested,
                files, profile == null && !BASE.equals(requested));
    }

    public static Map<String, Path> discoverEnvFiles(Path root) {
        Map<String, Path> result = new LinkedHashMap<>();
        try (var stream = Files.list(root)) {
            stream.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).forEach(path -> {
                String name = path.getFileName().toString();
                if (name.equals(".env") || name.equals(".env.local")
                        || (name.startsWith(".env.") && isProfileName(name.substring(5)))) {
                    result.put(name, path);
                }
            });
        } catch (IOException | java.io.UncheckedIOException | SecurityException ex) {
            return Map.of();
        }
        return Collections.unmodifiableMap(result);
    }

    public static List<String> getAvailableProfiles(Map<String, Path> discovered) {
        return discovered.keySet().stream().filter(name -> name.startsWith(".env."))
                .map(name -> name.substring(5)).filter(ProfileResolver::isProfileName).sorted().toList();
    }

    public static Path createDefaultEnvFile(Path projectDir) throws IOException {
        Path envFile = projectDir.resolve(".env");
        if (Files.notExists(envFile, LinkOption.NOFOLLOW_LINKS)) {
            Files.writeString(envFile, "# Environment variables\n# Format: KEY=VALUE\n\n",
                    java.nio.file.StandardOpenOption.CREATE_NEW);
        }
        return envFile;
    }
}
