
package com.envsync.eclipse.handlers;

import java.util.Map;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.core.resources.IProject;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.viewers.LabelProvider;
import org.eclipse.jface.window.Window;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.commands.IElementUpdater;
import org.eclipse.ui.menus.UIElement;
import org.eclipse.ui.dialogs.ElementListSelectionDialog;
import org.eclipse.ui.handlers.HandlerUtil;

import com.envsync.eclipse.Activator;
import com.envsync.eclipse.ProfileService;
import com.envsync.eclipse.ui.ProfileToolbarLayout;
import com.envsync.eclipse.ProjectSelectionService;

public class SelectProfileHandler extends AbstractHandler implements IElementUpdater {

	@Override
	public void updateElement(UIElement element, Map parameters) {
		IWorkbenchWindow window = element.getServiceLocator().getService(IWorkbenchWindow.class);
		IProject project = ProjectSelectionService.getActiveProject(window);
		if (project == null) {
			element.setText("EnvSync");
			ProfileToolbarLayout.labelChanged(window, "EnvSync");
			element.setTooltip("Select or open a project to choose an EnvSync profile");
			return;
		}
		String profile = ProfileService.getActiveProfile(project);
		String label = "EnvSync: " + profile;
		element.setText(label);
		ProfileToolbarLayout.labelChanged(window, label);
		element.setTooltip("Project: " + project.getName() + "\nProfile: " + profile
				+ (ProfileService.missing(project, ProfileService.configured(project)) ? "\nSelected profile is missing." : ""));
	}


	@Override
	public Object execute(ExecutionEvent event) throws ExecutionException {

		IWorkbenchWindow window = HandlerUtil.getActiveWorkbenchWindow(event);

		if (window == null) {
			return null;
		}

		IProject project = ProjectSelectionService.getActiveProject(window);

		if (project == null) {

			MessageDialog.openInformation(window.getShell(), "EnvSync", "Please select or open a project first.");

			return null;
		}

		var profiles = ProfileService.getAvailableProfiles(project);

		String activeProfile = ProfileService.getActiveProfile(project);

		ElementListSelectionDialog dialog = new ElementListSelectionDialog(window.getShell(), new LabelProvider());

		dialog.setTitle("Select EnvSync Profile");

		dialog.setMessage("Select the active profile for " + project.getName());

		dialog.setMultipleSelection(false);

		dialog.setElements(profiles.toArray(String[]::new));

		dialog.setInitialSelections(new Object[] { activeProfile });

		if (dialog.open() != Window.OK) {
			return null;
		}

		Object result = dialog.getFirstResult();

		if (result instanceof String profile) {

			try {

				ProfileService.setActiveProfile(project, profile);

			} catch (Exception e) {

				Activator.logError("Failed to change EnvSync profile", e);

				MessageDialog.openError(window.getShell(), "EnvSync", "Unable to select profile: " + profile);
			}
		}

		return null;
	}
}
