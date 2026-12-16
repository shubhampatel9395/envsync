
package com.envsync.eclipse.ui;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.core.resources.IProject;
import org.eclipse.jface.action.Action;
import org.eclipse.jface.action.ActionContributionItem;
import org.eclipse.jface.action.IAction;
import org.eclipse.jface.action.IContributionItem;
import org.eclipse.jface.action.Separator;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.actions.CompoundContributionItem;
import org.eclipse.ui.menus.IWorkbenchContribution;
import org.eclipse.ui.services.IServiceLocator;

import com.envsync.eclipse.Activator;
import com.envsync.eclipse.ProfileService;
import com.envsync.eclipse.ProjectSelectionService;

public class ProfileMenuContribution
        extends CompoundContributionItem
        implements IWorkbenchContribution {

    private IServiceLocator serviceLocator;

    /** Context menus always act on the explorer selection, even with an editor open. */
    public static final class ProjectMenu extends ProfileMenuContribution {
        @Override
        protected IProject projectFor(IWorkbenchWindow window) {
            return window == null ? null
                    : ProjectSelectionService.getSelectedProject(window.getSelectionService().getSelection());
        }
    }

    protected IProject projectFor(IWorkbenchWindow window) {
        return ProjectSelectionService.getActiveProject(window);
    }

    public ProfileMenuContribution() {
        super();
    }

    public ProfileMenuContribution(String id) {
        super(id);
    }

    @Override
    public void initialize(IServiceLocator serviceLocator) {
        this.serviceLocator = serviceLocator;
    }

    @Override
    protected IContributionItem[] getContributionItems() {

        IWorkbenchWindow window = getWorkbenchWindow();
        IProject project = projectFor(window);

        List<IContributionItem> items = new ArrayList<>();

        // No active project
        if (project == null) {

            Action action = new Action("No active project") {};

            action.setEnabled(false);

            items.add(new ActionContributionItem(action));

            return items.toArray(IContributionItem[]::new);
        }

        // Display project name
        Action projectLabel =
                new Action("Project: " + project.getName()) {};

        projectLabel.setEnabled(false);

        items.add(new ActionContributionItem(projectLabel));
        items.add(new Separator());

        // Discover profiles and read the active profile
        List<String> profiles = ProfileService.getAvailableProfiles(project);

        String activeProfile = ProfileService.getActiveProfile(project);

        if (ProfileService.missing(project, ProfileService.configured(project))) {
            Action warning = new Action("Profile missing - using base and local files") {};
            warning.setEnabled(false);
            items.add(new ActionContributionItem(warning));
        }

        // Create radio menu items
        for (String profile : profiles) {

            Action action = new Action(
                    profile,
                    IAction.AS_RADIO_BUTTON) {

                @Override
                public void run() {

                    if (!isChecked()) {
                        return;
                    }

                    try {

                        ProfileService.setActiveProfile(project, profile);

                    } catch (Exception e) {

                        Activator.logError(
                            "Failed to change EnvSync profile",
                            e
                        );

                        if (window != null
                                && !window.getShell().isDisposed()) {

                            MessageDialog.openError(
                                window.getShell(),
                                "EnvSync",
                                "Unable to select profile: "
                                    + profile
                            );
                        }
                    }
                }
            };

            action.setChecked(profile.equals(activeProfile));

            items.add(new ActionContributionItem(action));
        }

        return items.toArray(IContributionItem[]::new);
    }

    /**
     * Resolve the workbench window for this contribution.
     */
    private IWorkbenchWindow getWorkbenchWindow() {

        if (serviceLocator != null) {

            IWorkbenchWindow window =
                serviceLocator.getService(
                    IWorkbenchWindow.class
                );

            if (window != null) {
                return window;
            }
        }

        if (!PlatformUI.isWorkbenchRunning()) {
            return null;
        }

        return PlatformUI.getWorkbench()
                .getActiveWorkbenchWindow();
    }
}
