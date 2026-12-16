
package com.envsync.eclipse;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.IWorkspaceRoot;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.preferences.InstanceScope;

import org.eclipse.debug.core.DebugPlugin;
import org.eclipse.debug.core.ILaunchConfiguration;
import org.eclipse.debug.core.ILaunchConfigurationType;
import org.eclipse.debug.core.ILaunchConfigurationWorkingCopy;
import org.eclipse.debug.core.ILaunchManager;

import org.eclipse.jdt.launching.IJavaLaunchConfigurationConstants;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import org.osgi.service.prefs.Preferences;

import com.envsync.core.EnvFileParser;
import com.envsync.core.ProfileResolver;
import com.envsync.core.VariableInterpolator;
import com.envsync.eclipse.listeners.LaunchConfigListener;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless PDE integration tests for EnvSync.
 *
 * Runs inside an Eclipse workspace with a real project.
 * Verifies environment parsing, profile resolution,
 * interpolation and launch configuration preparation.
 */
class EnvSyncIntegrationTest {

    private static IProject project;
    private static IWorkspace workspace;

    private static final String TEST_PROFILE = "test";

    private static final String TEST_PROJECT_NAME =
            "envsync-test-" + UUID.randomUUID();

    /**
     * Creates an isolated workspace project and
     * environment files for integration testing.
     */
    @BeforeAll
    static void setupWorkspace() throws Exception {

        workspace = ResourcesPlugin.getWorkspace();

        assertNotNull(workspace);

        IWorkspaceRoot root = workspace.getRoot();

        NullProgressMonitor monitor =
                new NullProgressMonitor();

        project = root.getProject(TEST_PROJECT_NAME);

        if (!project.exists()) {
            project.create(monitor);
        }

        if (!project.isOpen()) {
            project.open(monitor);
        }

        assertTrue(project.isAccessible());

        // Create the base .env file.
        String content =
                "SPRING_PROFILES_ACTIVE=test\n"
                + "DB_HOST=localhost\n"
                + "DB_PORT=5432\n"
                + "DB_URL=jdbc:postgresql://${DB_HOST}:${DB_PORT}/mydb\n"
                + "API_KEY=${ENVSYNC_TEST_MISSING_SECRET_"
                + TEST_PROJECT_NAME.replace("-", "_")
                + ":-default-key}\n";

        writeEnvFile(".env", content);

        // Create the profile-specific .env file.
        String testContent =
                "DB_HOST=test-db\n"
                + "DB_PORT=5433\n"
                + "DEBUG=true\n";

        writeEnvFile(".env.test", testContent);

        // Explicitly select the test profile to avoid
        // interference from existing workspace preferences.
        Preferences prefs = InstanceScope.INSTANCE
                .getNode(Activator.PLUGIN_ID)
                .node(project.getName());

        prefs.put("activeProfile", TEST_PROFILE);
        prefs.flush();
    }

    /**
     * Removes test preferences and workspace resources.
     */
    @AfterAll
    static void teardownWorkspace() throws Exception {

        if (project == null) {
            return;
        }

        try {

            Preferences rootPrefs = InstanceScope.INSTANCE
                    .getNode(Activator.PLUGIN_ID);

            if (rootPrefs.nodeExists(project.getName())) {

                rootPrefs.node(project.getName())
                        .removeNode();

                rootPrefs.flush();
            }

        } finally {

            if (project.exists()) {
                project.delete(
                    true,
                    new NullProgressMonitor()
                );
            }
        }
    }

    /**
     * Creates or updates an environment file
     * using UTF-8 encoding.
     */
    private static void writeEnvFile(
            String fileName,
            String content) throws Exception {

        IFile file = project.getFile(fileName);

        try (ByteArrayInputStream input =
                new ByteArrayInputStream(
                    content.getBytes(StandardCharsets.UTF_8)
                )) {

            NullProgressMonitor monitor =
                    new NullProgressMonitor();

            if (file.exists()) {

                file.setContents(
                    input,
                    true,
                    false,
                    monitor
                );

            } else {

                file.create(
                    input,
                    true,
                    monitor
                );
            }
        }
    }

