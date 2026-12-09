package com.winlator.ide;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.winlator.R;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;

/**
 * Handles IDE dialogs for creating projects (with templates), files, folders,
 * renaming/deleting nodes or secondary projects, and execution lock recovery.
 */
public final class ProjectDialogHelper {
    public interface Listener {
        void onCreateProjectRequested(String name, String projectType, String runMode,
                                      String linkerFlags, String defaultSource);
        void onActivateProjectRequested(IdeProject project);
        void onCreateFileRequested(String enteredName, File parentDirectory);
        void onCreateFolderRequested(String folderName, File parentDirectory);
        void onOpenFileFromTree(File file);
        void onRenameNodeRequested(File node, String newName);
        void onDeleteNodeRequested(File node);
        void onCancelExecutionRequested();
        void onReleaseLockRequested();
    }

    private final Context context;
    private final Listener listener;

    public ProjectDialogHelper(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void showNewProjectDialog() {
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        container.setPadding(pad, dp(8), pad, dp(4));

        EditText projectNameInput = new EditText(context);
        projectNameInput.setSingleLine(true);
        projectNameInput.setInputType(InputType.TYPE_CLASS_TEXT);
        projectNameInput.setHint(R.string.editor_project_name);
        projectNameInput.setTextColor(context.getColor(R.color.ide_text_primary));
        projectNameInput.setHintTextColor(context.getColor(R.color.ide_text_secondary));
        container.addView(projectNameInput);

        Spinner templateSpinner = new Spinner(context);
        ArrayAdapter<String> templateAdapter = new ArrayAdapter<>(
            context, android.R.layout.simple_spinner_item,
            new String[]{"Console (C++17 CLI)", "Raylib (Graphics X11)", "Win32 GUI (Windows)"});
        templateAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        templateSpinner.setAdapter(templateAdapter);
        templateSpinner.setPopupBackgroundResource(R.color.ide_bg_elevated);
        LinearLayout.LayoutParams spinnerParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        spinnerParams.topMargin = dp(10);
        container.addView(templateSpinner, spinnerParams);

        new AlertDialog.Builder(context)
            .setTitle(R.string.editor_new_project)
            .setView(container)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok, (dialog, which) -> {
                int pos = templateSpinner.getSelectedItemPosition();
                String type = IdeProject.TYPE_CONSOLE;
                String runMode = "cli";
                String linkerFlags = "";
                String source = context.getString(R.string.editor_default_source);
                if (pos == 1) {
                    type = IdeProject.TYPE_RAYLIB;
                    runMode = "gui";
                    linkerFlags = "-L. -lraylib -lopengl32 -lgdi32 -lwinmm";
                    source = context.getString(R.string.editor_raylib_default_source);
                }
                else if (pos == 2) {
                    type = IdeProject.TYPE_WIN32;
                    runMode = "gui";
                    linkerFlags = "-mwindows";
                    source = context.getString(R.string.editor_win32_default_source);
                }
                listener.onCreateProjectRequested(
                    projectNameInput.getText().toString(), type, runMode, linkerFlags, source);
            })
            .show();
    }

