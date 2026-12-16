package com.envsync.eclipse;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.runtime.Adapters;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.ui.IWorkbenchWindow;

public final class ProjectSelectionService {
    private ProjectSelectionService() {}

    public static IProject getSelectedProject(ISelection selection) {
        return selection instanceof IStructuredSelection structured
                ? adaptProject(structured.getFirstElement()) : null;
    }

    /**
     * Resolve the active project from the editor or selection.
     */
    public static IProject getActiveProject(
            IWorkbenchWindow window) {

        if (window == null) {
            return null;
        }

        var page = window.getActivePage();

        if (page == null) {
            return null;
        }

        var editor = page.getActiveEditor();

        // Prefer the editor when it is the active part.
        if (editor != null
                && page.getActivePart() == editor) {

            IProject project =
                adaptProject(editor.getEditorInput());

            if (project != null) {
                return project;
            }
        }

        // Check Project Explorer or Package Explorer.
        IProject selected = getSelectedProject(window.getSelectionService().getSelection());
        if (selected != null) {
            return selected;
        }

        // Fall back to the currently open editor.
        return editor != null
                ? adaptProject(editor.getEditorInput())
                : null;
    }

    /**
     * Adapt an Eclipse selection or editor input to IProject.
     */
    private static IProject adaptProject(Object element) {

        if (element == null) {
            return null;
        }

        IResource resource =
                Adapters.adapt(element, IResource.class);

        IProject project = resource != null
                ? resource.getProject()
                : Adapters.adapt(element, IProject.class);

        return project != null && project.isAccessible()
                ? project
                : null;
    }
}
