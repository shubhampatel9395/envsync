package com.envsync.eclipse.handlers;

import java.io.IOException;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.window.Window;
import org.eclipse.ui.handlers.HandlerUtil;
import org.eclipse.ui.ide.IDE;

import com.envsync.eclipse.EnvironmentFiles;
import com.envsync.eclipse.ProjectSelectionService;
import com.envsync.eclipse.ui.CreateEnvironmentFileDialog;
import com.envsync.eclipse.ui.ProfileToolbarRefresh;

public class CreateEnvHandler extends AbstractHandler {
    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        var project = ProjectSelectionService.getSelectedProject(HandlerUtil.getCurrentSelection(event));
        var window = HandlerUtil.getActiveWorkbenchWindowChecked(event);
        if (project == null) {
            MessageDialog.openWarning(window.getShell(), "EnvSync", "Select an open project first.");
            return null;
        }
        var dialog = new CreateEnvironmentFileDialog(window.getShell(), project);
        if (dialog.open() != Window.OK) return null;
        try {
            var file = EnvironmentFiles.create(project, dialog.fileName(), dialog.template());
            ProfileToolbarRefresh.refresh();
            IDE.openEditor(window.getActivePage(), file);
        } catch (IOException | CoreException | IllegalArgumentException ex) {
            MessageDialog.openError(window.getShell(), "EnvSync",
                    "Could not create or open " + dialog.fileName() + ". Check the destination and template, then reload.");
        }
        return null;
    }
}