    /**
     * Resolves and merges environment files using
     * first-win precedence.
     */
    private Map<String, String> resolveAndMergeEnvFiles()
            throws Exception {

        Path projectPath =
                Paths.get(project.getLocationURI());

        ProfileResolver.ResolutionResult result =
                ProfileResolver.resolve(
                    projectPath,
                    TEST_PROFILE
                );

        Map<String, String> merged =
                new LinkedHashMap<>();

        for (Path file : result.filesToLoad()) {

            Map<String, String> parsed =
                    EnvFileParser.parse(file);

            parsed.forEach(merged::putIfAbsent);
        }

        return merged;
    }

    /**
     * Creates an isolated Java launch configuration
     * working copy.
     */
    private ILaunchConfigurationWorkingCopy
            createLaunchConfiguration(String name)
            throws Exception {

        ILaunchManager manager =
                DebugPlugin.getDefault().getLaunchManager();

        ILaunchConfigurationType type =
                manager.getLaunchConfigurationType(
                    IJavaLaunchConfigurationConstants
                        .ID_JAVA_APPLICATION
                );

        assertNotNull(
            type,
            "Java Application launch type must be available"
        );

        String uniqueName =
                manager.generateLaunchConfigurationName(
                    name
                );

        ILaunchConfigurationWorkingCopy workingCopy =
                type.newInstance(null, uniqueName);

        workingCopy.setAttribute(
            IJavaLaunchConfigurationConstants
                .ATTR_PROJECT_NAME,
            project.getName()
        );

        workingCopy.setAttribute(
            IJavaLaunchConfigurationConstants
                .ATTR_MAIN_TYPE_NAME,
            "test.Main"
        );

        return workingCopy;
    }

    /**
     * Reads environment variables from a launch
     * configuration using the standard Eclipse API.
     */
    private Map<String, String> getEnvironment(
            ILaunchConfiguration configuration)
            throws Exception {

        return configuration.getAttribute(
            ILaunchManager.ATTR_ENVIRONMENT_VARIABLES,
            Map.<String, String>of()
        );
    }

    /**
     * Verifies environment file parsing and
     * profile-specific precedence.
     */
    @Test
    void testEnvFileParserIntegration() throws Exception {

        Path projectPath =
                Paths.get(project.getLocationURI());

        ProfileResolver.ResolutionResult result =
                ProfileResolver.resolve(
                    projectPath,
                    TEST_PROFILE
                );

        assertEquals(
            TEST_PROFILE,
            result.activeProfile()
        );

        assertEquals(
            2,
            result.filesToLoad().size()
        );

        // Profile-specific file must load before base.
        assertEquals(
            ".env.test",
            result.filesToLoad()
                    .get(0)
                    .getFileName()
                    .toString()
        );

        assertEquals(
            ".env",
            result.filesToLoad()
                    .get(1)
                    .getFileName()
                    .toString()
        );

        Map<String, String> merged =
                resolveAndMergeEnvFiles();

        // Profile-specific values override base values.
        assertEquals(
            "test-db",
            merged.get("DB_HOST")
        );

        assertEquals(
            "5433",
            merged.get("DB_PORT")
        );

        // Profile-specific variable.
        assertEquals(
            "true",
            merged.get("DEBUG")
        );

        // Base variable is preserved.
        assertEquals(
            "test",
            merged.get("SPRING_PROFILES_ACTIVE")
        );
    }

    /**
     * Verifies interpolation after profile merging.
     */
    @Test
    void testVariableInterpolation() throws Exception {

        Map<String, String> merged =
                resolveAndMergeEnvFiles();

        Map<String, String> resolved =
                VariableInterpolator.interpolateAll(merged);

        assertEquals(
            "jdbc:postgresql://test-db:5433/mydb",
            resolved.get("DB_URL")
        );

        assertEquals(
            "default-key",
            resolved.get("API_KEY")
        );

        assertEquals(
            "test-db",
            resolved.get("DB_HOST")
        );

        assertEquals(
            "5433",
            resolved.get("DB_PORT")
        );
    }

