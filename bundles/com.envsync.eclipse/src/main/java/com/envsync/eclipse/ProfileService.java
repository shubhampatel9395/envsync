package com.envsync.eclipse;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.osgi.service.prefs.BackingStoreException;
import org.osgi.service.prefs.Preferences;

import com.envsync.core.ProfileResolver;
import com.envsync.eclipse.ui.ProfileToolbarRefresh;

public final class ProfileService {
    public static final String AUTO = "Auto-detect";
    public static final String BASE = "Base only";
    private static final String ACTIVE_PROFILE_KEY = "activeProfile";
    private static final String AUTO_FILE = "Profile: Auto-detect";

    private ProfileService() {}

    // Keep mode identifiers out of the profile filename namespace, including .env.Auto-detect.
    public static String label(String selection) {
        return switch (ProfileResolver.normalize(selection)) {
            case ProfileResolver.AUTO -> AUTO;
            case ProfileResolver.BASE -> BASE;
            case AUTO -> AUTO_FILE;
            default -> selection;
        };
    }

    public static String identifier(String label) {
        return switch (label) {
            case AUTO -> ProfileResolver.AUTO;
            case BASE -> ProfileResolver.BASE;
            case AUTO_FILE -> AUTO;
            default -> label;
        };
    }

    public static List<String> getAvailableProfiles(IProject project) {
        List<String> profiles = new ArrayList<>(List.of(AUTO, BASE));
        if (project != null && project.isAccessible() && project.getLocationURI() != null
                && "file".equalsIgnoreCase(project.getLocationURI().getScheme())) {
            var files = ProfileResolver.discoverEnvFiles(Path.of(project.getLocationURI()));
            ProfileResolver.getAvailableProfiles(files).stream().map(ProfileService::label).forEach(profiles::add);
        }
        return profiles;
    }

    public static String configured(IProject project) {
        return ProfileResolver.normalize(project == null ? null : getPreferences(project).get(ACTIVE_PROFILE_KEY, ""));
    }

    public static boolean missing(IProject project, String id) {
        if (ProfileResolver.AUTO.equals(id) || ProfileResolver.BASE.equals(id)) return false;
        if (!ProfileResolver.isProfileName(id) || project == null || !project.isAccessible()
                || project.getLocation() == null) return true;
        return !java.nio.file.Files.isRegularFile(project.getLocation().toFile().toPath().resolve(".env." + id),
                java.nio.file.LinkOption.NOFOLLOW_LINKS);
    }

    /** A deleted selection uses base files until restored. Never rewrite the preference on a read. */
    public static String getActiveProfile(IProject project) {
        String id = configured(project);
        return missing(project, id) ? BASE : label(id);
    }

    public static String syncTarget(IProject project) {
        String id = configured(project);
        if (missing(project, id)) throw new IllegalStateException("Select an available profile before syncing.");
        if (ProfileResolver.AUTO.equals(id)) {
            var result = ProfileResolver.resolve(project.getLocation().toFile().toPath(), id);
            if (result.missingProfile()) throw new IllegalStateException("The detected profile file is missing.");
            id = ProfileResolver.normalize(result.activeProfile());
        }
        return ProfileResolver.BASE.equals(id) ? ".env" : EnvironmentFiles.profileFile(id);
    }

    public static void setActiveProfile(IProject project, String profile) throws BackingStoreException {
        if (project == null || !project.isAccessible() || !getAvailableProfiles(project).contains(profile)) {
            throw new IllegalArgumentException("Select an available project profile.");
        }
        Preferences prefs = getPreferences(project);
        prefs.put(ACTIVE_PROFILE_KEY, identifier(profile));
        prefs.flush();
        ProfileToolbarRefresh.refresh();
    }

    private static Preferences getPreferences(IProject project) {
        return InstanceScope.INSTANCE.getNode(Activator.PLUGIN_ID).node(project.getName());
    }
}
