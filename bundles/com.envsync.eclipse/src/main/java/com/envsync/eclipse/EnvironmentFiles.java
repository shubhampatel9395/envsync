package com.envsync.eclipse;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import com.envsync.core.ProfileResolver;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.runtime.CoreException;

/** Root-level files for editing, including templates excluded from launch resolution. */
public final class EnvironmentFiles {
    private static final String STARTER = "# Environment variables\n# KEY=value\n# URL=https://${HOST}/\n";

    public enum Template { EMPTY, STARTER_COMMENTS, EXAMPLE }

    private EnvironmentFiles() {}

    public static String profileFile(String profile) {
        if (!ProfileResolver.isProfileName(profile)) {
            throw new IllegalArgumentException("Start with a letter or digit. Use letters, digits, dots, _ or -. "
                    + "Avoid empty segments and reserved names default, local and example.");
        }
        return ".env." + profile;
    }

    private static Path root(IProject project) throws IOException {
        if (!project.isAccessible() || project.getLocation() == null) {
            throw new IOException("A local, open project is required.");
        }
        return project.getLocation().toFile().toPath();
    }

    public static List<String> discover(IProject project) throws IOException {
        try (var entries = Files.list(root(project))) {
            return entries.filter(path -> {
                String name = path.getFileName().toString();
                return (name.equals(".env") || (name.startsWith(".env.") && name.length() > 5))
                        && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                        && !project.getFile(name).isLinked();
            }).map(path -> path.getFileName().toString()).sorted().toList();
        }
    }

    public static void validateTarget(IProject project, String name) throws IOException {
        if (!name.equals(".env") && !name.equals(".env.local")) {
            if (!name.startsWith(".env.")) throw new IllegalArgumentException("Invalid file name.");
            profileFile(name.substring(5));
        }
        Path path = root(project).resolve(name);
        if (project.getFile(name).isLinked() || !Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Destination already exists or cannot be verified.");
        }
    }

    public static IFile create(IProject project, String name, Template template) throws IOException, CoreException {
        validateTarget(project, name);
        Path dir = root(project);
        Path example = dir.resolve(".env.example");
        if (template == Template.EXAMPLE && (!Files.isRegularFile(example, LinkOption.NOFOLLOW_LINKS)
                || project.getFile(".env.example").isLinked())) {
            throw new IOException("Missing or linked template.");
        }
        // Files.copy without REPLACE_EXISTING also rejects a destination created after validation.
        try (var input = switch (template) {
            case EXAMPLE -> Files.newInputStream(example, LinkOption.NOFOLLOW_LINKS);
            case EMPTY -> new ByteArrayInputStream(new byte[0]);
            case STARTER_COMMENTS -> new ByteArrayInputStream(STARTER.getBytes(StandardCharsets.UTF_8));
        }) {
            Files.copy(input, dir.resolve(name));
        }
        IFile file = project.getFile(name);
        file.refreshLocal(IResource.DEPTH_ZERO, null);
        return file;
    }
}
