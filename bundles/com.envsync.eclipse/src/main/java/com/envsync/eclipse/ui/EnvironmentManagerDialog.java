package com.envsync.eclipse.ui;

import java.util.List;
import java.util.function.Function;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.dialogs.InputDialog;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.dialogs.TitleAreaDialog;
import org.eclipse.jface.layout.GridDataFactory;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.jface.viewers.TableViewerColumn;
import org.eclipse.jface.window.Window;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.IFileEditorInput;
import org.eclipse.ui.PlatformUI;

import com.envsync.eclipse.EnvironmentFiles;
import com.envsync.eclipse.EnvironmentSnapshot;
import com.envsync.eclipse.EnvironmentSnapshot.Row;
import com.envsync.eclipse.SourceEdit;

public final class EnvironmentManagerDialog extends TitleAreaDialog {
    private final IProject project;
    private EnvironmentSnapshot snapshot;
    private List<Row> rows = List.of();
    private Label loaded, inactive, count;
    private Text search, detail;
    private Combo filter;
    private TableViewer table;
    private Button edit;

    public EnvironmentManagerDialog(Shell parent, IProject project) {
        super(parent);
        this.project = project;
        setShellStyle(getShellStyle() | SWT.RESIZE);
    }

    @Override
    protected Control createDialogArea(Composite parent) {
        var area = (Composite) super.createDialogArea(parent);
        getShell().setText("EnvSync - Environment Manager");
        setTitle("Environment Manager");
        var body = new Composite(area, SWT.NONE);
        body.setLayout(new GridLayout(2, false));
        GridDataFactory.fillDefaults().grab(true, true).applyTo(body);
        loaded = line(body);
        inactive = line(body);

        search = new Text(body, SWT.SEARCH | SWT.ICON_SEARCH | SWT.ICON_CANCEL);
        search.setMessage("Search by variable or file name");
        GridDataFactory.fillDefaults().grab(true, false).applyTo(search);
        filter = new Combo(body, SWT.READ_ONLY);
        filter.setItems("All definitions", "Effective only", "Overridden only");
        filter.select(0);

        table = new TableViewer(body, SWT.BORDER | SWT.FULL_SELECTION | SWT.SINGLE);
        table.setUseHashlookup(true);
        table.setContentProvider(ArrayContentProvider.getInstance());
        table.getTable().setHeaderVisible(true);
        table.getTable().setLinesVisible(true);
        GridDataFactory.fillDefaults().span(2, 1).grab(true, true).hint(740, 300).applyTo(table.getTable());
        column("Variable", 180, Row::key);
        column("Value", 210, row -> snapshot.display(row));
        column("Source", 130, Row::file);
        column("Status", 215, row -> row.overridden() ? "Overridden by " + snapshot.source(row.key()) : "Effective");

        detail = new Text(body, SWT.BORDER | SWT.READ_ONLY | SWT.MULTI | SWT.WRAP | SWT.V_SCROLL);
        GridDataFactory.fillDefaults().span(2, 1).grab(true, false).hint(740, 50).applyTo(detail);
        count = new Label(body, SWT.NONE);
        GridDataFactory.fillDefaults().grab(true, false).applyTo(count);
        var actions = new Composite(body, SWT.NONE);
        actions.setLayout(new GridLayout(2, false));
        edit = button(actions, "Edit Source...", this::editSource);
        button(actions, "Reload", this::reload);
        line(body).setText("Effective values are resolved. Overridden values are shown before interpolation. "
                + "Select a definition to edit its original value.");
        search.addModifyListener(event -> applyFilter());
        filter.addListener(SWT.Selection, event -> applyFilter());
        table.addSelectionChangedListener(event -> updateActions());
        reload();
        return area;
    }

    private Label line(Composite parent) {
        Label label = new Label(parent, SWT.WRAP);
        GridDataFactory.fillDefaults().grab(true, false).span(2, 1).hint(740, SWT.DEFAULT).applyTo(label);
        return label;
    }

    private Button button(Composite parent, String text, Runnable action) {
        Button button = new Button(parent, SWT.PUSH);
        button.setText(text);
        button.addListener(SWT.Selection, event -> action.run());
        return button;
    }