    /**
     * Verifies that enabled EnvSync configurations
     * receive resolved environment variables in an
     * unsaved working copy.
     */
    @Test
    void testLaunchConfigInjection() throws Exception {

        ILaunchConfigurationWorkingCopy workingCopy =
                createLaunchConfiguration(
                    "EnvSync Test Launch"
                );

        workingCopy.setAttribute(
            LaunchConfigListener.ATTR_ENV_SYNC_ENABLED,
            true
        );

        // Existing manually configured variables.
        Map<String, String> existingEnv =
                new LinkedHashMap<>();

        existingEnv.put("LOG_LEVEL", "DEBUG");
        existingEnv.put("DB_HOST", "manual-host");

        workingCopy.setAttribute(
            ILaunchManager.ATTR_ENVIRONMENT_VARIABLES,
            existingEnv
        );

        ILaunchConfiguration config =
                workingCopy.doSave();

        try {

            LaunchConfigListener listener =
                    new LaunchConfigListener();

            ILaunchConfiguration preparedConfig =
                    listener.prepareLaunchConfiguration(
                        config,
                        new NullProgressMonitor()
                    );

            assertNotNull(preparedConfig);

            assertNotSame(
                config,
                preparedConfig
            );

            assertInstanceOf(
                ILaunchConfigurationWorkingCopy.class,
                preparedConfig
            );

            Map<String, String> envMap =
                    getEnvironment(preparedConfig);

            assertFalse(envMap.isEmpty());

            assertEquals(
                TEST_PROFILE,
                envMap.get("ENVSYNC_PROFILE")
            );

            assertEquals(
                "test-db",
                envMap.get("DB_HOST")
            );

            assertEquals(
                "5433",
                envMap.get("DB_PORT")
            );

            assertEquals(
                "jdbc:postgresql://test-db:5433/mydb",
                envMap.get("DB_URL")
            );

            assertEquals(
                "default-key",
                envMap.get("API_KEY")
            );

            assertEquals(
                "true",
                envMap.get("DEBUG")
            );

            // Unrelated existing variables must survive.
            assertEquals(
                "DEBUG",
                envMap.get("LOG_LEVEL")
            );

            // Original configuration must remain unchanged.
            Map<String, String> originalEnv =
                    getEnvironment(config);

            assertEquals(existingEnv, originalEnv);

            assertEquals(
                "manual-host",
                originalEnv.get("DB_HOST")
            );

            assertFalse(
                originalEnv.containsKey("API_KEY")
            );

            assertFalse(
                originalEnv.containsKey("DB_URL")
            );

        } finally {

            if (config.exists()) {
                config.delete();
            }
        }
    }

    /**
     * Verifies that disabling EnvSync prevents
     * environment preparation.
     */
    @Test
    void testLaunchConfigListenerEnabledFlag()
            throws Exception {

        ILaunchConfigurationWorkingCopy workingCopy =
                createLaunchConfiguration(
                    "EnvSync Disabled Launch"
                );

        workingCopy.setAttribute(
            LaunchConfigListener.ATTR_ENV_SYNC_ENABLED,
            false
        );

        Map<String, String> existingEnv =
                Map.of("EXISTING_VARIABLE", "existing-value");

        workingCopy.setAttribute(
            ILaunchManager.ATTR_ENVIRONMENT_VARIABLES,
            existingEnv
        );

        ILaunchConfiguration config =
                workingCopy.doSave();

        try {

            assertFalse(
                LaunchConfigListener.isEnabled(config)
            );

            LaunchConfigListener listener =
                    new LaunchConfigListener();

            ILaunchConfiguration preparedConfig =
                    listener.prepareLaunchConfiguration(
                        config,
                        new NullProgressMonitor()
                    );

            // Disabled configuration must not be replaced.
            assertSame(
                config,
                preparedConfig
            );

            Map<String, String> env =
                    getEnvironment(preparedConfig);

            assertEquals(existingEnv, env);

            assertFalse(
                env.containsKey("ENVSYNC_PROFILE")
            );

            assertFalse(
                env.containsKey("API_KEY")
            );

        } finally {

            if (config.exists()) {
                config.delete();
            }
        }
    }

