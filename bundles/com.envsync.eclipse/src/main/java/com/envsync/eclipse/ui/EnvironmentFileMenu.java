package com.envsync.eclipse.ui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.jface.action.Action;
import org.eclipse.jface.action.ActionContributionItem;
import org.eclipse.jface.action.IContributionItem;
import org.eclipse.jface.action.Separator;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.actions.CompoundContributionItem;
import org.eclipse.ui.ide.IDE;
import org.eclipse.ui.menus.IWorkbenchContribution;
import org.eclipse.ui.services.IServiceLocator;

import com.envsync.eclipse.EnvironmentFiles;
import com.envsync.eclipse.ProjectSelectionService;

/** Recompute on every menu opening so no cache or background file watcher is needed. */
public final class EnvironmentFileMenu extends CompoundContributionItem implements IWorkbenchContribution {
    private IWorkbenchWindow window;

    @Override
    public void initialize(IServiceLocator locator) {
        window = locator.getService(IWorkbenchWindow.class);
        if (window == null) window = PlatformUI.getWorkbench().getActiveWorkbenchWindow();
    }

    @Override
    protected IContributionItem[] getContributionItems() {
        var project = window == null ? null
                : ProjectSelectionService.getSelectedProject(window.getSelectionService().getSelection());
        if (project == null) return unavailable("Select an open project");
        try {
            var names = EnvironmentFiles.discover(project);
            if (names.isEmpty()) return unavailable("No environment files");
            List<IContributionItem> items = new ArrayList<>();
            for (String name : names) {
                items.add(openAction(project, name.replace("&", "&&"), List.of(name)));
            }
            items.add(new Separator());
            items.add(openAction(project, "Open All", names));
            return items.toArray(IContributionItem[]::new);
        } catch (IOException ex) {
            return unavailable("Cannot read project files");
        }
    }

    private IContributionItem[] unavailable(String label) {
        Action action = new Action(label) {};
        action.setEnabled(false);
        return new IContributionItem[] { new ActionContributionItem(action) };
    }

    private IContributionItem openAction(IProject project, String label, List<String> names) {
        return new ActionContributionItem(new Action(label) {
            @Override
            public void run() {
                var page = window.getActivePage();
                if (page == null) return;
                List<String> failed = new ArrayList<>();
                for (String name : names) {
                    var file = project.getFile(name);
                    try {
                        file.refreshLocal(IResource.DEPTH_ZERO, null);
                        if (!file.isAccessible() || file.isLinked()) {
                            failed.add(name);
                            continue;
                        }
                        IDE.openEditor(page, file);
                    } catch (CoreException ex) {
                        failed.add(name);
                    }
                }
                if (!failed.isEmpty()) {
                    MessageDialog.openWarning(window.getShell(), "EnvSync",
                            "Could not open " + String.join(", ", failed) + ". Reload the project and try again.");
                }
            }
        });
    }
}
