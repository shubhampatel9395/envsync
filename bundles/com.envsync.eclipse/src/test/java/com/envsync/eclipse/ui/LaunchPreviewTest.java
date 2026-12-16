package com.envsync.eclipse.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;

import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.Platform;
import org.eclipse.debug.core.DebugPlugin;
import org.eclipse.debug.core.ILaunchManager;
import org.eclipse.jdt.launching.IJavaLaunchConfigurationConstants;
import org.junit.jupiter.api.Test;

import com.envsync.core.ProfileResolver;
import com.envsync.eclipse.listeners.LaunchConfigListener;

class LaunchPreviewTest {
    @Test
    void previewTracksWinningDefinitionsAndLaunchHints() throws Exception {
        var project = ResourcesPlugin.getWorkspace().getRoot().getProject("EnvSyncPreview-" + UUID.randomUUID());
        project.create(null);
        try {
            project.open(null);
            var root = project.getLocation().toFile().toPath();
            Files.writeString(root.resolve(".env"), "HOST=base\nURL=https://${HOST}\nLEVEL=INFO\n");
            Files.writeString(root.resolve(".env.dev"), "HOST=dev\n");
            Files.writeString(root.resolve(".env.qa"), "HOST=qa\n");
            Files.writeString(root.resolve(".env.local"), "LEVEL=DEBUG\n");
            var type = DebugPlugin.getDefault().getLaunchManager()
                    .getLaunchConfigurationType(IJavaLaunchConfigurationConstants.ID_JAVA_APPLICATION);
            var config = type.newInstance(null, project.getName());
            config.setAttribute("spring.boot.profile", "dev");
            var rows = LaunchPreviewRow.load(project, ProfileResolver.AUTO, config);
            assertEquals(4, rows.size());
            assertTrue(rows.contains(new LaunchPreviewRow("HOST", "dev", ".env.dev")));
            assertTrue(rows.contains(new LaunchPreviewRow("URL", "https://dev", ".env")));
            assertTrue(rows.contains(new LaunchPreviewRow("LEVEL", "DEBUG", ".env.local")));
            assertTrue(rows.contains(new LaunchPreviewRow("ENVSYNC_PROFILE", "dev", "Computed")));
            assertTrue(rows.stream().allMatch(row -> row.toString().equals(row.key())));
            var fixed = LaunchPreviewRow.load(project, "qa", config);
            assertTrue(fixed.contains(new LaunchPreviewRow("HOST", "qa", ".env.qa")));
            assertTrue(fixed.contains(new LaunchPreviewRow("URL", "https://qa", ".env")));
            assertEquals(LaunchConfigListener.resolveEnvVarsForProject(project, "qa", config).size(), fixed.size());
            Files.delete(root.resolve(".env.local"));
            assertTrue(LaunchPreviewRow.load(project, "qa", config).contains(new LaunchPreviewRow("LEVEL", "INFO", ".env")));
            assertTrue(LaunchPreviewRow.load(null, "", config).isEmpty());
        } finally {
            project.delete(true, true, null);
        }
    }

    @Test
    void delegateNamesLeaveTheLauncherSuffixToEclipse() throws Exception {
        var registry = Platform.getExtensionRegistry();
        var delegates = registry.getConfigurationElementsFor("org.eclipse.debug.core.launchDelegates");
        for (String suffix : Set.of("java", "springBoot")) {
            String id = "com.envsync.eclipse.launch." + suffix;
            var extension = Arrays.stream(delegates).filter(e -> id.equals(e.getAttribute("id")))
                    .findFirst().orElseThrow();
            String name = suffix.equals("java") ? "EnvSync Java" : "EnvSync Spring Boot";
            assertEquals(name, extension.getAttribute("name"));
        }
        var type = DebugPlugin.getDefault().getLaunchManager()
                .getLaunchConfigurationType(IJavaLaunchConfigurationConstants.ID_JAVA_APPLICATION);
        var java = Arrays.stream(type.getDelegates(Set.of(ILaunchManager.RUN_MODE)))
                .filter(d -> "com.envsync.eclipse.launch.java".equals(d.getId())).findFirst().orElseThrow();
        assertFalse(java.getName().contains("Launcher Launcher"));
    }
}
