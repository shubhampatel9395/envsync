package com.envsync.eclipse.preferences;

import com.envsync.eclipse.Activator;
import org.eclipse.core.runtime.preferences.AbstractPreferenceInitializer;
import org.eclipse.jface.preference.IPreferenceStore;

/**
 * Initialize default preferences for EnvSync.
 */
public class PreferenceInitializer extends AbstractPreferenceInitializer {

    @Override
    public void initializeDefaultPreferences() {
        IPreferenceStore store = Activator.getPluginPreferenceStore();

        // Global defaults
        store.setDefault("global.enabled", true);
        store.setDefault("global.showToolbar", true);
        store.setDefault("global.autoReload", true);

        // Per-project defaults are handled via InstanceScope in ProfileService
    }
}
