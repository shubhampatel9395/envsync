package com.envsync.eclipse;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.runtime.CoreException;

import com.envsync.core.EnvFileParser;
import com.envsync.core.EnvFileUpdate;
import com.envsync.core.ProfileResolver;
import com.envsync.core.SpringProfiles;
import com.envsync.core.VariableInterpolator;

/** One resolution pass shared by the manager, property page and launch delegates. */
public final class EnvironmentSnapshot {
    private static final String PROFILE_KEY = "ENVSYNC_PROFILE";
    private final IProject project;
    private final Map<String, String> fileValues;
    private final Map<String, String> content = new LinkedHashMap<>();
    private final Map<String, Map<String, String>> definitions = new LinkedHashMap<>();
    private final Map<String, String> sources = new LinkedHashMap<>();
    private final Map<String, String> values;
    private final String profile;
    private final boolean missingProfile;

    public static EnvironmentSnapshot load(IProject project, String fixedProfile) throws IOException {
        return load(project, fixedProfile, SpringProfiles.Hints.project());
    }

    public static EnvironmentSnapshot load(IProject project, String fixedProfile, SpringProfiles.Hints hints)
            throws IOException {
        String selected = fixedProfile.isBlank() ? ProfileService.configured(project) : fixedProfile;
        return new EnvironmentSnapshot(project, selected, hints);
    }

    private EnvironmentSnapshot(IProject project, String selected, SpringProfiles.Hints hints) throws IOException {
        this.project = project;
        Path root = Path.of(project.getLocationURI());
        var result = ProfileResolver.resolve(root, selected, hints);
        missingProfile = result.missingProfile();
        profile = result.activeProfile();
        Map<String, String> merged = new LinkedHashMap<>();
        for (Path file : result.filesToLoad()) {
            String name = file.getFileName().toString();
            String text = Files.readString(file);
            var parsed = EnvFileParser.parse(new StringReader(text));
            content.put(name, text);
            definitions.put(name, parsed);
            parsed.forEach((key, value) -> {
                merged.putIfAbsent(key, value);
                sources.putIfAbsent(key, name);
            });
        }
        fileValues = VariableInterpolator.interpolateAll(merged);
        var resolved = new LinkedHashMap<>(fileValues);
        if (profile != null && !profile.isBlank()) {
            resolved.put(PROFILE_KEY, profile);
        }
        values = Collections.unmodifiableMap(resolved);
    }

    public String profile() { return ProfileService.label(profile); }
    public boolean missingProfile() { return missingProfile; }
    public List<String> loaded() { return List.copyOf(content.keySet()); }
    public Map<String, String> values() { return values; }
    public Map<String, String> fileValues() { return fileValues; }
    public String fileSource(String key) { return sources.getOrDefault(key, "Unsaved"); }
    public String source(String key) {
        return PROFILE_KEY.equals(key) && profile != null && !profile.isBlank() ? "Computed" : fileSource(key);
    }

    // Never put values in the viewer model's generated toString().
    public record Row(String key, String file, boolean overridden) {
        public boolean matches(String query) {
            String term = query.strip().toLowerCase(Locale.ROOT);
            return key.toLowerCase(Locale.ROOT).contains(term)
                    || file.toLowerCase(Locale.ROOT).contains(term);
        }
    }

    public List<Row> rows() {
        var rows = new ArrayList<Row>();
        values.keySet().stream().sorted().forEach(key -> {
            String winner = source(key);
            rows.add(new Row(key, winner, false));
            definitions.forEach((file, entries) -> {
                if (!file.equals(winner) && entries.containsKey(key)) {
                    rows.add(new Row(key, file, true));
                }
            });
        });
        return rows;
    }

    public String display(Row row) {
        return row.overridden() ? definitions.get(row.file()).get(row.key()) : values.get(row.key());
    }

    public String syncTarget() {
        if (missingProfile) throw new IllegalStateException("Profile unavailable.");
        return "default".equals(profile) ? ".env" : EnvironmentFiles.profileFile(profile);
    }

    public void saveEdits(Map<String, String> edits) throws IOException, CoreException {
        String name = syncTarget();
        var file = project.getFile(name);
        if (file.isLinked() || !name.equals(ProfileService.syncTarget(project))
                || !content.equals(load(project, "").content)) {
            throw new IOException("Environment changed. Reload before editing.");
        }
        String original = content.get(name);
        String updated = EnvFileUpdate.edit(original == null ? "" : original, fileValues, edits, sources, name);
        if (updated.equals(original) || (original == null && updated.isEmpty())) return;
        EnvFileUpdate.save(project.getLocation().toFile().toPath().resolve(name), original, updated);
        file.refreshLocal(IResource.DEPTH_ZERO, null);
    }

    public SourceEdit edit(Row row) throws IOException {
        if (!definitions.containsKey(row.file()) || !definitions.get(row.file()).containsKey(row.key())) {
            throw new IOException("No editable definition.");
        }
        return new SourceEdit(project.getFile(row.file()), content.get(row.file()), row.key());
    }
}
