package com.winlator.ide;

import android.app.Activity;
import android.content.Intent;

import com.winlator.EditorActivity;
import com.winlator.XServerDisplayActivity;
import com.winlator.container.Container;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

/**
 * Decouples {@link EditorActivity} and {@link BuildExecutionCoordinator} from the details of
 * constructing {@link XServerDisplayActivity} launch intents and graphics diagnostics.
 */
public final class ContainerRuntimeBridge {
    private final File editorDirectory;
    private final String windowsEditorDirectory;

    public ContainerRuntimeBridge(File editorDirectory, String windowsEditorDirectory) {
        this.editorDirectory = editorDirectory;
        this.windowsEditorDirectory = windowsEditorDirectory;
    }

    public void writeGraphicsDiagnostics(Container container, IdeProject activeProject,
                                         File projectRoot) throws IOException {
        File projectDirectory = projectRoot != null ? projectRoot : editorDirectory;
        File localOpenGl = new File(new File(projectDirectory, "build"), "opengl32.dll");
        boolean raylibVirgl = activeProject != null &&
            IdeProject.TYPE_RAYLIB.equals(activeProject.getProjectType()) &&
            "virgl".equals(container.getGraphicsDriver());
        String diagnostics = "Graphics driver: " + container.getGraphicsDriver() + "\n" +
            "Box64 preset: " + container.getBox64Preset() + "\n" +
            "Executable-local opengl32.dll: " + (localOpenGl.isFile() ? "present" : "not found") + "\n" +
            "Raylib linkage: static library (raylib.dll is not required)\n" +
            "Raylib OpenGL context: " +
                (raylibVirgl ? "OpenGL 3.3 default (container override has priority)" : "container default") + "\n" +
            "Run mode: graphical process in Explorer desktop\n";
        File diagnosticsFile = new File(editorDirectory, "run_diagnostics.txt");
        try (OutputStreamWriter writer = new OutputStreamWriter(
            new FileOutputStream(diagnosticsFile), StandardCharsets.UTF_8)) {
            writer.write(diagnostics);
        }
    }

    public void launchContainerSession(
        Activity activity,
        Container container,
        IdeProject activeProject,
        ProjectBuildManager.BuildPreparationResult preparation,
        boolean nativeBuild,
        boolean graphicalMode,
        boolean buildOnly
    ) {
        Intent intent = new Intent(activity, XServerDisplayActivity.class);
        intent.putExtra("container_id", container.id);
        intent.putExtra(EditorActivity.EXTRA_RUN_COMMAND,
            "cmd.exe /c " + windowsEditorDirectory + "\\ide_run.bat");
        if (nativeBuild && graphicalMode && activeProject != null &&
            IdeProject.TYPE_RAYLIB.equals(activeProject.getProjectType())) {
            intent.putExtra(EditorActivity.EXTRA_RAYLIB_GRAPHICS, true);
        }
        if (buildOnly || !graphicalMode) {
            intent.putExtra(EditorActivity.EXTRA_RUN_MODE, EditorActivity.RUN_MODE_CLI);
        }
        if (nativeBuild && !buildOnly) {
            intent.putExtra(EditorActivity.EXTRA_RUN_COMPLETION_FILE,
                preparation.getArtifacts().getRunFinishedFile().getAbsolutePath());
        }
        activity.startActivity(intent);
    }
}