    public void showNewFileDialog(File parentDirectory) {
        EditText fileNameInput = new EditText(context);
        fileNameInput.setSingleLine(true);
        fileNameInput.setInputType(InputType.TYPE_CLASS_TEXT);
        fileNameInput.setHint(R.string.editor_file_name_prompt);
        fileNameInput.setTextColor(context.getColor(R.color.ide_text_primary));
        fileNameInput.setHintTextColor(context.getColor(R.color.ide_text_secondary));
        fileNameInput.setPadding(dp(16), dp(12), dp(16), dp(12));

        new AlertDialog.Builder(context)
            .setTitle(R.string.editor_new_file)
            .setView(fileNameInput)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok, (dialog, which) ->
                listener.onCreateFileRequested(fileNameInput.getText().toString(), parentDirectory))
            .show();
    }

    public void showNewFolderDialog(File parentDirectory) {
        EditText folderNameInput = new EditText(context);
        folderNameInput.setSingleLine(true);
        folderNameInput.setInputType(InputType.TYPE_CLASS_TEXT);
        folderNameInput.setHint(R.string.editor_folder_name_prompt);
        folderNameInput.setTextColor(context.getColor(R.color.ide_text_primary));
        folderNameInput.setHintTextColor(context.getColor(R.color.ide_text_secondary));
        folderNameInput.setPadding(dp(16), dp(12), dp(16), dp(12));

        new AlertDialog.Builder(context)
            .setTitle(R.string.editor_new_folder)
            .setView(folderNameInput)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok, (dialog, which) ->
                listener.onCreateFolderRequested(folderNameInput.getText().toString(), parentDirectory))
            .show();
    }

    public void showNodeOptions(File node, File projectRoot, Set<String> editableExtensions, View anchor) {
        PopupMenu menu = new PopupMenu(context, anchor);
        if (node.isFile() && isEditable(node, editableExtensions)) {
            menu.getMenu().add(0, 1, 0, R.string.edit);
        }
        if (node.isDirectory()) {
            menu.getMenu().add(0, 2, 1, R.string.editor_new_file);
            menu.getMenu().add(0, 5, 2, R.string.editor_new_folder);
        }
        if (!node.equals(projectRoot)) {
            menu.getMenu().add(0, 3, 3, R.string.editor_rename);
            menu.getMenu().add(0, 4, 4, R.string.editor_delete);
        }
        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) {
                listener.onOpenFileFromTree(node);
                return true;
            }
            if (id == 2) {
                showNewFileDialog(node);
                return true;
            }
            if (id == 5) {
                showNewFolderDialog(node);
                return true;
            }
            if (id == 3) {
                showRenameDialog(node);
                return true;
            }
            if (id == 4) {
                confirmDeleteNode(node);
                return true;
            }
            return false;
        });
        menu.show();
    }

    public void showRenameDialog(File node) {
        EditText nameInput = new EditText(context);
        nameInput.setSingleLine(true);
        nameInput.setInputType(InputType.TYPE_CLASS_TEXT);
        nameInput.setText(node.getName());
        nameInput.setTextColor(context.getColor(R.color.ide_text_primary));
        new AlertDialog.Builder(context)
            .setTitle(R.string.editor_rename)
            .setView(nameInput)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok, (dialog, which) ->
                listener.onRenameNodeRequested(node, nameInput.getText().toString().trim()))
            .show();
    }

    public void confirmDeleteNode(File node) {
        new AlertDialog.Builder(context)
            .setMessage(context.getString(R.string.editor_confirm_delete, node.getName()))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.editor_delete, (dialog, which) -> listener.onDeleteNodeRequested(node))
            .show();
    }

    public void showProjectSelectionDialog(File editorDirectory, IdeProject activeProject) {
        if (editorDirectory == null) {
            Toast.makeText(context, R.string.editor_storage_permission_required, Toast.LENGTH_LONG).show();
            return;
        }
        ArrayList<IdeProject> projects = new ArrayList<>();
        try {
            projects.add(IdeProject.loadOrCreate(editorDirectory, "Workspace"));
            File projectsDirectory = new File(editorDirectory, "projects");
            File[] directories = projectsDirectory.listFiles(File::isDirectory);
            if (directories != null) {
                Arrays.sort(directories, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
                for (File directory : directories) {
                    if (directory.getName().startsWith(".import-") ||
                        !new File(directory, "project.json").isFile()) continue;
                    projects.add(IdeProject.loadOrCreate(directory, directory.getName()));
                }
            }
        }
        catch (IOException e) {
            Toast.makeText(context, context.getString(R.string.editor_file_read_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
            return;
        }

        String[] names = new String[projects.size()];
        for (int i = 0; i < projects.size(); i++) {
            IdeProject project = projects.get(i);
            names[i] = project.getRootDirectory().equals(editorDirectory)
                ? project.getName() + " (Workspace)" : project.getName();
        }
        new AlertDialog.Builder(context)
            .setTitle(R.string.editor_switch_project)
            .setItems(names, (dialog, which) -> listener.onActivateProjectRequested(projects.get(which)))
            .setNeutralButton(R.string.editor_delete_project, (dialog, which) -> {
                if (activeProject == null || activeProject.getRootDirectory().equals(editorDirectory)) {
                    Toast.makeText(context, R.string.editor_workspace_cannot_delete, Toast.LENGTH_SHORT).show();
                    return;
                }
                new AlertDialog.Builder(context)
                    .setMessage(context.getString(R.string.editor_confirm_delete_project, activeProject.getName()))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.editor_delete, (d, w) -> {
                        deleteRecursively(activeProject.getRootDirectory());
                        try {
                            listener.onActivateProjectRequested(
                                IdeProject.loadOrCreate(editorDirectory, "Workspace"));
                        }
                        catch (IOException ignored) {}
                    })
                    .show();
            })
            .setNegativeButton(R.string.cancel, null)
            .show();
    }

    public void showExecutionRecoveryDialog(BuildExecutionCoordinator.ExecutionSnapshot snapshot) {
        if (snapshot == null) return;
        BuildExecutionCoordinator.State state = snapshot.getState();
        String guestInfo = "";
        if (snapshot.getHandle() != null) {
            ProcessExecutionHandle.GuestProcessInfo guest = snapshot.getHandle().getGuest();
            guestInfo = "\nGuest target: " + guest.getExecutableName() +
                " (" + guest.getRunMode() + ")";
        }
        String message = "Current state: " + state.name() + "\n" +
            snapshot.getStatusMessage() + guestInfo +
            "\n\n" + context.getString(R.string.editor_execution_recovery_footer);

        AlertDialog.Builder builder = new AlertDialog.Builder(context)
            .setTitle(state == BuildExecutionCoordinator.State.UNKNOWN
                ? R.string.editor_execution_lock_title
                : R.string.editor_execution_busy_title)
            .setMessage(message)
            .setNegativeButton(R.string.cancel, null);

        if (state == BuildExecutionCoordinator.State.BUILDING ||
            state == BuildExecutionCoordinator.State.RUNNING ||
            state == BuildExecutionCoordinator.State.PREPARING) {
            builder.setNeutralButton(R.string.editor_cancel_run, (dialog, which) ->
                listener.onCancelExecutionRequested());
        }
        builder.setPositiveButton(R.string.editor_release_lock, (dialog, which) ->
            listener.onReleaseLockRequested());
        builder.show();
    }

    private static boolean isEditable(File file, Set<String> editableExtensions) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (name.equals("project.json")) return false;
        int dot = name.lastIndexOf('.');
        String ext = dot >= 0 ? name.substring(dot) : "";
        return editableExtensions.contains(ext);
    }

    private static boolean deleteRecursively(File node) {
        if (node == null || !node.exists()) return true;
        if (node.isDirectory()) {
            File[] children = node.listFiles();
            if (children != null) {
                for (File child : children) if (!deleteRecursively(child)) return false;
            }
        }
        return node.delete();
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
