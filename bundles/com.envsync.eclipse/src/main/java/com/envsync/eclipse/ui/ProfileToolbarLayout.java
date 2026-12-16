package com.envsync.eclipse.ui;

import java.util.List;
import java.util.Map;

import org.eclipse.e4.ui.model.application.ui.basic.MTrimBar;
import org.eclipse.e4.ui.model.application.ui.basic.MTrimElement;
import org.eclipse.e4.ui.model.application.ui.basic.MTrimmedWindow;
import org.eclipse.e4.ui.model.application.ui.basic.MWindow;
import org.eclipse.e4.ui.workbench.modeling.EModelService;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.ToolBar;
import org.eclipse.ui.IWorkbenchWindow;

/** Keep the dynamic contribution in its chosen position on the main toolbar. */
public final class ProfileToolbarLayout {
    private static final String ID = "com.envsync.eclipse.profileToolbar";
    private static final String BEFORE = ID + ".before";
    private static final String AFTER = ID + ".after";
    private static final String RESTORED = ID + ".restored";
    private static final String LABEL = ID + ".label";

    private ProfileToolbarLayout() {}

    private static MTrimBar mainBar(IWorkbenchWindow window) {
        if (window == null || !(window.getService(MWindow.class) instanceof MTrimmedWindow model)) return null;
        for (var bar : model.getTrimBars()) {
            if ("org.eclipse.ui.main.toolbar".equals(bar.getElementId())) return bar;
        }
        return null;
    }

    private static int index(List<MTrimElement> items, String id) {
        if (id == null || id.isBlank()) return -1;
        for (int i = 0; i < items.size(); i++) {
            if (id.equals(items.get(i).getElementId())) return i;
        }
        return -1;
    }

    // Eclipse removes contributed toolbars during shutdown. Keep only neighbor IDs
    // on the persistent trim, never coordinates or a fixed pixel width.
    static void remember(IWorkbenchWindow window) {
        var bar = mainBar(window);
        if (bar == null) return;
        var items = bar.getChildren();
        int here = index(items, ID);
        if (here < 0) return;
        var state = bar.getPersistedState();
        state.remove(BEFORE);
        state.remove(AFTER);
        for (int i = here + 1; i < items.size(); i++) {
            String id = items.get(i).getElementId();
            if (id != null && !id.isBlank()) {
                state.put(BEFORE, id);
                break;
            }
        }
        for (int i = here - 1; i >= 0; i--) {
            String id = items.get(i).getElementId();
            if (id != null && !id.isBlank()) {
                state.put(AFTER, id);
                break;
            }
        }
    }

    static int destination(List<MTrimElement> items, int here, Map<String, String> state) {
        int next = index(items, state.get(BEFORE));
        if (next >= 0) return next > here ? next - 1 : next;
        int previous = index(items, state.get(AFTER));
        if (previous >= 0) return previous < here ? previous + 1 : previous;
        return here;
    }

    static void restore(IWorkbenchWindow window) {
        var bar = mainBar(window);
        if (bar == null || bar.getTransientData().containsKey(RESTORED)) return;
        var items = bar.getChildren();
        int here = index(items, ID);
        if (here < 0) return;
        var toolbar = items.get(here);
        if (!(toolbar.getWidget() instanceof Control frame) || frame.isDisposed()) return;
        int target = destination(items, here, bar.getPersistedState());
        var service = window.getService(EModelService.class);
        if (service == null) return;
        bar.getTransientData().put(RESTORED, true);
        if (here != target) {
            service.move(toolbar, bar, target);
            if (frame.isDisposed()) return;
            // The SWT trim layout walks widget order, including any draggable frames.
            Control next = null;
            for (int i = target + 1; i < items.size(); i++) {
                if (items.get(i).getWidget() instanceof Control sibling && !sibling.isDisposed()
                        && sibling.getParent() == frame.getParent()) {
                    next = sibling;
                    break;
                }
            }
            if (next == null) frame.moveBelow(null);
            else frame.moveAbove(next);
        }
        if (!frame.isDisposed()) requestLayout(frame);
    }

    private static void requestLayout(Control frame) {
        if (frame instanceof Composite container) {
            for (Control child : container.getChildren()) {
                if (child instanceof ToolBar) child.requestLayout();
            }
        }
        frame.requestLayout();
    }

    /** Measure after JFace has applied the text, including the first label after startup. */
    public static void labelChanged(IWorkbenchWindow window, String label) {
        var bar = mainBar(window);
        if (bar == null) return;
        int here = index(bar.getChildren(), ID);
        if (here < 0) return;
        var item = bar.getChildren().get(here);
        if (!(item.getWidget() instanceof Control frame) || frame.isDisposed() || label.equals(frame.getData(LABEL))) return;
        frame.setData(LABEL, label);
        frame.getDisplay().asyncExec(() -> {
            if (frame.isDisposed() || !label.equals(frame.getData(LABEL))) return;
            requestLayout(frame);
        });
    }
}
