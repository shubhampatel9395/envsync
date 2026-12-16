package com.envsync.eclipse.ui;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import org.eclipse.core.runtime.Adapters;

import org.eclipse.core.resources.IProject;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.layout.GridDataFactory;
import org.eclipse.ui.dialogs.PropertyPage;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.jface.viewers.TableViewerColumn;
import org.eclipse.jface.window.Window;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.MouseAdapter;
import org.eclipse.swt.events.MouseEvent;
import org.eclipse.swt.events.SelectionAdapter;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;

import com.envsync.eclipse.Activator;
import com.envsync.eclipse.EnvironmentSnapshot;
import com.envsync.eclipse.ProfileService;

/**
 * Project Property Page for EnvSync - Edit .env variables in a table.
 */
public class EnvSyncPropertyPage extends PropertyPage {

    private TableViewer viewer;
    private Combo profileCombo;
    private Button addButton, editButton, deleteButton, syncButton;
    private Map<String, String> variables = new LinkedHashMap<>();
    private String currentProfile = ProfileService.AUTO;
    private IProject project;
    private EnvironmentSnapshot snapshot;
    private boolean dirty = false;


    @Override
    protected Control createContents(Composite parent) {
        Composite comp = new Composite(parent, SWT.NONE);
        comp.setLayout(new GridLayout(1, false));
        comp.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        // Profile selector
        createProfileSection(comp);

        // Toolbar
        createToolbar(comp);

        // Variables table
        createTable(comp);

        // Load initial data
        loadData();

        return comp;
    }

