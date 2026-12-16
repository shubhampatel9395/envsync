package check;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.engine.JupiterTestEngine;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.core.LauncherConfig;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;

/** Runs in a disposable fragment so package-private tests use the real host class loader. */
public final class WorkspaceSuite {
    public static void run() throws Exception {
        Path dir = Path.of(System.getProperty("test.classes"));
        var request = LauncherDiscoveryRequestBuilder.request();
        try (var files = Files.walk(dir)) {
            files.filter(f -> f.toString().endsWith("Test.class")).forEach(f -> {
                String name = dir.relativize(f).toString().replace(java.io.File.separatorChar, '.');
                request.selectors(DiscoverySelectors.selectClass(name.substring(0, name.length() - 6)));
            });
        }
        var config = LauncherConfig.builder().enableTestEngineAutoRegistration(false)
                .addTestEngines(new JupiterTestEngine()).build();
        var listener = new SummaryGeneratingListener();
        LauncherFactory.create(config).execute(request.build(), listener);
        var result = listener.getSummary();
        long passed = result.getTestsSucceededCount();
        long total = result.getTestsFoundCount();
        System.out.printf("Equinox: %d/%d passed, %d skipped%n", passed, total, result.getTestsSkippedCount());
        for (var failure : result.getFailures()) {
            System.err.println(failure.getTestIdentifier().getDisplayName() + " "
                    + failure.getException().getClass().getSimpleName());
        }
        if (passed < 20 || total != passed || result.getTotalFailureCount() != 0)
            throw new AssertionError("Incomplete Eclipse test run");
        org.eclipse.core.resources.ResourcesPlugin.getWorkspace().save(true, null);
        Files.writeString(Path.of(System.getProperty("test.report")),
                "Equinox Jupiter tests passed: " + passed + " of " + total + "\n");
    }
}
