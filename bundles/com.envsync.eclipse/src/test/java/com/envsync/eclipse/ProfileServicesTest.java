package com.envsync.eclipse;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;

import org.eclipse.core.resources.IProject;
import org.eclipse.jface.viewers.StructuredSelection;
import org.eclipse.ui.IEditorInput;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.ISelectionService;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchWindow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProfileServicesTest {
    @Test
    void discoveryAndFallbacks(@TempDir Path root) throws Exception {
        var project = project(root);
        assertEquals(List.of("Auto-detect", "Base only"), ProfileService.getAvailableProfiles(project));
        for (String suffix : List.of("default", "local", "example", "qa")) {
            Files.createFile(root.resolve(".env." + suffix));
        }
        assertEquals(List.of("Auto-detect", "Base only", "qa"), ProfileService.getAvailableProfiles(project));
        assertThrows(IllegalArgumentException.class, () -> ProfileService.setActiveProfile(project, "missing"));
        assertEquals("Auto-detect", ProfileService.getActiveProfile(null));
        assertEquals("Base only", ProfileService.label("default"));
    }

    @Test
    void activeEditorAndExplorerSelection() {
        var selected = project(null);
        var edited = project(null);
        var input = stub(IEditorInput.class, method -> edited);
        var editor = stub(IEditorPart.class, method -> input);
        var selection = stub(ISelectionService.class, method -> new StructuredSelection(selected));
        boolean[] editing = { true };
        var page = stub(IWorkbenchPage.class, method ->
                method.equals("getActiveEditor") || editing[0] ? editor : null);
        var window = stub(IWorkbenchWindow.class, method ->
                method.equals("getActivePage") ? page : selection);

        assertNull(ProjectSelectionService.getActiveProject(null));
        assertSame(edited, ProjectSelectionService.getActiveProject(window));
        editing[0] = false;
        assertSame(selected, ProjectSelectionService.getActiveProject(window));
        assertNull(ProjectSelectionService.getSelectedProject(StructuredSelection.EMPTY));
    }

    private static IProject project(Path root) {
        return (IProject) Proxy.newProxyInstance(IProject.class.getClassLoader(),
                new Class<?>[] { IProject.class }, (self, method, args) -> switch (method.getName()) {
                    case "isAccessible" -> true;
                    case "getProject" -> self;
                    case "getLocationURI" -> root.toUri();
                    default -> throw new AssertionError(method);
                });
    }

    private static <T> T stub(Class<T> type, Function<String, Object> response) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (self, method, args) -> response.apply(method.getName())));
    }
}