    private void createProfileSection(Composite parent) {
        Composite section = new Composite(parent, SWT.NONE);
        section.setLayout(new GridLayout(3, false));
        section.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        Label label = new Label(section, SWT.NONE);
        label.setText("Active Profile:");
        GridDataFactory.fillDefaults().align(SWT.BEGINNING, SWT.CENTER).applyTo(label);

        profileCombo = new Combo(section, SWT.DROP_DOWN | SWT.READ_ONLY);
        profileCombo.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        profileCombo.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                if (dirty && !MessageDialog.openConfirm(getShell(), "Discard edits?",
                        "Discard unsaved variable edits before switching profile?")) {
                    profileCombo.setText(currentProfile);
                    return;
                }
                saveCurrentProfile();
                loadData();
            }
        });

        Button openManager = new Button(section, SWT.PUSH);
        openManager.setText("Environment Manager...");
        openManager.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                openManager();
            }
        });
    }

    private void createToolbar(Composite parent) {
        Composite toolbar = new Composite(parent, SWT.NONE);
        toolbar.setLayout(new GridLayout(5, false));
        toolbar.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        addButton = new Button(toolbar, SWT.PUSH);
        addButton.setText("Add Variable");
        addButton.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                addVariable();
            }
        });

        editButton = new Button(toolbar, SWT.PUSH);
        editButton.setText("Edit");
        editButton.setEnabled(false);
        editButton.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                editVariable();
            }
        });

        deleteButton = new Button(toolbar, SWT.PUSH);
        deleteButton.setText("Delete");
        deleteButton.setEnabled(false);
        deleteButton.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                deleteVariable();
            }
        });

        new Label(toolbar, SWT.NONE); // spacer

        syncButton = new Button(toolbar, SWT.PUSH);
        syncButton.setText("Sync to .env");
        syncButton.setToolTipText("Save only explicit changes to the active environment file");
        syncButton.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                syncToEnvFile();
            }
        });
    }

    private void createTable(Composite parent) {
        viewer = new TableViewer(parent, SWT.BORDER | SWT.FULL_SELECTION | SWT.MULTI);
        viewer.getTable().setHeaderVisible(true);
        viewer.getTable().setLinesVisible(true);
        viewer.getTable().setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        // Columns
        TableViewerColumn colKey = new TableViewerColumn(viewer, SWT.LEFT);
        colKey.getColumn().setText("Variable");
        colKey.getColumn().setWidth(200);
        colKey.setLabelProvider(new ColumnLabelProvider() {
            @Override
            public String getText(Object element) {
                return ((Map.Entry<?, ?>) element).getKey().toString();
            }
        });

        TableViewerColumn colValue = new TableViewerColumn(viewer, SWT.LEFT);
        colValue.getColumn().setText("Value");
        colValue.getColumn().setWidth(300);
        colValue.setLabelProvider(new ColumnLabelProvider() {
            @Override
            public String getText(Object element) {
                return java.util.Objects.toString(((Map.Entry<?, ?>) element).getValue(), "");
            }
        });

        TableViewerColumn colProfile = new TableViewerColumn(viewer, SWT.LEFT);
        colProfile.getColumn().setText("Profile");
        colProfile.getColumn().setWidth(100);
        colProfile.setLabelProvider(new ColumnLabelProvider() {
            @Override
            public String getText(Object element) {
                return snapshot == null ? currentProfile : snapshot.profile();
            }
        });

        TableViewerColumn colSource = new TableViewerColumn(viewer, SWT.LEFT);
        colSource.getColumn().setText("Source");
        colSource.getColumn().setWidth(120);
        colSource.setLabelProvider(new ColumnLabelProvider() {
            @Override
            public String getText(Object element) {
                String key = ((Map.Entry<?, ?>) element).getKey().toString();
                return snapshot == null ? "Unsaved" : snapshot.fileSource(key);
            }
        });

        viewer.setContentProvider(ArrayContentProvider.getInstance());
        

        // Selection listener for toolbar buttons
        viewer.addSelectionChangedListener(event -> {
            boolean hasSelection = snapshot != null && !snapshot.missingProfile() && !event.getSelection().isEmpty();
            editButton.setEnabled(hasSelection);
            deleteButton.setEnabled(hasSelection);
        });

        // Double-click to edit
        viewer.getTable().addMouseListener(new MouseAdapter() {
            @Override
            public void mouseDoubleClick(MouseEvent e) {
                if (editButton.isEnabled() && !viewer.getSelection().isEmpty()) {
                    editVariable();
                }
            }
        });
    }

    private void loadData() {
        project = getElement() == null ? null : Adapters.adapt(getElement(), IProject.class);
        if (project == null || !project.isAccessible() || project.getLocationURI() == null
                || !"file".equalsIgnoreCase(project.getLocationURI().getScheme())) {
            project = null;
            setErrorMessage("Select an accessible local project.");
            setValid(false);
            addButton.setEnabled(false);
            syncButton.setEnabled(false);
            profileCombo.setEnabled(false);
            return;
        }

        // Load saved profile preference
        try {
            currentProfile = ProfileService.getActiveProfile(project);
        } catch (Exception e) {
            currentProfile = ProfileService.AUTO;
        }

        // Populate profile combo
        populateProfiles();

        // Load variables from .env files
        loadVariables();
    }

    private void populateProfiles() {
        try {
            List<String> profiles = ProfileService.getAvailableProfiles(project);

            String[] items = profiles.toArray(new String[0]);
            profileCombo.setItems(items);
            int index = profiles.indexOf(currentProfile);
            profileCombo.select(index >= 0 ? index : 0);
            currentProfile = profileCombo.getText();
        } catch (Exception e) {
            profileCombo.setItems(new String[]{ProfileService.AUTO});
            profileCombo.select(0);
            currentProfile = ProfileService.AUTO;
        }
    }

    private void loadVariables() {
        try {
            snapshot = EnvironmentSnapshot.load(project, "");
            setMessage(snapshot.missingProfile() ? "Profile file missing. Using base and local files." : null);
            variables = new LinkedHashMap<>(snapshot.fileValues());
            addButton.setEnabled(!snapshot.missingProfile());
            syncButton.setEnabled(!snapshot.missingProfile());

            viewer.setInput(new ArrayList<>(variables.entrySet()));
            dirty = false;
        } catch (Exception e) {
            Activator.logInfo("Failed to load variables (" + e.getClass().getSimpleName() + ")");
            snapshot = null;
            dirty = false;
            addButton.setEnabled(false);
            syncButton.setEnabled(false);
            setMessage("Cannot read environment files. Check file access, syntax and references.");
            variables.clear();
            viewer.setInput(Collections.emptyList());
        }
    }

    private void saveCurrentProfile() {
        if (project == null) return;
        String newProfile = profileCombo.getText();
        if (!newProfile.equals(currentProfile)) {
            try {
                ProfileService.setActiveProfile(project, newProfile);
                currentProfile = newProfile;
            } catch (Exception e) {
                Activator.logError("Failed to save profile", e);
            }
        }
    }

    private void addVariable() {
        VariableDialog dialog = new VariableDialog(getShell(), "", "");
        if (dialog.open() == Window.OK) {
            if (variables.containsKey(dialog.getKey()) || snapshot.fileValues().containsKey(dialog.getKey())) {
                MessageDialog.openWarning(getShell(), "Existing variable", "Edit the existing variable instead.");
                return;
            }
            variables.put(dialog.getKey(), dialog.getValue());
            viewer.setInput(new ArrayList<>(variables.entrySet()));
            dirty = true;
        }
    }

    private void editVariable() {
        IStructuredSelection sel = (IStructuredSelection) viewer.getSelection();
        if (sel.isEmpty()) return;

        Map.Entry<String, String> entry = (Map.Entry<String, String>) sel.getFirstElement();
        VariableDialog dialog = new VariableDialog(getShell(), entry.getKey(), entry.getValue());
        if (dialog.open() == Window.OK) {
            if (!entry.getKey().equals(dialog.getKey()) && (variables.containsKey(dialog.getKey())
                    || snapshot.fileValues().containsKey(dialog.getKey()))) {
                MessageDialog.openWarning(getShell(), "Existing variable", "Choose an unused variable name.");
                return;
            }
            variables.remove(entry.getKey());
            variables.put(dialog.getKey(), dialog.getValue());
            viewer.setInput(new ArrayList<>(variables.entrySet()));
            dirty = true;
        }
    }

    private void deleteVariable() {
        IStructuredSelection sel = (IStructuredSelection) viewer.getSelection();
        if (sel.isEmpty()) return;

        if (MessageDialog.openConfirm(getShell(), "Delete Variables",
            "Delete " + sel.size() + " variable(s)?")) {
            for (Object obj : sel.toList()) {
                Map.Entry<?, ?> entry = (Map.Entry<?, ?>) obj;
                variables.remove(entry.getKey());
            }
            viewer.setInput(new ArrayList<>(variables.entrySet()));
            dirty = true;
        }
    }

    private void syncToEnvFile() {
        if (snapshot == null || !dirty || snapshot.missingProfile()) return;
        String name = snapshot.syncTarget();
        if (!MessageDialog.openConfirm(getShell(), "Save variable edits?",
                "Save your additions, changes and deletions to " + project.getName() + "/" + name
                + "? Inherited values will not be copied.")) return;
        try {
            var sources = new ArrayList<>(snapshot.loaded());
            if (!sources.contains(name)) sources.add(name);
            for (String source : sources) {
                if (EnvironmentManagerDialog.dirty(project.getFile(source))) {
                    MessageDialog.openWarning(getShell(), "Unsaved Changes",
                            "Save or discard editor changes and reload before syncing.");
                    return;
                }
            }
            snapshot.saveEdits(variables);
            loadData();
        } catch (Exception e) {
            MessageDialog.openError(getShell(), "Sync Failed",
                    "Check for changed, linked or read-only files. Edit inherited, computed, duplicate or "
                    + "multiline definitions in their source file. Reload before retrying.");
        }
    }

    private void openManager() {
        if (project == null) return;
        if (dirty) {
            MessageDialog.openInformation(getShell(), "Unsaved Variables",
                    "Sync your pending changes or restore defaults before opening the Environment Manager.");
            return;
        }
        new EnvironmentManagerDialog(getShell(), project).open();
        loadData();
    }

    @Override
    public boolean performOk() {
        if (dirty && !MessageDialog.openConfirm(getShell(), "Unsaved variables",
                "Variable edits are not written until Sync to .env is used. Close without saving edits?")) {
            return false;
        }
        saveCurrentProfile();
        return super.performOk();
    }

    @Override
    protected void performDefaults() {
        if (!dirty || MessageDialog.openConfirm(getShell(), "Discard edits?", "Reload variables from disk?")) {
            loadData();
        }
        super.performDefaults();
    }
}
