package com.envsync.eclipse.ui;

import java.io.IOException;

import org.eclipse.core.resources.IProject;
import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.dialogs.TitleAreaDialog;
import org.eclipse.jface.layout.GridDataFactory;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;

import com.envsync.eclipse.EnvironmentFiles;
import com.envsync.eclipse.EnvironmentFiles.Template;

public final class CreateEnvironmentFileDialog extends TitleAreaDialog {
    private final IProject project;
    private Combo kind;
    private Combo template;
    private Text profile;
    private Label destination;
    private String name;
    private Template choice;

    public CreateEnvironmentFileDialog(Shell shell, IProject project) {
        super(shell);
        this.project = project;
    }

    @Override
    protected Control createDialogArea(Composite parent) {
        Composite area = (Composite) super.createDialogArea(parent);
        getShell().setText("Create Environment File");
        setTitle("Create an environment file");
        setMessage("Choose a file in the root of " + project.getName() + ". Existing files are preserved.");
        Composite form = new Composite(area, SWT.NONE);
        form.setLayout(new GridLayout(2, false));
        GridDataFactory.fillDefaults().grab(true, false).applyTo(form);
        new Label(form, SWT.NONE).setText("File type:");
        kind = new Combo(form, SWT.READ_ONLY);
        kind.setItems("Base (.env)", "Local override (.env.local)", "Profile-specific");
        kind.select(0);
        new Label(form, SWT.NONE).setText("Profile name:");
        profile = new Text(form, SWT.BORDER);
        GridDataFactory.fillDefaults().grab(true, false).applyTo(profile);
        new Label(form, SWT.NONE).setText("Initial contents:");
        template = new Combo(form, SWT.READ_ONLY);
        template.setItems("Empty", "Starter comments", "Copy .env.example");
        template.select(1);
        new Label(form, SWT.NONE).setText("Destination:");
        destination = new Label(form, SWT.NONE);
        GridDataFactory.fillDefaults().grab(true, false).applyTo(destination);
        kind.addListener(SWT.Selection, event -> validate());
        template.addListener(SWT.Selection, event -> validate());
        profile.addModifyListener(event -> validate());
        return area;
    }

    @Override
    protected void createButtonsForButtonBar(Composite parent) {
        createButton(parent, IDialogConstants.OK_ID, "Create", true);
        createButton(parent, IDialogConstants.CANCEL_ID, IDialogConstants.CANCEL_LABEL, false);
        validate();
    }

    private void validate() {
        profile.setEnabled(kind.getSelectionIndex() == 2);
        destination.setText("");
        String error = null;
        try {
            name = switch (kind.getSelectionIndex()) {
                case 0 -> ".env";
                case 1 -> ".env.local";
                default -> EnvironmentFiles.profileFile(profile.getText());
            };
            destination.setText(name.replace("&", "&&"));
            EnvironmentFiles.validateTarget(project, name);
            choice = Template.values()[template.getSelectionIndex()];
            if (choice == Template.EXAMPLE && !EnvironmentFiles.discover(project).contains(".env.example")) {
                error = "No regular .env.example file was found in this project.";
            }
        } catch (IllegalArgumentException ex) {
            error = ex.getMessage();
        } catch (IOException ex) {
            error = "Choose a new file in an open local project. Existing files cannot be replaced.";
        }
        setErrorMessage(error);
        getButton(IDialogConstants.OK_ID).setEnabled(error == null);
    }

    public String fileName() { return name; }
    public Template template() { return choice; }
}
