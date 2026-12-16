package com.envsync.eclipse.ui;

import java.util.List;

import org.eclipse.core.resources.IProject;
import org.eclipse.debug.core.ILaunchConfiguration;

import com.envsync.eclipse.listeners.LaunchConfigListener;

/** A resolved launch value paired with the source of its definition. */
record LaunchPreviewRow(String key, String value, String source) {
	static List<LaunchPreviewRow> load(IProject project, String fixed, ILaunchConfiguration config) {
		return LaunchConfigListener.resolveSnapshot(project, fixed, config)
				.map(snapshot -> snapshot.values().entrySet().stream()
						.map(e -> new LaunchPreviewRow(e.getKey(), e.getValue(), snapshot.source(e.getKey())))
						.toList())
				.orElseGet(List::of);
	}

	@Override
	public String toString() {
		return key; // Keep resolved values out of viewer diagnostics.
	}
}
