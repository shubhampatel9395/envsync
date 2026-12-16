package com.envsync.eclipse;

import org.eclipse.ui.PlatformUI;
import com.envsync.eclipse.ui.ProfileToolbarRefresh;
import org.eclipse.ui.plugin.AbstractUIPlugin;
import org.osgi.framework.BundleContext;


/**
 * The activator class controls the plug-in life cycle.
 */
public final class Activator extends AbstractUIPlugin {

    public static final String PLUGIN_ID = "com.envsync.eclipse";
    private static volatile Activator plugin;
    private final ProfileToolbarRefresh toolbar = new ProfileToolbarRefresh();

    public Activator() {
        plugin = this;
    }

    @Override
    public void start(BundleContext context) throws Exception {
        super.start(context);
        if (PlatformUI.isWorkbenchRunning()) {
            var workbench = PlatformUI.getWorkbench();
            workbench.getDisplay().asyncExec(() -> {
                if (plugin == this && !workbench.isClosing()) {
                    toolbar.start(workbench);
                }
            });
        }
    }

    @Override
    public void stop(BundleContext context) throws Exception {
        plugin = null;
        toolbar.stop();
        super.stop(context);
    }

    public static Activator getDefault() {
        return plugin;
    }

    /**
     * Get the preference store for this plugin.
     */
    public static org.eclipse.jface.preference.IPreferenceStore getPluginPreferenceStore() {
        return getDefault().getPreferenceStore();
    }

    /** Starting the bundle installs the toolbar listeners in start(). */
    public static class EarlyStartup implements org.eclipse.ui.IStartup {
        @Override
        public void earlyStartup() {
            // No launch configuration writes on workspace changes.
        }
    }

    public static void logError(String message, Throwable t) {
        message += " (" + t.getClass().getSimpleName() + ")";
        if (plugin != null) {
            plugin.getLog().log(new org.eclipse.core.runtime.Status(
                org.eclipse.core.runtime.IStatus.ERROR, PLUGIN_ID, message, null));
        } else {
            System.err.println("[EnvSync] " + message);
        }
    }

    public static void logInfo(String message) {
        if (plugin != null) {
            plugin.getLog().log(new org.eclipse.core.runtime.Status(
                org.eclipse.core.runtime.IStatus.INFO, PLUGIN_ID, message));
        } else {
            System.out.println("[EnvSync] " + message);
        }
    }
}
