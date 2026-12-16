package com.envsync.eclipse.handlers;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.core.resources.IProject;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.ui.handlers.HandlerUtil;

import com.envsync.eclipse.EnvironmentFiles;
import com.envsync.eclipse.ProjectSelectionService;
import com.envsync.eclipse.ui.ProfileToolbarRefresh;

/**
 * Handler for "Reload .env Files" command.
 * Refreshes workspace resources. Launch delegates read files directly on each invocation.
 */
public class ReloadEnvHandler extends AbstractHandler {

    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        IProject project = ProjectSelectionService.getSelectedProject(HandlerUtil.getCurrentSelection(event));
        if (project == null) {
            MessageDialog.openWarning(HandlerUtil.getActiveShell(event), "No Project", "Please select a project first.");
            return null;
        }

        try {
            project.refreshLocal(IProject.DEPTH_ONE, null);
            int count = EnvironmentFiles.discover(project).size();
            ProfileToolbarRefresh.refresh();
            MessageDialog.openInformation(
                HandlerUtil.getActiveShell(event),
                "Reload Complete",
                "Found " + count + " environment file(s) in " + project.getName() + ". EnvSync will read the files on the next launch."
            );
        } catch (Exception e) {
            MessageDialog.openError(HandlerUtil.getActiveShell(event), "Reload Failed", "Could not refresh the selected project.");
        }

        return null;
    }
}
