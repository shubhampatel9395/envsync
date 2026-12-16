package com.envsync.eclipse.ui;

import java.util.List;
import java.util.Set;
import org.eclipse.swt.widgets.Combo;
import java.util.ArrayList;
import org.eclipse.jface.preference.PreferenceDialog;
import org.eclipse.ui.dialogs.PreferencesUtil;
import org.eclipse.swt.dnd.Clipboard;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.dnd.Transfer;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.debug.core.ILaunchConfiguration;
import org.eclipse.debug.core.ILaunchConfigurationWorkingCopy;
import org.eclipse.debug.ui.AbstractLaunchConfigurationTab;
import org.eclipse.jdt.launching.IJavaLaunchConfigurationConstants;
import org.eclipse.jface.action.Action;
import org.eclipse.jface.action.MenuManager;
import org.eclipse.jface.action.Separator;
import org.eclipse.jface.layout.GridDataFactory;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.jface.viewers.TableViewerColumn;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.SelectionAdapter;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Menu;

import com.envsync.eclipse.Activator;
import com.envsync.eclipse.ProfileService;
import com.envsync.eclipse.listeners.LaunchConfigListener;

import org.eclipse.debug.core.ILaunchManager;

/**
 * Custom Environment tab for launch configurations. Shows resolved .env
 * variables (read-only) with "Edit in EnvSync" button.
 */
public class EnvSyncLaunchTab extends AbstractLaunchConfigurationTab {

	private TableViewer viewer;
	private MenuManager menuManager;
	private Button editButton;
	private Button enabledCheckbox;
	private ILaunchConfiguration configuration;
	private Combo mode;
	private Combo profiles;
	private Button preferLauncher;
	private boolean preferenceChanged;
	private String delegateId;

	@Override
	public void createControl(Composite parent) {
		Composite comp = new Composite(parent, SWT.NONE);
		comp.setLayout(new GridLayout(1, false));
		comp.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

		// Header with enable checkbox
		Composite header = new Composite(comp, SWT.NONE);
		header.setLayout(new GridLayout(3, false));
		header.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

		enabledCheckbox = new Button(header, SWT.CHECK);
		enabledCheckbox.setText("Enable EnvSync (.env injection)");
		enabledCheckbox.setToolTipText("Enable EnvSync for supported launch integrations");
		GridDataFactory.fillDefaults().grab(true, false).applyTo(enabledCheckbox);

		Label spacer = new Label(header, SWT.NONE);
		GridDataFactory.fillDefaults().grab(true, false).applyTo(spacer);

		editButton = new Button(header, SWT.PUSH);
		editButton.setText("Edit in EnvSync...");
		editButton.setToolTipText("Open project EnvSync property page to edit .env variables");
		editButton.addSelectionListener(new SelectionAdapter() {
			@Override
			public void widgetSelected(SelectionEvent e) {
				openPropertyPage();
			}
		});
		GridDataFactory.fillDefaults().align(SWT.END, SWT.CENTER).applyTo(editButton);

		preferLauncher = new Button(comp, SWT.CHECK);
		preferLauncher.setText("Prefer the EnvSync launcher for Run and Debug in this configuration");
		preferLauncher.addListener(SWT.Selection, event -> {
			preferenceChanged = true;
			updateLaunchConfigurationDialog();
		});

		Composite row = new Composite(comp, SWT.NONE);
		row.setLayout(new GridLayout(3, false));
		new Label(row, SWT.NONE).setText("Profile:");
		mode = new Combo(row, SWT.READ_ONLY);
		mode.setItems("Follow Project Profile", "Fixed Launch Profile");
		profiles = new Combo(row, SWT.READ_ONLY);
		GridDataFactory.fillDefaults().hint(160, SWT.DEFAULT).applyTo(profiles);
		mode.addListener(SWT.Selection, event -> changed());
		profiles.addListener(SWT.Selection, event -> changed());
		new Label(comp, SWT.NONE).setText("EnvSync launchers override matching Environment entries. Other entries are preserved.");

		// Table viewer for environment variables
		viewer = new TableViewer(comp, SWT.BORDER | SWT.FULL_SELECTION | SWT.MULTI);
		viewer.getTable().setHeaderVisible(true);
		viewer.getTable().setLinesVisible(true);
		viewer.getTable().setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

		createColumns();
		viewer.setContentProvider(ArrayContentProvider.getInstance());

		// Context menu
		createContextMenu();

		setControl(comp);
		enabledCheckbox.addListener(SWT.Selection, event -> changed());
	}

