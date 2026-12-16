package com.envsync.eclipse.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.HashMap;

import org.eclipse.e4.ui.model.application.ui.basic.MBasicFactory;
import org.eclipse.e4.ui.model.application.ui.basic.MTrimBar;
import org.eclipse.e4.ui.model.application.ui.basic.MWindow;
import org.eclipse.e4.ui.model.application.ui.menu.MMenuFactory;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.RowLayout;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.ToolBar;
import org.eclipse.swt.widgets.ToolItem;
import org.eclipse.ui.IWorkbenchWindow;
import org.junit.jupiter.api.Test;

class ProfileToolbarLayoutTest {
    private static final String ID = "com.envsync.eclipse.profileToolbar";

    private MTrimBar bar(String... ids) {
        var bar = MBasicFactory.INSTANCE.createTrimBar();
        bar.setElementId("org.eclipse.ui.main.toolbar");
        for (String id : ids) {
            var item = MMenuFactory.INSTANCE.createToolBar();
            item.setElementId(id);
            bar.getChildren().add(item);
        }
        return bar;
    }

    private IWorkbenchWindow windowFor(MTrimBar saved) {
        var model = MBasicFactory.INSTANCE.createTrimmedWindow();
        model.getTrimBars().add(saved);
        return (IWorkbenchWindow) Proxy.newProxyInstance(IWorkbenchWindow.class.getClassLoader(),
                new Class<?>[] { IWorkbenchWindow.class }, (proxy, method, args) -> {
                    if (method.getName().equals("getService") && args[0] == MWindow.class) return model;
                    throw new AssertionError(method);
                });
    }

    @Test
    void restoresOrderAcrossRecreatedBarsAndMissingNeighbors() {
        var saved = bar("left", ID, "right");
        ProfileToolbarLayout.remember(windowFor(saved));
        var state = new HashMap<>(saved.getPersistedState());
        assertEquals(1, ProfileToolbarLayout.destination(bar(ID, "left", "right").getChildren(), 0, state));
        assertEquals(1, ProfileToolbarLayout.destination(bar("left", "right", ID).getChildren(), 2, state));
        assertEquals(1, ProfileToolbarLayout.destination(bar(ID, "left").getChildren(), 0, state));
        assertEquals(0, ProfileToolbarLayout.destination(bar(ID, "other").getChildren(), 0, state));
    }

    @Test
    void sizesDropdownAfterLabelChanges() {
        Display.getDefault().syncExec(() -> {
            var display = Display.getCurrent();
            var shell = new Shell(display);
            try {
                shell.setLayout(new RowLayout());
                shell.setSize(1000, 120);
                var toolbar = new ToolBar(shell, SWT.FLAT);
                var item = new ToolItem(toolbar, SWT.DROP_DOWN);
                var trim = bar(ID);
                trim.getChildren().getFirst().setWidget(toolbar);
                var window = windowFor(trim);
                item.setText("EnvSync");
                shell.layout();
                int initial = toolbar.getSize().x;
                for (String label : new String[] {"EnvSync: production", "EnvSync"}) {
                    item.setText(label);
                    ProfileToolbarLayout.labelChanged(window, label);
                    for (int i = 0; i < 100 && display.readAndDispatch(); i++) {
                        // Let SWT apply deferred layout requests without opening a window.
                    }
                    assertEquals(toolbar.computeSize(SWT.DEFAULT, SWT.DEFAULT).x, toolbar.getSize().x);
                    if (label.contains("production")) assertTrue(toolbar.getSize().x > initial);
                    else assertEquals(initial, toolbar.getSize().x);
                }
            } finally {
                shell.dispose();
            }
        });
    }
}