    /**
     * Verifies that EnvSync is enabled by default.
     */
    @Test
    void testEnvSyncEnabledByDefault() throws Exception {

        ILaunchConfigurationWorkingCopy workingCopy =
                createLaunchConfiguration(
                    "EnvSync Default Launch"
                );

        // Do not explicitly set ATTR_ENV_SYNC_ENABLED.

        ILaunchConfiguration config =
                workingCopy.doSave();

        try {

            assertTrue(
                LaunchConfigListener.isEnabled(config)
            );

        } finally {

            if (config.exists()) {
                config.delete();
            }
        }
    }

    /**
     * Verifies that an already cancelled monitor
     * prevents environment preparation.
     */
    @Test
    void testCancelledLaunchPreparation()
            throws Exception {

        ILaunchConfigurationWorkingCopy workingCopy =
                createLaunchConfiguration(
                    "EnvSync Cancelled Launch"
                );

        workingCopy.setAttribute(
            LaunchConfigListener.ATTR_ENV_SYNC_ENABLED,
            true
        );

        ILaunchConfiguration config =
                workingCopy.doSave();

        try {

            NullProgressMonitor monitor =
                    new NullProgressMonitor();

            monitor.setCanceled(true);

            LaunchConfigListener listener =
                    new LaunchConfigListener();

            ILaunchConfiguration preparedConfig =
                    listener.prepareLaunchConfiguration(
                        config,
                        monitor
                    );

            assertSame(
                config,
                preparedConfig
            );

            assertTrue(
                getEnvironment(preparedConfig).isEmpty()
            );

        } finally {

            if (config.exists()) {
                config.delete();
            }
        }
    }

    /**
     * Verifies that changing the enabled flag
     * persists the corresponding configuration setting.
     */
    @Test
    void testSetEnabledFlag() throws Exception {

        ILaunchConfigurationWorkingCopy workingCopy =
                createLaunchConfiguration(
                    "EnvSync Toggle Launch"
                );

        ILaunchConfiguration config =
                workingCopy.doSave();

        try {

            LaunchConfigListener.setEnabled(
                config,
                false
            );

            assertFalse(
                LaunchConfigListener.isEnabled(config)
            );

            LaunchConfigListener.setEnabled(
                config,
                true
            );

            assertTrue(
                LaunchConfigListener.isEnabled(config)
            );

        } finally {

            if (config.exists()) {
                config.delete();
            }
        }
    }

    @Test
    void relaunchFollowsProjectOrPinsProfileWithoutSavingValues() throws Exception {
        var preferences = InstanceScope.INSTANCE.getNode(Activator.PLUGIN_ID).node(project.getName());
        var listener = new LaunchConfigListener();
        var config = createLaunchConfiguration("EnvSync relaunch").doSave();
        try {
            writeEnvFile(".env.alternate", "DB_HOST=alternate\nONLY_ALT=yes\n");
            preferences.put("activeProfile", "alternate");
            var first = listener.prepareLaunchConfiguration(config, null);
            assertEquals("alternate", getEnvironment(first).get("DB_HOST"));

            preferences.put("activeProfile", TEST_PROFILE);
            var second = listener.prepareLaunchConfiguration(config, null);
            assertEquals("test-db", getEnvironment(second).get("DB_HOST"));
            assertFalse(getEnvironment(second).containsKey("ONLY_ALT"));

            var fixed = config.getWorkingCopy();
            fixed.setAttribute(LaunchConfigListener.ATTR_FIXED_PROFILE, "alternate");
            config = fixed.doSave();
            assertEquals("alternate", getEnvironment(listener.prepareLaunchConfiguration(config, null)).get("DB_HOST"));
            writeEnvFile(".env.alternate", "DB_HOST=updated\n");
            var result = getEnvironment(listener.prepareLaunchConfiguration(config, null));
            assertEquals("updated", result.get("DB_HOST"));
            assertFalse(result.containsKey("ONLY_ALT"));
            assertTrue(getEnvironment(config).isEmpty());
            assertEquals(TEST_PROFILE, preferences.get("activeProfile", ""));
        } finally {
            preferences.put("activeProfile", TEST_PROFILE);
            config.delete();
        }
    }