	private void createColumns() {
		TableViewerColumn colKey = new TableViewerColumn(viewer, SWT.LEFT);
		colKey.getColumn().setText("Variable");
		colKey.getColumn().setWidth(200);
		colKey.setLabelProvider(new ColumnLabelProvider() {
			@Override
			public String getText(Object element) {
				return ((LaunchPreviewRow) element).key();
			}
		});

		TableViewerColumn colValue = new TableViewerColumn(viewer, SWT.LEFT);
		colValue.getColumn().setText("Value");
		colValue.getColumn().setWidth(300);
		colValue.setLabelProvider(new ColumnLabelProvider() {
			@Override
			public String getText(Object element) {
				return ((LaunchPreviewRow) element).value();
			}
		});

		TableViewerColumn colSource = new TableViewerColumn(viewer, SWT.LEFT);
		colSource.getColumn().setText("Source");
		colSource.getColumn().setWidth(150);
		colSource.setLabelProvider(new ColumnLabelProvider() {
			@Override
			public String getText(Object element) {
				return ((LaunchPreviewRow) element).source();
			}
		});
	}

	private void createContextMenu() {
		menuManager = new MenuManager();
		MenuManager menuMgr = menuManager;

		menuMgr.add(new Action("Copy Variable Name") {
			@Override
			public void run() {
				copySelection(true, false);
			}
		});
		menuMgr.add(new Action("Copy Value") {
			@Override
			public void run() {
				copySelection(false, true);
			}
		});
		menuMgr.add(new Action("Copy Both") {
			@Override
			public void run() {
				copySelection(true, true);
			}
		});
		menuMgr.add(new Separator());
		menuMgr.add(new Action("Open .env File") {
			@Override
			public void run() {
				openEnvFile();
			}
		});

		Menu menu = menuMgr.createContextMenu(viewer.getTable());
		viewer.getTable().setMenu(menu);
	}

	private void copySelection(boolean copyKey, boolean copyValue) {
		IStructuredSelection sel = (IStructuredSelection) viewer.getSelection();
		StringBuilder sb = new StringBuilder();
		for (Object obj : sel.toList()) {
			LaunchPreviewRow entry = (LaunchPreviewRow) obj;
			if (copyKey)
				sb.append(entry.key());
			if (copyKey && copyValue)
				sb.append("=");
			if (copyValue)
				sb.append(entry.value());
			sb.append("\n");
		}
		if (sb.length() > 0) {
			sb.setLength(sb.length() - 1);
			setClipboard(sb.toString());
		}
	}

	private void setClipboard(String text) {
		Clipboard clipboard = new Clipboard(viewer.getControl().getDisplay());
		try {
			clipboard.setContents(new Object[] { text }, new Transfer[] { TextTransfer.getInstance() });
		} finally {
			clipboard.dispose();
		}
	}

	private void openPropertyPage() {
		IProject project = getProject();
		if (project != null) {
			try {
				PreferenceDialog dialog = PreferencesUtil.createPropertyDialogOn(getShell(), project, null, null, null);
				if (dialog != null) {
					dialog.open();
					loadProfiles(fixedProfile());
					refreshPreview();
				}
			} catch (Exception e) {
				Activator.logError("Failed to open property page", e);
			}
		}
	}

	private void openEnvFile() {
		IProject project = getProject();
		if (project == null)
			return;
		try {
			var file = project.getFile(".env");
			var window = org.eclipse.ui.PlatformUI.getWorkbench().getActiveWorkbenchWindow();
			if (file.exists() && window != null && window.getActivePage() != null) {
				org.eclipse.ui.ide.IDE.openEditor(window.getActivePage(), file);
			}
		} catch (CoreException e) {
			Activator.logError("Failed to open .env file", e);
		}
	}

	private String fixedProfile() {
		return mode.getSelectionIndex() == 1 ? ProfileService.identifier(profiles.getText()) : "";
	}

