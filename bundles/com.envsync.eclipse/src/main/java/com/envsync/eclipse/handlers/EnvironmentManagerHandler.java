package com.envsync.eclipse.handlers;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.ui.handlers.HandlerUtil;

import com.envsync.eclipse.ProjectSelectionService;
import com.envsync.eclipse.ui.EnvironmentManagerDialog;

public final class EnvironmentManagerHandler extends AbstractHandler {
    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        var project = ProjectSelectionService.getSelectedProject(HandlerUtil.getCurrentSelection(event));
        var shell = HandlerUtil.getActiveShellChecked(event);
        if (project == null) {
            MessageDialog.openWarning(shell, "EnvSync", "Select an open project first.");
        } else {
            new EnvironmentManagerDialog(shell, project).open();
        }
        return null;
    }
}