    @Test
    void rejectUnsafeProfileNames() {
        for (String invalid : List.of("", " ", "dev ", "..", "../x", "a/b", "a\\b", "C:x",
                ".hidden", "x..y", "end.", "LOCAL", "example", "default", "x".repeat(251))) {
            assertThrows(IllegalArgumentException.class, () -> EnvironmentFiles.profileFile(invalid));
        }
        assertEquals(".env.qa-2.eu_west", EnvironmentFiles.profileFile("qa-2.eu_west"));
    }

    @Test
    void createDiscoverRenameAndProtectFiles() throws Exception {
        var sample = workspace.getRoot().getProject("EnvSyncFiles-" + UUID.randomUUID());
        sample.create(null);
        try {
            sample.open(null);
            var root = sample.getLocation().toFile().toPath();
            assertTrue(EnvironmentFiles.discover(sample).isEmpty());
            var base = EnvironmentFiles.create(sample, ".env", EnvironmentFiles.Template.STARTER_COMMENTS);
            assertTrue(base.isAccessible());
            var original = Files.readAllBytes(root.resolve(".env"));
            assertTrue(original.length > 0);
            assertThrows(java.io.IOException.class,
                    () -> EnvironmentFiles.create(sample, ".env", EnvironmentFiles.Template.EMPTY));
            assertArrayEquals(original, Files.readAllBytes(root.resolve(".env")));
            assertThrows(IllegalArgumentException.class,
                    () -> EnvironmentFiles.create(sample, "../escape", EnvironmentFiles.Template.EMPTY));
            assertThrows(java.io.IOException.class,
                    () -> EnvironmentFiles.create(sample, ".env.qa", EnvironmentFiles.Template.EXAMPLE));
            assertFalse(Files.exists(root.resolve(".env.qa")));
            Files.writeString(root.resolve(".env.example"), "# Sample\nKEY=placeholder\n");
            Files.writeString(root.resolve(".environment"), "");
            Files.createDirectory(root.resolve(".env.directory"));
            EnvironmentFiles.create(sample, ".env.local", EnvironmentFiles.Template.EMPTY);
            assertEquals(0, Files.size(root.resolve(".env.local")));
            EnvironmentFiles.create(sample, ".env.qa", EnvironmentFiles.Template.EXAMPLE);
            assertEquals(-1L, Files.mismatch(root.resolve(".env.example"), root.resolve(".env.qa")));
            assertEquals(List.of(".env", ".env.example", ".env.local", ".env.qa"),
                    EnvironmentFiles.discover(sample));
            Files.move(root.resolve(".env.qa"), root.resolve(".env.stage"));
            assertThrows(java.io.IOException.class,
                    () -> EnvironmentFiles.create(sample, ".env.stage", EnvironmentFiles.Template.EMPTY));
            assertEquals(List.of(".env", ".env.example", ".env.local", ".env.stage"),
                    EnvironmentFiles.discover(sample));
            Files.delete(root.resolve(".env.stage"));
            assertEquals(List.of(".env", ".env.example", ".env.local"), EnvironmentFiles.discover(sample));
        } finally {
            sample.delete(true, true, null);
        }
    }

    @Test
    void managerTracksWinningAndOverriddenSources() throws Exception {
        var sample = workspace.getRoot().getProject("EnvSyncManager-" + UUID.randomUUID());
        sample.create(null);
        try {
            sample.open(null);
            var root = sample.getLocation().toFile().toPath();
            Files.writeString(root.resolve(".env"), "HOST=base\nURL=https://${HOST}\n");
            Files.writeString(root.resolve(".env.dev"), "HOST=dev\nOTHER=only-dev\n");
            Files.writeString(root.resolve(".env.local"), "HOST=local\n");
            Files.writeString(root.resolve(".env.qa"), "INACTIVE=ignored\n");
            Files.writeString(root.resolve(".env.example"), "TEMPLATE=ignored\n");
            var env = EnvironmentSnapshot.load(sample, "dev");
            assertEquals(List.of(".env.local", ".env.dev", ".env"), env.loaded());
            assertEquals(".env.local", env.source("HOST"));
            assertEquals(".env", env.source("URL"));
            assertEquals("https://local", env.values().get("URL"));
            assertEquals("Computed", env.source("ENVSYNC_PROFILE"));
            assertFalse(env.values().containsKey("INACTIVE"));
            assertFalse(env.values().containsKey("TEMPLATE"));
            assertEquals(env.values(), LaunchConfigListener.resolveEnvVarsForProject(sample, "dev"));
            var hosts = env.rows().stream().filter(r -> r.key().equals("HOST")).toList();
            assertEquals(3, hosts.size());
            assertTrue(hosts.getFirst().matches(" host "));
            assertTrue(hosts.getFirst().matches(".ENV.LOCAL"));
            assertFalse(hosts.getFirst().matches("https://local"));
            assertFalse(hosts.getFirst().overridden());
            assertTrue(hosts.get(1).overridden());
            assertEquals("dev", env.display(hosts.get(1)));
            assertEquals("local", env.display(hosts.getFirst()));
            assertEquals("https://local", env.display(new EnvironmentSnapshot.Row("URL", ".env", false)));
            assertThrows(java.io.IOException.class, () -> env.edit(
                    new EnvironmentSnapshot.Row("ENVSYNC_PROFILE", "Computed", false)));
        } finally {
            sample.delete(true, true, null);
        }
    }