	private void changed() {
		refreshPreview();
		updateLaunchConfigurationDialog();
	}

	private void loadProfiles(String fixed) {
		IProject project = getProject();
		var names = new ArrayList<>(ProfileService.getAvailableProfiles(project));
		// Keep explicit choices when importing a launch or temporarily switching branches.
		names.remove(ProfileService.AUTO);
		String choice = ProfileService.label(fixed);
		if (!fixed.isBlank() && !names.contains(choice)) names.add(choice);
		profiles.setItems(names.toArray(String[]::new));
		String selected = fixed.isBlank() ? ProfileService.getActiveProfile(project) : choice;
		profiles.select(Math.max(0, names.indexOf(selected)));
	}

	@Override
	public void setDefaults(ILaunchConfigurationWorkingCopy config) {
		config.setAttribute(LaunchConfigListener.ATTR_ENV_SYNC_ENABLED, true);
	}

	@Override
	public void initializeFrom(ILaunchConfiguration config) {
		configuration = config;
		preferenceChanged = false;
		enabledCheckbox.setSelection(LaunchConfigListener.isEnabled(config));
		try {
			String fixed = config.getAttribute(LaunchConfigListener.ATTR_FIXED_PROFILE, "");
			mode.select(fixed.isBlank() ? 0 : 1);
			loadProfiles(fixed);
			delegateId = IJavaLaunchConfigurationConstants.ID_JAVA_APPLICATION.equals(config.getType().getIdentifier())
					? "com.envsync.eclipse.launch.java" : "com.envsync.eclipse.launch.springBoot";
			preferLauncher.setSelection(prefers(config, ILaunchManager.RUN_MODE)
					&& prefers(config, ILaunchManager.DEBUG_MODE));
			refreshPreview();
		} catch (CoreException e) {
			setErrorMessage("Could not load EnvSync launch settings.");
		}
	}

	private boolean prefers(ILaunchConfiguration config, String launchMode) throws CoreException {
		var delegate = config.getPreferredDelegate(Set.of(launchMode));
		return delegate != null && delegateId.equals(delegate.getId());
	}

	@Override
	public void performApply(ILaunchConfigurationWorkingCopy config) {
		config.setAttribute(LaunchConfigListener.ATTR_ENV_SYNC_ENABLED, enabledCheckbox.getSelection());
		if (fixedProfile().isBlank()) {
			config.removeAttribute(LaunchConfigListener.ATTR_FIXED_PROFILE);
		} else {
			config.setAttribute(LaunchConfigListener.ATTR_FIXED_PROFILE, fixedProfile());
		}
		if (preferenceChanged) {
			String preferred = preferLauncher.getSelection() ? delegateId : null;
			config.setPreferredLaunchDelegate(Set.of(ILaunchManager.RUN_MODE), preferred);
			config.setPreferredLaunchDelegate(Set.of(ILaunchManager.DEBUG_MODE), preferred);
		}
	}

	@Override
	public String getName() {
		return "EnvSync";
	}

	@Override
	public Image getImage() {
		return Activator.getDefault() == null ? null
				: Activator.getDefault().getImageRegistry().get("envsync.tab.icon");
	}

	private void refreshPreview() {
		boolean enabled = enabledCheckbox.getSelection();
		editButton.setEnabled(enabled);
		mode.setEnabled(enabled);
		profiles.setEnabled(enabled && mode.getSelectionIndex() == 1);
		var project = getProject();
		String id = fixedProfile().isEmpty() ? ProfileService.configured(project) : fixedProfile();
		setMessage(enabled && ProfileService.missing(project, id)
				? "Profile file missing. Using base and local files until it returns." : null);
		viewer.setInput(enabled ? LaunchPreviewRow.load(project, fixedProfile(), configuration) : List.of());
	}

	private IProject getProject() {
		try {
			return configuration == null ? null : LaunchConfigListener.getProject(configuration);
		} catch (CoreException ignored) {
			return null;
		}
	}

	@Override
	public void dispose() {
		if (menuManager != null) {
			menuManager.dispose();
			menuManager = null;
		}
		super.dispose();
	}
}
