package com.envsync.eclipse.ui;

import org.eclipse.jface.dialogs.Dialog;
import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.*;

public class VariableDialog extends Dialog {

    private String key;
    private String value;
    private Text keyText;
    private Text valueText;

    public VariableDialog(Shell parentShell, String initialKey, String initialValue) {
        super(parentShell);
        this.key = initialKey;
        this.value = initialValue;
    }

    @Override
    protected void configureShell(Shell newShell) {
        super.configureShell(newShell);
        newShell.setText(key.isEmpty() ? "Add Environment Variable" : "Edit Environment Variable");
    }

    @Override
    protected Control createDialogArea(Composite parent) {
        Composite comp = (Composite) super.createDialogArea(parent);
        comp.setLayout(new GridLayout(2, false));

        // Key field
        Label keyLabel = new Label(comp, SWT.NONE);
        keyLabel.setText("Variable Name:");
        keyLabel.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false));

        keyText = new Text(comp, SWT.BORDER);
        keyText.setText(key);
        keyText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        // Value field
        Label valueLabel = new Label(comp, SWT.NONE);
        valueLabel.setText("Value:");
        valueLabel.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false));

        valueText = new Text(comp, SWT.BORDER);
        valueText.setText(value);
        valueText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        // Help text
        Label helpLabel = new Label(comp, SWT.WRAP);
        helpLabel.setText("Supports ${VAR} references. Use ${VAR:-default} for defaults.");
        helpLabel.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
        helpLabel.setForeground(parent.getDisplay().getSystemColor(SWT.COLOR_DARK_GRAY));

        return comp;
    }

    @Override
    protected void createButtonsForButtonBar(Composite parent) {
        Button ok = createButton(parent, IDialogConstants.OK_ID, IDialogConstants.OK_LABEL, true);
        createButton(parent, IDialogConstants.CANCEL_ID, "Cancel", false);
        // JFace builds the dialog area before it creates the button bar.
        Runnable validateKey = () -> ok.setEnabled(keyText.getText().trim().matches("[A-Za-z_][A-Za-z0-9_]*"));
        keyText.addModifyListener(event -> validateKey.run());
        validateKey.run();
    }

    @Override
    protected void okPressed() {
        if (!getButton(IDialogConstants.OK_ID).isEnabled()) return;
        key = keyText.getText().trim();
        value = valueText.getText();
        super.okPressed();
    }

    public String getKey() {
        return key;
    }

    public String getValue() {
        return value;
    }
}