    @Test
    void managerEditsOnlyTheOriginalDefinitionAndRejectsStaleSaves() throws Exception {
        var sample = workspace.getRoot().getProject("EnvSyncEdit-" + UUID.randomUUID());
        sample.create(null);
        try {
            sample.open(null);
            var root = sample.getLocation().toFile().toPath();
            var base = root.resolve(".env");
            String input = "# preserve\r\n  export HOST =\"base\"  # original\r\nHOST=duplicate\r\nURL=${HOST}";
            Files.writeString(base, input);
            Files.writeString(root.resolve(".env.dev"), "HOST=dev\n");
            sample.refreshLocal(IProject.DEPTH_ONE, null);
            var env = EnvironmentSnapshot.load(sample, "dev");
            var row = new EnvironmentSnapshot.Row("HOST", ".env", true);
            var edit = env.edit(row);
            assertEquals("\"base\"", edit.rawValue());
            assertThrows(IllegalArgumentException.class, () -> edit.save("one\nOTHER=two"));
            assertEquals(input, Files.readString(base));
            edit.save("\"updated\"");
            assertEquals(input.replace("\"base\"", "\"updated\""), Files.readString(base));
            assertEquals("HOST=dev\n", Files.readString(root.resolve(".env.dev")));
            assertEquals("dev", EnvironmentSnapshot.load(sample, "dev").values().get("URL"));
            assertEquals("updated", EnvironmentSnapshot.load(sample, "default").values().get("URL"));
            assertThrows(java.io.IOException.class, () -> edit.save("stale"));
            assertEquals(input.replace("\"base\"", "\"updated\""), Files.readString(base));
        } finally {
            sample.delete(true, true, null);
        }
    }

    @Test
    void launchAndProjectProfileModesRecoverWithoutRewritingPreferences() throws Exception {
        var prefs = InstanceScope.INSTANCE.getNode(Activator.PLUGIN_ID).node(project.getName());
        var config = createLaunchConfiguration("EnvSync profile precedence");
        var listener = new LaunchConfigListener();
        var extra = project.getFile(".env.phase5");
        try {
            writeEnvFile(".env.phase5", "ONLY_PHASE5=yes\n");
            config.setAttribute(IJavaLaunchConfigurationConstants.ATTR_PROGRAM_ARGUMENTS, "--spring.profiles.active=phase5");
            config.setAttribute(IJavaLaunchConfigurationConstants.ATTR_VM_ARGUMENTS, "-Dspring.profiles.active=test");
            prefs.remove("activeProfile");
            assertEquals("Auto-detect", ProfileService.getActiveProfile(project));
            assertEquals("yes", getEnvironment(listener.prepareLaunchConfiguration(config, null)).get("ONLY_PHASE5"));
            prefs.put("activeProfile", "default");
            assertEquals("Base only", ProfileService.getActiveProfile(project));
            assertFalse(getEnvironment(listener.prepareLaunchConfiguration(config, null)).containsKey("ONLY_PHASE5"));
            prefs.put("activeProfile", "test");
            assertEquals("test-db", getEnvironment(listener.prepareLaunchConfiguration(config, null)).get("DB_HOST"));
            config.setAttribute(LaunchConfigListener.ATTR_FIXED_PROFILE, "phase5");
            assertEquals("yes", getEnvironment(listener.prepareLaunchConfiguration(config, null)).get("ONLY_PHASE5"));
            prefs.put("activeProfile", "phase5");
            extra.delete(true, null);
            assertEquals("Base only", ProfileService.getActiveProfile(project));
            assertEquals("phase5", prefs.get("activeProfile", ""));
            assertFalse(getEnvironment(listener.prepareLaunchConfiguration(config, null)).containsKey("ONLY_PHASE5"));
            writeEnvFile(".env.phase5", "ONLY_PHASE5=restored\n");
            assertEquals("phase5", ProfileService.getActiveProfile(project));
            assertEquals("restored", getEnvironment(listener.prepareLaunchConfiguration(config, null)).get("ONLY_PHASE5"));
            writeEnvFile(".env.phase5", "invalid assignment\n");
            assertSame(config, listener.prepareLaunchConfiguration(config, null));
        } finally {
            prefs.put("activeProfile", TEST_PROFILE);
            if (extra.exists()) extra.delete(true, null);
        }
    }

