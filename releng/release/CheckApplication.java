package check;

import org.eclipse.core.runtime.Platform;
import org.eclipse.equinox.app.IApplication;
import org.eclipse.equinox.app.IApplicationContext;

public final class CheckApplication implements IApplication {
    @Override public Object start(IApplicationContext context) throws Exception {
        var host = Platform.getBundle("com.envsync.eclipse");
        if (host == null || !host.getVersion().toString().equals(System.getProperty("expected.version"))) {
            throw new IllegalStateException("Unexpected EnvSync installation");
        }
        Class<?> suite = host.loadClass("check.WorkspaceSuite");
        Thread.currentThread().setContextClassLoader(suite.getClassLoader());
        suite.getMethod("run").invoke(null);
        return EXIT_OK;
    }
    @Override public void stop() {}
}
