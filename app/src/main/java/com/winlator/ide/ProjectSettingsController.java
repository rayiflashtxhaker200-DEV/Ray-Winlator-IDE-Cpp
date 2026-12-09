package com.winlator.ide;

import android.content.Context;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import com.winlator.R;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Manages the Project Settings form (project type presets, entry point, include dirs, compiler/linker flags).
 */
public final class ProjectSettingsController {
    public interface Listener {
        void onProjectSettingsSaved(IdeProject project);
    }

    private static final String[] PROJECT_TYPES = {"Console", "Raylib", "Win32 GUI"};

    private final Context context;
    private final Spinner projectTypeSpinner;
    private final Spinner runModeSpinner;
    private final EditText entryPointEditText;
    private final EditText includeDirsEditText;
    private final EditText compilerFlagsEditText;
    private final EditText linkerFlagsEditText;
    private final EditText buildTimeoutEditText;
    private final CheckBox compileAllCheckBox;
    private final Listener listener;

    private IdeProject activeProject;
    private File projectRoot;
    private boolean loading;

    public ProjectSettingsController(Context context,
                                     Spinner projectTypeSpinner,
                                     Spinner runModeSpinner,
                                     EditText entryPointEditText,
                                     EditText includeDirsEditText,
                                     EditText compilerFlagsEditText,
                                     EditText linkerFlagsEditText,
                                     EditText buildTimeoutEditText,
                                     CheckBox compileAllCheckBox,
                                     View saveButton,
                                     Listener listener) {
        this.context = context;
        this.projectTypeSpinner = projectTypeSpinner;
        this.runModeSpinner = runModeSpinner;
        this.entryPointEditText = entryPointEditText;
        this.includeDirsEditText = includeDirsEditText;
        this.compilerFlagsEditText = compilerFlagsEditText;
        this.linkerFlagsEditText = linkerFlagsEditText;
        this.buildTimeoutEditText = buildTimeoutEditText;
        this.compileAllCheckBox = compileAllCheckBox;
        this.listener = listener;

        ArrayAdapter<String> projectTypeAdapter = new ArrayAdapter<>(
            context, android.R.layout.simple_spinner_item, PROJECT_TYPES);
        projectTypeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        projectTypeSpinner.setAdapter(projectTypeAdapter);
        projectTypeSpinner.setPopupBackgroundResource(R.color.ide_bg_elevated);
        projectTypeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (loading || activeProject == null ||
                    position == getProjectTypeIndex(activeProject.getProjectType())) {
                    return;
                }
                applyProjectTypePreset(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        saveButton.setOnClickListener(view -> save());
    }

    public boolean isLoading() {
        return loading;
    }

    public void load(IdeProject project, File root) {
        this.activeProject = project;
        this.projectRoot = root;
        if (project == null) return;
        loading = true;
        projectTypeSpinner.setSelection(getProjectTypeIndex(project.getProjectType()));
        entryPointEditText.setText(project.getEntryPoint());
        compileAllCheckBox.setChecked(project.isCompileAllCpp());
        includeDirsEditText.setText(joinLines(project.getIncludeDirs()));
        compilerFlagsEditText.setText(project.getCompilerFlags());
        linkerFlagsEditText.setText(project.getLinkerFlags());
        if (buildTimeoutEditText != null) {
            buildTimeoutEditText.setText(String.valueOf(project.getBuildTimeoutSeconds()));
        }
        runModeSpinner.setSelection("gui".equals(project.getRunMode()) ? 0 : 1);
        loading = false;
    }

    private void save() {
        if (activeProject == null || projectRoot == null) return;
        try {
            String entryPoint = entryPointEditText.getText().toString().trim().replace('\\', '/');
            if (entryPoint.isEmpty() || entryPoint.startsWith("/") || entryPoint.contains(":") ||
                containsParentSegment(entryPoint)) {
                throw new IOException("Enter a valid project-relative C or C++ entry point");
            }
            File entryFile = new File(projectRoot, entryPoint).getCanonicalFile();
            if (!entryFile.isFile() || !isWithinProject(entryFile)) {
                throw new IOException("The selected entry point does not exist inside this project");
            }
            if (!isCompiledSource(entryFile)) {
                throw new IOException("The entry point must be a C or C++ source file");
            }

            ArrayList<String> includeDirectories = new ArrayList<>();
            String rawIncludeDirectories = includeDirsEditText.getText().toString();
            for (String rawPath : rawIncludeDirectories.split("[,\\r\\n]+")) {
                String path = rawPath.trim().replace('\\', '/');
                if (path.isEmpty()) continue;
                if (path.startsWith("/") || path.contains(":") || containsParentSegment(path)) {
                    throw new IOException("Include directories must be project-relative paths");
                }
                File includeDirectory = new File(projectRoot, path).getCanonicalFile();
                if (!isWithinProject(includeDirectory)) {
                    throw new IOException("Include directory is outside this project: " + path);
                }
                includeDirectories.add(path);
            }

            activeProject.setEntryPoint(activeProject.relativePathOf(entryFile));
            activeProject.setCompileAllCpp(compileAllCheckBox.isChecked());
            activeProject.setIncludeDirs(includeDirectories);
            activeProject.setCompilerFlags(compilerFlagsEditText.getText().toString());
            activeProject.setLinkerFlags(linkerFlagsEditText.getText().toString());
            if (buildTimeoutEditText != null) {
                String rawTimeout = buildTimeoutEditText.getText().toString().trim();
                int timeoutSeconds = 180;
                if (!rawTimeout.isEmpty()) {
                    try {
                        timeoutSeconds = Math.max(0, Integer.parseInt(rawTimeout));
                    }
                    catch (NumberFormatException e) {
                        throw new IOException("Build timeout must be a valid number of seconds");
                    }
                }
                activeProject.setBuildTimeoutSeconds(timeoutSeconds);
            }
            activeProject.setProjectType(projectTypeSpinner.getSelectedItemPosition() == 1
                ? IdeProject.TYPE_RAYLIB
                : projectTypeSpinner.getSelectedItemPosition() == 2
                    ? IdeProject.TYPE_WIN32 : IdeProject.TYPE_CONSOLE);
            activeProject.setRunMode(runModeSpinner.getSelectedItemPosition() == 0 ? "gui" : "cli");
            activeProject.save();
            load(activeProject, projectRoot);
            listener.onProjectSettingsSaved(activeProject);
            Toast.makeText(context, R.string.editor_project_settings_saved, Toast.LENGTH_SHORT).show();
        }
        catch (IOException e) {
            Toast.makeText(context, context.getString(R.string.editor_save_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void applyProjectTypePreset(int position) {
        compilerFlagsEditText.setText("-std=c++17 -O2");
        if (position == 1) {
            linkerFlagsEditText.setText("-L. -lraylib -lopengl32 -lgdi32 -lwinmm");
        }
        else if (position == 2) {
            linkerFlagsEditText.setText("-mwindows");
        }
        else {
            linkerFlagsEditText.setText("");
        }
    }

    private static int getProjectTypeIndex(String projectType) {
        if (IdeProject.TYPE_RAYLIB.equals(projectType)) return 1;
        if (IdeProject.TYPE_WIN32.equals(projectType)) return 2;
        return 0;
    }

    private static String joinLines(List<String> values) {
        StringBuilder text = new StringBuilder();
        for (String value : values) {
            if (text.length() > 0) text.append('\n');
            text.append(value);
        }
        return text.toString();
    }

    private static boolean containsParentSegment(String path) {
        for (String part : path.split("/")) if (part.equals("..") || part.equals(".")) return true;
        return false;
    }

    private boolean isWithinProject(File file) throws IOException {
        String rootPath = projectRoot.getCanonicalPath();
        String filePath = file.getCanonicalPath();
        return filePath.equals(rootPath) || filePath.startsWith(rootPath + File.separator);
    }

    private static boolean isCompiledSource(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".c") || name.endsWith(".cpp") ||
            name.endsWith(".cc") || name.endsWith(".cxx");
    }
}
