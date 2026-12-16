package com.envsync.eclipse.listeners;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IWorkspaceRoot;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.debug.core.DebugPlugin;
import org.eclipse.debug.core.ILaunchConfiguration;
import org.eclipse.debug.core.ILaunchConfigurationListener;
import org.eclipse.debug.core.ILaunchConfigurationWorkingCopy;
import org.eclipse.debug.core.ILaunchManager;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.IType;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.JavaModelException;
import org.eclipse.jdt.launching.IJavaLaunchConfigurationConstants;

import com.envsync.core.SpringProfiles;
import com.envsync.eclipse.Activator;
import com.envsync.eclipse.EnvironmentSnapshot;

/**
 * Listens for launch configuration lifecycle events and
 * prepares environment variables from project .env files.
 *
 * Environment preparation must be explicitly invoked by
 * a supported launch integration before process creation.
 */
public final class LaunchConfigListener
        implements ILaunchConfigurationListener {

    // Absence means follow the current project preference on each launch.
    public static final String ATTR_FIXED_PROFILE = Activator.PLUGIN_ID + ".fixedProfile";

    public static final String ATTR_ENV_SYNC_ENABLED =
            "envSyncEnabled";

    public static final String ATTR_ENVIRONMENT_VARIABLES =
            ILaunchManager.ATTR_ENVIRONMENT_VARIABLES;

    /**
     * Called when an existing launch configuration changes.
     */
    @Override
    public void launchConfigurationChanged(
            ILaunchConfiguration configuration) {

        // Reserved for future cache invalidation.
    }

    /**
     * Called when a launch configuration is added.
     */
    @Override
    public void launchConfigurationAdded(
            ILaunchConfiguration configuration) {

        // No automatic modification required.
    }

    /**
     * Called when a launch configuration is removed.
     */
    @Override
    public void launchConfigurationRemoved(
            ILaunchConfiguration configuration) {

        // Reserved for future cache cleanup.
    }

    /**
     * Prepares a launch configuration with environment variables
     * resolved from the project's .env files.
     *
     * The returned working copy is intentionally not saved,
     * preventing resolved secrets from being persisted.
     *
     * The caller must use the returned configuration
     * when performing the actual launch.
     *
     * @param configuration original launch configuration
     * @param monitor progress monitor, may be null
     * @return original or prepared launch configuration
     * @throws CoreException if configuration access fails
     */
    public ILaunchConfiguration prepareLaunchConfiguration(
            ILaunchConfiguration configuration,
            IProgressMonitor monitor) throws CoreException {

        if (configuration == null) {
            throw new IllegalArgumentException(
                "Launch configuration must not be null"
            );
        }

        if (monitor != null && monitor.isCanceled()) {
            return configuration;
        }

        if (!isEnabled(configuration)) {
            return configuration;
        }

        IProject project = getProject(configuration);

        if (project == null || !project.isAccessible()) {
            return configuration;
        }

        Map<String, String> envVars =
                resolveEnvVarsForProject(project, configuration.getAttribute(ATTR_FIXED_PROFILE, ""), configuration);

        if (envVars.isEmpty()) {
            return configuration;
        }

        if (monitor != null && monitor.isCanceled()) {
            return configuration;
        }

        return applyEnvVars(configuration, envVars);
    }

    /**
     * Gets the Eclipse project associated with a launch configuration.
     *
     * @param configuration the launch configuration
     * @return the associated project, or null if not found
     * @throws CoreException if configuration access fails
     */
    public static IProject getProject(ILaunchConfiguration configuration) throws CoreException {
        IWorkspaceRoot workspaceRoot = ResourcesPlugin.getWorkspace().getRoot();

        // Resolve using the explicit Java project attribute.
        String projectName = configuration.getAttribute(
            IJavaLaunchConfigurationConstants.ATTR_PROJECT_NAME,
            ""
        );

        if (!projectName.isBlank()) {
            IProject project = workspaceRoot.getProject(projectName);
            return project.isAccessible() ? project : null;
        }

        // Fall back to resources associated with the configuration.
        var mappedResources = configuration.getMappedResources();
        IProject mappedProject = null;

        if (mappedResources != null) {
            for (var resource : mappedResources) {
                IProject project = resource.getProject();
                if (project == null || !project.isAccessible()) {
                    continue;
                }
                if (mappedProject != null && !mappedProject.equals(project)) {
                    return null;
                }
                mappedProject = project;
            }
            if (mappedProject != null) {
                return mappedProject;
            }
        }

        // Fall back to locating the configured main Java type.
        String mainType = configuration.getAttribute(
            IJavaLaunchConfigurationConstants.ATTR_MAIN_TYPE_NAME,
            ""
        );

        if (mainType.isBlank()) {
            return null;
        }

        return findProjectByMainType(workspaceRoot, mainType);
    }

    /**
     * Searches accessible Java projects for the main type.
     *
     * Returns null when the type cannot be located uniquely.
     */
    private static IProject findProjectByMainType(
            IWorkspaceRoot workspaceRoot,
            String mainType) throws CoreException {

        IProject matchedProject = null;

        IJavaProject[] javaProjects = JavaCore.create(workspaceRoot).getJavaProjects();

        for (IJavaProject javaProject : javaProjects) {
            IProject project = javaProject.getProject();
            if (!project.isAccessible()) {
                continue;
            }
            try {
                IType type = javaProject.findType(mainType);
                if (type == null || !type.exists()) {
                    continue;
                }
                // Only accept types owned by this project.
                if (!javaProject.equals(type.getJavaProject()) || type.isBinary()) {
                    continue;
                }
                // Do not guess when multiple projects match.
                if (matchedProject != null && !matchedProject.equals(project)) {
                    return null;
                }
                matchedProject = project;
            } catch (JavaModelException e) {
                Activator.logError(
                    "EnvSync: Java type lookup failed", e
                );
            }
        }
        return matchedProject;
    }

    /**
     * Resolves environment variables for a project without requiring a launch configuration.
     * Shared by the launch tab preview and both launch delegates.
     *
     * @param project the Eclipse project
     * @param fixedProfile empty to follow the project
     * @return map of resolved environment variables, or empty map if not applicable
     */
    public static Map<String, String> resolveEnvVarsForProject(IProject project, String fixedProfile) {
        return resolveEnvVarsForProject(project, fixedProfile, null);
    }

    public static Map<String, String> resolveEnvVarsForProject(IProject project, String fixedProfile,
            ILaunchConfiguration configuration) {
        return resolveSnapshot(project, fixedProfile, configuration)
                .map(EnvironmentSnapshot::values).orElseGet(Map::of);
    }

    /** Resolve values and their defining files together, using the launch's profile hints. */
    public static Optional<EnvironmentSnapshot> resolveSnapshot(IProject project, String fixedProfile,
            ILaunchConfiguration configuration) {
        if (project == null || !project.isAccessible() || project.getLocationURI() == null) {
            return Optional.empty();
        }
        try {
            // Only local filesystem projects are supported.
            if (!"file".equalsIgnoreCase(project.getLocationURI().getScheme())) {
                return Optional.empty();
            }
            var hints = configuration == null ? SpringProfiles.Hints.project() : springHints(configuration);
            var snapshot = EnvironmentSnapshot.load(project, fixedProfile, hints);
            if (snapshot.missingProfile()) {
                Activator.logInfo("EnvSync: Profile file unavailable. Using base and local files.");
            }
            return Optional.of(snapshot);
        } catch (Exception e) {
            Activator.logInfo("EnvSync: Could not read launch environment (" + e.getClass().getSimpleName() + ")");
            return Optional.empty();
        }
    }

    private static SpringProfiles.Hints springHints(ILaunchConfiguration config) throws CoreException {
        String program = config.getAttribute(IJavaLaunchConfigurationConstants.ATTR_PROGRAM_ARGUMENTS, "");
        String vm = config.getAttribute(IJavaLaunchConfigurationConstants.ATTR_VM_ARGUMENTS, "");
        Map<String, String> env = config.getAttribute(ATTR_ENVIRONMENT_VARIABLES, Map.<String, String>of());
        boolean append = config.getAttribute(ILaunchManager.ATTR_APPEND_ENVIRONMENT_VARIABLES, true);
        return new SpringProfiles.Hints(
                SpringProfiles.argument(DebugPlugin.parseArguments(program), "--"),
                config.getAttribute("spring.boot.profile", ""),
                SpringProfiles.argument(DebugPlugin.parseArguments(vm), "-D"),
                env.get("SPRING_PROFILES_ACTIVE"), append ? System.getenv("SPRING_PROFILES_ACTIVE") : null);
    }

    /**
     * Merges resolved variables into a launch working copy.
     *
     * Merge precedence:
     * 1. Resolved .env variables.
     * 2. Existing launch configuration variables.
     *
     * Existing variables that are not present in .env
     * are preserved.
     */
    private ILaunchConfigurationWorkingCopy applyEnvVars(
            ILaunchConfiguration configuration,
            Map<String, String> envVars)
            throws CoreException {

        Map<String, String> existing =
                new LinkedHashMap<>(
                    configuration.getAttribute(
                        ATTR_ENVIRONMENT_VARIABLES,
                        Map.<String, String>of()
                    )
                );

        // Resolved .env variables override matching
        // existing launch configuration variables.
        existing.putAll(envVars);

        ILaunchConfigurationWorkingCopy workingCopy =
                configuration.getWorkingCopy();

        workingCopy.setAttribute(
            ATTR_ENVIRONMENT_VARIABLES,
            existing
        );

        // Do not call doSave() here.
        // Resolved environment values must remain temporary.
        return workingCopy;
    }

    /**
     * Enables or disables EnvSync for a launch configuration.
     *
     * Only the enabled preference is intentionally saved.
     */
    public static void setEnabled(
            ILaunchConfiguration configuration,
            boolean enabled) throws CoreException {

        ILaunchConfigurationWorkingCopy workingCopy =
                configuration.getWorkingCopy();

        workingCopy.setAttribute(
            ATTR_ENV_SYNC_ENABLED,
            enabled
        );

        workingCopy.doSave();
    }

    /**
     * Checks whether EnvSync is enabled.
     *
     * EnvSync is enabled by default.
     */
    public static boolean isEnabled(
            ILaunchConfiguration configuration) {

        if (configuration == null) {
            return false;
        }

        try {

            return configuration.getAttribute(
                ATTR_ENV_SYNC_ENABLED,
                true
            );

        } catch (CoreException e) {

            Activator.logError(
                "EnvSync: Failed to read enabled state",
                e
            );

            // Avoid modifying launches when their
            // configuration cannot be read reliably.
            return false;
        }
    }
}