    private void column(String label, int width, Function<Row, String> text) {
        var column = new TableViewerColumn(table, SWT.LEFT);
        column.getColumn().setText(label);
        column.getColumn().setWidth(width);
        column.setLabelProvider(new ColumnLabelProvider() {
            @Override public String getText(Object element) { return text.apply((Row) element); }
        });
    }

    private void reload() {
        table.setInput(List.of());
        rows = List.of();
        snapshot = null;
        setErrorMessage(null);
        setMessage("Project: " + project.getName());
        loaded.setText("");
        inactive.setText("");
        try {
            var files = EnvironmentFiles.discover(project);
            snapshot = EnvironmentSnapshot.load(project, "");
            rows = snapshot.rows();
            var order = snapshot.loaded();
            setMessage("Project: " + project.getName() + "     Profile: " + snapshot.profile()
                    + (snapshot.missingProfile() ? " (profile file missing)" : ""));
            loaded.setText("Loaded (highest priority first): " + names(order, "  >  "));
            inactive.setText("Inactive: " + names(files.stream().filter(f -> !order.contains(f)).toList(), ", "));
        } catch (Exception ex) {
            setErrorMessage("Cannot load the project environment. Check file access, syntax and variable references.");
        }
        applyFilter();
        loaded.getParent().layout(true, true);
    }

    private String names(List<String> files, String separator) {
        return files.isEmpty() ? "None" : String.join(separator, files).replace("&", "&&");
    }

    private void applyFilter() {
        String query = search.getText();
        int mode = filter.getSelectionIndex();
        var matches = rows.stream()
                .filter(row -> mode == 0 || row.overridden() == (mode == 2))
                .filter(row -> row.matches(query))
                .toList();
        table.setInput(matches);
        count.setText(matches.isEmpty() ? "No matching definitions" : matches.size() + " of " + rows.size() + " definitions");
        updateActions();
    }

    private Row selected() {
        return (Row) table.getStructuredSelection().getFirstElement();
    }

    private void updateActions() {
        Row row = selected();
        edit.setEnabled(row != null && snapshot.loaded().contains(row.file()));
        detail.setText(row == null ? "" : snapshot.display(row));
    }

    static boolean dirty(IFile source) {
        for (var window : PlatformUI.getWorkbench().getWorkbenchWindows()) {
            for (var page : window.getPages()) {
                for (var editor : page.getDirtyEditors()) {
                    var input = editor.getEditorInput();
                    if (input instanceof IFileEditorInput local && source.equals(local.getFile())) return true;
                    if (source.equals(input.getAdapter(IFile.class))) return true;
                }
            }
        }
        return false;
    }

    private void editSource() {
        Row row = selected();
        if (row == null) return;
        try {
            var source = snapshot.edit(row);
            var input = new InputDialog(getShell(), "Edit " + row.key() + " in " + row.file(),
                    "Original value, including any quotes, escapes or references. OK saves this file immediately.",
                    source.rawValue(), SourceEdit::validate) {
                @Override protected int getInputTextStyle() {
                    return SWT.BORDER | SWT.MULTI | SWT.V_SCROLL | SWT.WRAP;
                }
                @Override protected Control createDialogArea(Composite parent) {
                    var area = super.createDialogArea(parent);
                    GridDataFactory.fillDefaults().grab(true, true).hint(480, 95).applyTo(getText());
                    return area;
                }
            };
            if (input.open() != Window.OK) return;
            if (dirty(project.getFile(row.file()))) {
                MessageDialog.openWarning(getShell(), "Unsaved Changes",
                        "Save or discard edits in the source editor, then reload the manager.");
                return;
            }
            source.save(input.getValue());
            reload();
        } catch (Exception ex) {
            MessageDialog.openError(getShell(), "Could Not Save",
                    "Check for a changed, linked or read-only file. Reload the manager before retrying.");
        }
    }

    @Override
    protected void createButtonsForButtonBar(Composite parent) {
        createButton(parent, IDialogConstants.CLOSE_ID, IDialogConstants.CLOSE_LABEL, true);
    }

    @Override
    protected void buttonPressed(int buttonId) {
        if (buttonId == IDialogConstants.CLOSE_ID) close();
        else super.buttonPressed(buttonId);
    }
}
