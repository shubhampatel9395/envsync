package com.envsync.eclipse.ui;

import java.util.HashSet;
import java.util.Set;

import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IResourceChangeEvent;
import org.eclipse.core.resources.IResourceChangeListener;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.ui.IPartListener2;
import org.eclipse.ui.ISelectionListener;
import org.eclipse.ui.IWindowListener;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchPartReference;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.IWorkbenchListener;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.commands.ICommandService;

/** Tracks existing and newly opened windows on the workbench UI thread. */
public final class ProfileToolbarRefresh implements IWindowListener, IPartListener2, IWorkbenchListener {
    private static final String COMMAND = "com.envsync.eclipse.commands.selectProfile";
    private final Set<IWorkbenchWindow> windows = new HashSet<>();
    private final ISelectionListener selection = (part, value) -> {
        if (value instanceof IStructuredSelection) schedule();
    };
    private volatile IWorkbench workbench;
    private boolean pending;

    private final IResourceChangeListener files = event -> {
        var current = workbench;
        if (current == null || current.isClosing() || event.getDelta() == null) return;
        try {
            event.getDelta().accept(delta -> {
                var resource = delta.getResource();
                if (resource.getType() == IResource.FILE && resource.getName().startsWith(".env.")) {
                    current.getDisplay().asyncExec(this::schedule);
                }
                return resource.getType() == IResource.ROOT || resource.getType() == IResource.PROJECT;
            });
        } catch (CoreException ignored) {
            // A closing project will also trigger a selection or part change.
        }
    };

    public void start(IWorkbench workbench) {
        if (this.workbench != null) return;
        this.workbench = workbench;
        workbench.addWorkbenchListener(this);
        workbench.addWindowListener(this);
        ResourcesPlugin.getWorkspace().addResourceChangeListener(files, IResourceChangeEvent.POST_CHANGE);
        for (var window : workbench.getWorkbenchWindows()) {
            windowOpened(window);
        }
    }

    public void stop() {
        var current = workbench;
        if (current == null) return;
        ResourcesPlugin.getWorkspace().removeResourceChangeListener(files);
        if (current.getDisplay().isDisposed()) return;
        current.getDisplay().syncExec(() -> {
            workbench = null;
            current.removeWorkbenchListener(this);
            current.removeWindowListener(this);
            for (var window : Set.copyOf(windows)) {
                windowClosed(window);
            }
        });
    }

    @Override
    public boolean preShutdown(IWorkbench current, boolean forced) {
        for (var window : windows) ProfileToolbarLayout.remember(window);
        return true;
    }

    @Override public void postShutdown(IWorkbench current) {}

    @Override
    public void windowOpened(IWorkbenchWindow window) {
        if (windows.add(window)) {
            window.getSelectionService().addSelectionListener(selection);
            window.getPartService().addPartListener(this);
            schedule();
        }
    }

    @Override
    public void windowClosed(IWorkbenchWindow window) {
        if (windows.remove(window)) {
            window.getSelectionService().removeSelectionListener(selection);
            window.getPartService().removePartListener(this);
        }
    }

    // Wait for the active part and selection to settle after an editor switch.
    private void schedule() {
        if (pending || workbench == null || workbench.isClosing()) return;
        pending = true;
        workbench.getDisplay().asyncExec(() -> {
            pending = false;
            if (workbench == null) return;
            for (var window : windows) ProfileToolbarLayout.restore(window);
            refresh();
        });
    }

    /** Called on the UI thread after a profile change or workbench event. */
    public static void refresh() {
        if (!PlatformUI.isWorkbenchRunning()) return;
        var workbench = PlatformUI.getWorkbench();
        if (workbench.isClosing()) return;
        var commands = workbench.getService(ICommandService.class);
        if (commands != null) commands.refreshElements(COMMAND, null);
    }

    @Override public void windowActivated(IWorkbenchWindow window) { schedule(); }
    @Override public void windowDeactivated(IWorkbenchWindow window) {}
    @Override public void partActivated(IWorkbenchPartReference part) { schedule(); }
    @Override public void partClosed(IWorkbenchPartReference part) { schedule(); }
    @Override public void partInputChanged(IWorkbenchPartReference part) { schedule(); }
}