    @Test
    void propertyChangesPreserveInheritedValuesAndRejectStaleState() throws Exception {
        var sample = workspace.getRoot().getProject("EnvSyncProps-" + UUID.randomUUID());
        sample.create(null);
        try {
            sample.open(null);
            var root = sample.getLocation().toFile().toPath();
            var base = root.resolve(".env");
            Files.writeString(base, "INHERITED=synthetic\n");
            var target = root.resolve(".env.qa");
            Files.writeString(target, "# notes\nEDIT=old\n");
            sample.refreshLocal(IProject.DEPTH_ONE, null);
            ProfileService.setActiveProfile(sample, "qa");
            var snapshot = EnvironmentSnapshot.load(sample, "");
            var edits = new LinkedHashMap<>(snapshot.fileValues());
            edits.put("NEW", "added");
            edits.put("EDIT", "updated");
            snapshot.saveEdits(edits);
            assertEquals("# notes\nEDIT=\"updated\"\nNEW=\"added\"\n", Files.readString(target));
            assertThrows(java.io.IOException.class, () -> snapshot.saveEdits(edits));
            var fresh = EnvironmentSnapshot.load(sample, "");
            ProfileService.setActiveProfile(sample, ProfileService.BASE);
            assertThrows(java.io.IOException.class, () -> fresh.saveEdits(edits));
            assertEquals("INHERITED=synthetic\n", Files.readString(base));
        } finally {
            InstanceScope.INSTANCE.getNode(Activator.PLUGIN_ID).node(sample.getName()).removeNode();
            sample.delete(true, true, null);
        }
    }

    @Test
    void sharedLaunchKeepsOnlyManualEnvironmentAfterPreparation() throws Exception {
        var copy = createLaunchConfiguration("EnvSyncShared");
        copy.setContainer(project);
        copy.setAttribute(ILaunchManager.ATTR_ENVIRONMENT_VARIABLES, Map.of("MANUAL_ONLY", "manual"));
        copy.setAttribute(LaunchConfigListener.ATTR_FIXED_PROFILE, "canary");
        var config = copy.doSave();
        var profile = project.getFile(".env.canary");
        try {
            writeEnvFile(".env.canary", "R1_TOKEN=synthetic-canary\n");
            var file = config.getFile().getLocation().toFile().toPath();
            String before = Files.readString(file);
            var prepared = new LaunchConfigListener().prepareLaunchConfiguration(config, null);
            assertEquals("synthetic-canary", getEnvironment(prepared).get("R1_TOKEN"));
            assertEquals("manual", getEnvironment(prepared).get("MANUAL_ONLY"));
            assertEquals(Map.of("MANUAL_ONLY", "manual"), getEnvironment(config));
            assertEquals(before, Files.readString(file));
            assertFalse(before.contains("synthetic-canary"));
        } finally {
            if (profile.exists()) profile.delete(true, null);
            config.delete();
        }
    }
}
