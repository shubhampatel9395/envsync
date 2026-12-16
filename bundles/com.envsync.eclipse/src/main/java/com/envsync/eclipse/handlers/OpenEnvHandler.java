package com.envsync.eclipse.handlers;

import com.envsync.eclipse.ProjectSelectionService;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.ui.handlers.HandlerUtil;
import org.eclipse.ui.ide.IDE;

import com.envsync.eclipse.Activator;

/**
 * Handler for "Open .env File" command.
 */
public class OpenEnvHandler extends AbstractHandler {

    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        IProject project = ProjectSelectionService.getSelectedProject(HandlerUtil.getCurrentSelection(event));
        if (project == null) {
            MessageDialog.openWarning(HandlerUtil.getActiveShell(event), "No Project", "Please select a project first.");
            return null;
        }

        try {
            IFile envFile = project.getFile(".env");
            if (!envFile.exists()) {
                boolean create = MessageDialog.openQuestion(
                    HandlerUtil.getActiveShell(event),
                    "File Not Found",
                    ".env does not exist. Create it?"
                );
                if (create) {
                    new CreateEnvHandler().execute(event);
                }
                return null;
            }

            IDE.openEditor(HandlerUtil.getActiveWorkbenchWindow(event).getActivePage(), envFile);
        } catch (CoreException e) {
            Activator.logError("Failed to open .env file", e);
            MessageDialog.openError(HandlerUtil.getActiveShell(event), "Open Failed", "Check file access and try again.");
        }

        return null;
    }
}
