package com.envsync.eclipse;

import static org.junit.jupiter.api.Assertions.*;

import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.junit.jupiter.api.Test;

import com.envsync.eclipse.ui.VariableDialog;

class VariableDialogTest {
    @Test
    void addAndEditValidateOnlyAfterButtonCreation() {
        Display.getDefault().syncExec(() -> {
            Shell parent = new Shell(Display.getCurrent());
            try {
                var add = new VariableDialog(parent, "", "");
                add.create();
                var ok = add.getShell().getDefaultButton();
                assertNotNull(ok);
                assertFalse(ok.getEnabled());
                var key = firstText(add.getShell());
                assertNotNull(key);
                key.setText("1BAD");
                assertFalse(ok.getEnabled());
                key.setText("APP_PORT");
                assertTrue(ok.getEnabled());
                key.setText(" ");
                assertFalse(ok.getEnabled());
                add.close();

                var edit = new VariableDialog(parent, "APP_PORT", "8080");
                edit.create();
                assertTrue(edit.getShell().getDefaultButton().getEnabled());
                assertEquals("APP_PORT", firstText(edit.getShell()).getText());
                edit.close();
            } finally {
                parent.dispose();
            }
        });
    }

    private Text firstText(Composite parent) {
        for (Control control : parent.getChildren()) {
            if (control instanceof Text text) return text;
            if (control instanceof Composite child) {
                Text found = firstText(child);
                if (found != null) return found;
            }
        }
        return null;
    }
}
