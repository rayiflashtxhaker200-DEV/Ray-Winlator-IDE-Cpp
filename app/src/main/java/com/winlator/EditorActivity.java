package com.winlator;

import android.Manifest;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.winlator.box86_64.Box86_64Preset;
import com.winlator.container.Container;
import com.winlator.container.ContainerManager;
import com.winlator.core.CompilerInstaller;
import com.winlator.core.GPUInformation;
import com.winlator.core.WineInfo;
import com.winlator.ide.BuildExecutionCoordinator;
import com.winlator.ide.ContainerRuntimeBridge;
import com.winlator.ide.EditorTabManager;
import com.winlator.ide.IdeAutoCompleteCatalog;
import com.winlator.ide.IdeLanguageSupport;
import com.winlator.ide.IdeProject;
import com.winlator.ide.OutputConsoleController;
import com.winlator.ide.ProcessExecutionHandle;
import com.winlator.ide.ProjectBuildManager;
import com.winlator.ide.ProjectDialogHelper;
import com.winlator.ide.ProjectExportManager;
import com.winlator.ide.ProjectImportManager;
import com.winlator.ide.ProjectSettingsController;
import com.winlator.ide.ProjectTreeAdapter;
import com.winlator.xenvironment.ImageFs;
import com.winlator.xenvironment.ImageFsInstaller;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import io.github.rosemoe.sora.event.ContentChangeEvent;
import io.github.rosemoe.sora.event.SelectionChangeEvent;
import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.Cursor;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.EditorSearcher;
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula;

public class EditorActivity extends AppCompatActivity {
    public static final String EXTRA_RUN_COMMAND = "run_command";
    public static final String EXTRA_RUN_MODE = "run_mode";
    public static final String EXTRA_RUN_COMPLETION_FILE = "run_completion_file";
    public static final String EXTRA_RAYLIB_GRAPHICS = "raylib_graphics";
    public static final String RUN_MODE_CLI = "cli";
    public static final String RUN_MODE_BUILD_ONLY = "build-only";

    private static final int STORAGE_PERMISSION_REQUEST_CODE = 10;
    private static final int FOLDER_IMPORT_REQUEST_CODE = 20;
    private static final int ZIP_IMPORT_REQUEST_CODE = 21;
    private static final int ZIP_EXPORT_REQUEST_CODE = 22;
    private static final String EDITOR_DIRECTORY = "WinlatorIDE";
    private static final String WINDOWS_EDITOR_DIRECTORY = "D:\\WinlatorIDE";
    private static final String SESSION_PREFERENCES = "editor_session";
    private static final String PREF_LAST_FILE = "last_file";
    private static final String PREF_PROJECT_PATH = "project_path";
    private static final String PREF_CONTAINER_ID = "container_id";
    private static final String PREF_RUN_MODE = "run_mode";
    private static final String PREF_FONT_SIZE = "font_size";
    private static final String[] SOURCE_EXTENSIONS = {".cpp", ".c", ".bat", ".ps1"};
    private static final Set<String> EDITABLE_EXTENSIONS = Collections.unmodifiableSet(
        new HashSet<>(Arrays.asList(
            ".cpp", ".c", ".cc", ".cxx", ".h", ".hpp", ".hh", ".hxx",
            ".bat", ".cmd", ".ps1", ".txt", ".json", ".md", ".cmake", ".ini", ".vert", ".frag"
        )));

    private final ArrayList<Container> availableContainers = new ArrayList<>();

    private CodeEditor editor;
    private Spinner fileTypeSpinner;
    private Spinner containerSpinner;
    private Spinner runModeSpinner;
    private Button buildButton;
    private Button cleanBuildButton;
    private Button runButton;
    private Button saveButton;
    private TextView pathTextView;
    private TextView projectTitleTextView;
    private TextView drawerProjectNameTextView;
    private TextView systemStatusTextView;
    private TextView compilerStatusTextView;
    private View systemStatusDot;
    private View compilerStatusDot;
    private ProgressBar systemProgressBar;
    private LinearLayout quickSymbolsLayout;
    private LinearLayout fullscreenControls;
    private LinearLayout findReplaceBar;
    private EditText findEditText;
    private EditText replaceEditText;
    private DrawerLayout projectDrawer;
    private RecyclerView projectTreeView;

    private SharedPreferences sessionPreferences;
    private File editorDirectory;
    private File projectRoot;
    private IdeProject activeProject;
    private ProjectImportManager projectImportManager;
    private ProjectExportManager projectExportManager;
    private ProjectBuildManager projectBuildManager;
    private ContainerRuntimeBridge containerRuntimeBridge;
    private ProjectTreeAdapter projectTreeAdapter;
    private BuildExecutionCoordinator executionCoordinator;
    private final BuildExecutionCoordinator.Listener executionListener = this::onExecutionStateChanged;

    private IdeLanguageSupport languageSupport;
    private EditorTabManager tabManager;
    private OutputConsoleController outputController;
    private ProjectSettingsController settingsController;
    private ProjectDialogHelper dialogHelper;
    private final ExecutorService buildPrepExecutor = Executors.newSingleThreadExecutor();

    private boolean awaitingContainerReturn;
    private boolean changingFileType;
    private boolean imageFsInstallRequested;
    private boolean compilerInstallRequested;
    private boolean compilerInstalled;
    private boolean imageFsReady;
    private boolean imageFsInstallInProgress;
    private boolean runAfterImageFsInstall;
    private boolean containerCreationInProgress;
    private boolean pendingBuildOnly;
    private int fontSize;
    private View[] fullscreenHiddenViews;
    private int[] fullscreenPreviousVisibilities;
    private boolean fullscreenEditing;
    private int previousSystemUiVisibility;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_editor);

        bindViews();
        executionCoordinator = BuildExecutionCoordinator.getInstance();
        sessionPreferences = getSharedPreferences(SESSION_PREFERENCES, MODE_PRIVATE);
        fontSize = sessionPreferences.getInt(PREF_FONT_SIZE, 14);
        languageSupport = new IdeLanguageSupport();

        setupControllers();
        setupEditor();
        setupSpinners();
        setupQuickSymbols();
        setupProjectTree();
        setupFindReplace();
        setupActions();

        setSystemStatus(R.string.editor_system_installing, R.color.ide_status_warning);
        setCompilerStatus(R.string.editor_compiler_installing, false);

        imageFsReady = isImageFsReady();
        if (imageFsReady) setSystemStatus(R.string.editor_system_ready, R.color.ide_status_ready);

        if (hasStoragePermission()) initializeExternalStorage();
        else requestStoragePermission();
    }

    private void bindViews() {
        editor = findViewById(R.id.ETSource);
        fileTypeSpinner = findViewById(R.id.SFileType);
        containerSpinner = findViewById(R.id.SContainer);
        runModeSpinner = findViewById(R.id.SRunMode);
        buildButton = findViewById(R.id.BTBuild);
        cleanBuildButton = findViewById(R.id.BTCleanBuild);
        runButton = findViewById(R.id.BTRun);
        saveButton = findViewById(R.id.BTSave);
        pathTextView = findViewById(R.id.TVPath);
        projectTitleTextView = findViewById(R.id.TVProjectTitle);
        drawerProjectNameTextView = findViewById(R.id.TVDrawerProjectName);
        systemStatusTextView = findViewById(R.id.TVSystemStatus);
        compilerStatusTextView = findViewById(R.id.TVCompilerStatus);
        systemStatusDot = findViewById(R.id.VDot);
        compilerStatusDot = findViewById(R.id.VCompilerDot);
        systemProgressBar = findViewById(R.id.PBSystem);
        quickSymbolsLayout = findViewById(R.id.LLQuickSymbols);
        fullscreenControls = findViewById(R.id.LLFullscreenControls);
        findReplaceBar = findViewById(R.id.LLFindReplaceBar);
        findEditText = findViewById(R.id.ETFind);
        replaceEditText = findViewById(R.id.ETReplace);
        projectDrawer = findViewById(R.id.DLProject);
        projectTreeView = findViewById(R.id.RVProjectTree);

        fullscreenHiddenViews = new View[]{
            findViewById(R.id.LLEditorHeader),
            findViewById(R.id.HSVEditorTools),
            findViewById(R.id.LLFileTabBar),
            pathTextView,
            systemProgressBar,
            findViewById(R.id.LLOutputBar),
            findViewById(R.id.LLOutputPanel),
            findViewById(R.id.HSVQuickSymbols)
        };
        fullscreenPreviousVisibilities = new int[fullscreenHiddenViews.length];
    }

    private void setupControllers() {
        outputController = new OutputConsoleController(
            this,
            findViewById(R.id.LLOutputPanel),
            findViewById(R.id.BTOutputToggle),
            findViewById(R.id.SVOutputLog),
            findViewById(R.id.SVProjectSettings),
            findViewById(R.id.TVOutput),
            findViewById(R.id.TVSaveState),
            findViewById(R.id.BTErrorsOnly),
            this::openCompilerError
        );

        tabManager = new EditorTabManager(
            this,
            editor,
            findViewById(R.id.LLFileTabs),
            new EditorTabManager.Listener() {
                @Override
                public void onActiveFileChanged(File activeFile) {
                    changingFileType = true;
                    fileTypeSpinner.setSelection(activeFile == null ? 0 : getFileTypeIndex(activeFile));
                    changingFileType = false;
                    String projectType = activeProject != null
                        ? activeProject.getProjectType() : IdeProject.TYPE_CONSOLE;
                    editor.setEditorLanguage(languageSupport.createLanguageForFile(activeFile, projectType));
                    updateActivePath();
                    if (projectTreeAdapter != null) projectTreeAdapter.setActiveFile(activeFile);
                    updateRunButton();
                    saveSession();
                }

                @Override
                public void onSaveStateChanged(boolean hasActiveFile, boolean dirty) {
                    outputController.updateSaveState(hasActiveFile, dirty);
                }

                @Override
                public boolean isEditableFile(File file) {
                    return EditorActivity.this.isEditableFile(file);
                }
            }
        );

        settingsController = new ProjectSettingsController(
            this,
            findViewById(R.id.SProjectType),
            runModeSpinner,
            findViewById(R.id.ETEntryPoint),
            findViewById(R.id.ETIncludeDirs),
            findViewById(R.id.ETCompilerFlags),
            findViewById(R.id.ETLinkerFlags),
            findViewById(R.id.ETBuildTimeoutSeconds),
            findViewById(R.id.CBCompileAll),
            findViewById(R.id.BTSaveProjectSettings),
            project -> {
                loadProjectSettings();
                File activeFile = tabManager.getActiveFile();
                if (activeFile != null) {
                    editor.setEditorLanguage(
                        languageSupport.createLanguageForFile(activeFile, project.getProjectType()));
                }
            }
        );

        dialogHelper = new ProjectDialogHelper(this, new ProjectDialogHelper.Listener() {
            @Override
            public void onCreateProjectRequested(String name, String projectType, String runMode,
                                                 String linkerFlags, String defaultSource) {
                createProject(name, projectType, runMode, linkerFlags, defaultSource);
            }

            @Override
            public void onActivateProjectRequested(IdeProject project) {
                activateProject(project);
            }

            @Override
            public void onCreateFileRequested(String enteredName, File parentDirectory) {
                createFile(enteredName, parentDirectory);
            }

            @Override
            public void onCreateFolderRequested(String folderName, File parentDirectory) {
                createFolder(folderName, parentDirectory);
            }

            @Override
            public void onOpenFileFromTree(File file) {
                tabManager.openFile(file);
                projectDrawer.closeDrawers();
            }

            @Override
            public void onRenameNodeRequested(File node, String newName) {
                renameNode(node, newName);
            }

            @Override
            public void onDeleteNodeRequested(File node) {
                deleteNode(node);
            }

            @Override
            public void onCancelExecutionRequested() {
                if (executionCoordinator != null) {
                    executionCoordinator.requestCancel();
                    updateRunButton();
                }
            }

            @Override
            public void onReleaseLockRequested() {
                if (executionCoordinator != null) {
                    executionCoordinator.releaseLockSafely("Lock released safely by user");
                    pendingBuildOnly = false;
                    updateRunButton();
                }
            }
        });
    }

    private void setupEditor() {
        editor.setTypefaceText(Typeface.MONOSPACE);
        editor.setTextSize(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, fontSize, getResources().getDisplayMetrics()));
        editor.setTabWidth(4);
        editor.setLineNumberEnabled(true);
        editor.setWordwrap(false);
        editor.setColorScheme(new SchemeDarcula());
        editor.subscribeEvent(ContentChangeEvent.class, (event, unsubscribe) ->
            tabManager.onEditorContentChanged());
        try {
            editor.setColorScheme(languageSupport.ensureInitialized(this));
        }
        catch (Exception e) {
            showSyntaxError(e);
        }
    }

    private void showSyntaxError(Exception error) {
        systemStatusTextView.setText(R.string.editor_system_badge);
        systemStatusTextView.setContentDescription("Syntax highlighting unavailable: " + error.getMessage());
        systemStatusTextView.setTextColor(getColor(R.color.ide_status_error));
        setStatusDotColor(systemStatusDot, R.color.ide_status_error);
    }

    private void setupSpinners() {
        ArrayAdapter<CharSequence> fileTypeAdapter = ArrayAdapter.createFromResource(
            this, R.array.editor_file_types, android.R.layout.simple_spinner_item);
        fileTypeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        fileTypeSpinner.setAdapter(fileTypeAdapter);
        fileTypeSpinner.setPopupBackgroundResource(R.color.ide_bg_elevated);
        fileTypeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!changingFileType && tabManager.getActiveFile() != null) {
                    changeActiveFileType(position);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        ArrayAdapter<CharSequence> runModeAdapter = ArrayAdapter.createFromResource(
            this, R.array.editor_run_modes, android.R.layout.simple_spinner_item);
        runModeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        runModeSpinner.setAdapter(runModeAdapter);
        runModeSpinner.setPopupBackgroundResource(R.color.ide_bg_elevated);
        runModeSpinner.setSelection(sessionPreferences.getInt(PREF_RUN_MODE, 0));
        runModeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                sessionPreferences.edit().putInt(PREF_RUN_MODE, position).apply();
                if (activeProject != null && !settingsController.isLoading() &&
                    !activeProject.getRunMode().equals(position == 0 ? "gui" : "cli")) {
                    activeProject.setRunMode(position == 0 ? "gui" : "cli");
                    saveProjectMetadata();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void setupQuickSymbols() {
        String[] symbols = {"TAB", "#", "<", ">", "{", "}", "(", ")", "[", "]", ";", ":",
            "\"", "&", "*", "/", "=", "UNDO", "REDO"};
        for (String symbol : symbols) {
            Button button = new Button(this);
            button.setText(symbol);
            button.setTextColor(getColor(R.color.ide_text_primary));
            button.setTextSize(12);
            button.setAllCaps(false);
            button.setMinWidth(38);
            button.setMinHeight(36);
            button.setPadding(dp(8), 0, dp(8), 0);
            button.setBackgroundResource(R.drawable.ide_button_background);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            params.setMarginEnd(dp(5));
            quickSymbolsLayout.addView(button, params);
            button.setOnClickListener(view -> insertQuickSymbol(symbol));
        }
    }

    private void setupProjectTree() {
        projectTreeAdapter = new ProjectTreeAdapter(new ProjectTreeAdapter.Listener() {
            @Override
            public void onFileSelected(File file) {
                if (!isEditableFile(file)) {
                    Toast.makeText(EditorActivity.this, R.string.editor_file_read_failed, Toast.LENGTH_SHORT).show();
                    return;
                }
                tabManager.openFile(file);
                projectDrawer.closeDrawers();
            }

            @Override
            public void onNodeOptions(File file, View anchor) {
                dialogHelper.showNodeOptions(file, projectRoot, EDITABLE_EXTENSIONS, anchor);
            }
        });
        projectTreeView.setLayoutManager(new LinearLayoutManager(this));
        projectTreeView.setAdapter(projectTreeAdapter);
    }

    private void setupFindReplace() {
        findEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                String query = s != null ? s.toString() : "";
                if (query.isEmpty()) {
                    editor.getSearcher().stopSearch();
                }
                else {
                    editor.getSearcher().search(query,
                        new EditorSearcher.SearchOptions(EditorSearcher.SearchOptions.TYPE_NORMAL, true));
                }
            }
        });
        findViewById(R.id.BTFindNext).setOnClickListener(v -> {
            if (editor.getSearcher().hasQuery()) editor.getSearcher().gotoNext();
        });
        findViewById(R.id.BTFindPrev).setOnClickListener(v -> {
            if (editor.getSearcher().hasQuery()) editor.getSearcher().gotoPrevious();
        });
        findViewById(R.id.BTReplaceOne).setOnClickListener(v -> {
            if (editor.getSearcher().hasQuery()) {
                editor.getSearcher().replaceCurrentMatch(replaceEditText.getText().toString());
            }
        });
        findViewById(R.id.BTReplaceAll).setOnClickListener(v -> {
            if (editor.getSearcher().hasQuery()) {
                editor.getSearcher().replaceAll(replaceEditText.getText().toString());
            }
        });
        findViewById(R.id.BTCloseFind).setOnClickListener(v -> {
            editor.getSearcher().stopSearch();
            findReplaceBar.setVisibility(View.GONE);
        });
    }

    private void setupActions() {
        findViewById(R.id.BTProject).setOnClickListener(view -> projectDrawer.openDrawer(Gravity.LEFT));
        projectTitleTextView.setOnClickListener(view -> projectDrawer.openDrawer(Gravity.LEFT));
        buildButton.setOnClickListener(view -> runProject(true));
        cleanBuildButton.setOnClickListener(view -> cleanActiveProjectBuild());
        findViewById(R.id.BTSearch).setOnClickListener(view -> toggleFindReplaceBar());
        saveButton.setOnClickListener(view -> {
            if (tabManager.saveActiveFile(true)) ensureBuildScriptSafe();
        });
        findViewById(R.id.BTManage).setOnClickListener(view -> startActivity(new Intent(this, MainActivity.class)));
        findViewById(R.id.BTNewFile).setOnClickListener(view -> {
            File active = tabManager.getActiveFile();
            dialogHelper.showNewFileDialog(active == null ? projectRoot : active.getParentFile());
        });
        findViewById(R.id.BTImportFolder).setOnClickListener(view -> launchFolderImport());
        findViewById(R.id.BTImportZip).setOnClickListener(view -> launchZipImport());
        findViewById(R.id.BTExportZip).setOnClickListener(view -> launchZipExport());
        findViewById(R.id.BTNewProject).setOnClickListener(view -> {
            if (isExecutionLocked()) dialogHelper.showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            else if (projectImportManager == null) showStorageRequiredToast();
            else dialogHelper.showNewProjectDialog();
        });
        findViewById(R.id.BTSwitchProject).setOnClickListener(view -> {
            if (isExecutionLocked()) dialogHelper.showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            else dialogHelper.showProjectSelectionDialog(editorDirectory, activeProject);
        });
        runButton.setOnClickListener(view -> handleRunOrStopClick());
        findViewById(R.id.BTFontDown).setOnClickListener(view -> changeFontSize(-1));
        findViewById(R.id.BTFontUp).setOnClickListener(view -> changeFontSize(1));
        findViewById(R.id.BTFullscreen).setOnClickListener(view -> setFullscreenEditing(true));
        findViewById(R.id.BTFullscreenFontDown).setOnClickListener(view -> changeFontSize(-1));
        findViewById(R.id.BTFullscreenFontUp).setOnClickListener(view -> changeFontSize(1));
        findViewById(R.id.BTExitFullscreen).setOnClickListener(view -> setFullscreenEditing(false));
        findViewById(R.id.BTOutputToggle).setOnClickListener(view -> outputController.togglePanel());
        findViewById(R.id.BTOutputLog).setOnClickListener(view -> outputController.selectOutputTab(0));
        findViewById(R.id.BTOutputPaths).setOnClickListener(view -> outputController.selectOutputTab(1));
        findViewById(R.id.BTOutputSettings).setOnClickListener(view -> outputController.selectOutputTab(2));
        findViewById(R.id.BTSettings).setOnClickListener(view -> outputController.selectOutputTab(2));
        findViewById(R.id.BTErrorsOnly).setOnClickListener(view -> outputController.toggleErrorsOnly());
        findViewById(R.id.BTCopyOutput).setOnClickListener(view -> outputController.copyOutput());
        findViewById(R.id.BTClearOutput).setOnClickListener(view -> outputController.clearOutput());
    }

    private void handleRunOrStopClick() {
        BuildExecutionCoordinator.State state = executionCoordinator != null
            ? executionCoordinator.getState() : BuildExecutionCoordinator.State.IDLE;
        if (state.isActive()) {
            executionCoordinator.requestCancel();
            updateRunButton();
            return;
        }
        if (state == BuildExecutionCoordinator.State.UNKNOWN) {
            dialogHelper.showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        runProject(false);
    }

    private void toggleFindReplaceBar() {
        boolean show = findReplaceBar.getVisibility() != View.VISIBLE;
        findReplaceBar.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) findEditText.requestFocus();
        else editor.getSearcher().stopSearch();
    }

    private void cleanActiveProjectBuild() {
        if (activeProject == null || projectBuildManager == null) return;
        if (isExecutionLocked()) {
            dialogHelper.showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        try {
            boolean ok = projectBuildManager.cleanBuild(activeProject);
            Toast.makeText(this,
                ok ? R.string.editor_clean_build_success : R.string.editor_clean_build_failed,
                Toast.LENGTH_SHORT).show();
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_clean_build_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void setFullscreenEditing(boolean enabled) {
        if (fullscreenEditing == enabled) return;
        fullscreenEditing = enabled;
        View decorView = getWindow().getDecorView();
        if (enabled) {
            previousSystemUiVisibility = decorView.getSystemUiVisibility();
            for (int i = 0; i < fullscreenHiddenViews.length; i++) {
                View view = fullscreenHiddenViews[i];
                fullscreenPreviousVisibilities[i] = view.getVisibility();
                view.setVisibility(View.GONE);
            }
            fullscreenControls.setVisibility(View.VISIBLE);
            projectDrawer.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
            decorView.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            editor.requestFocus();
        }
        else {
            for (int i = 0; i < fullscreenHiddenViews.length; i++) {
                fullscreenHiddenViews[i].setVisibility(fullscreenPreviousVisibilities[i]);
            }
            fullscreenControls.setVisibility(View.GONE);
            projectDrawer.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED);
            decorView.setSystemUiVisibility(previousSystemUiVisibility);
        }
    }

    @Override
    public void onBackPressed() {
        if (fullscreenEditing) {
            setFullscreenEditing(false);
            return;
        }
        if (findReplaceBar.getVisibility() == View.VISIBLE) {
            editor.getSearcher().stopSearch();
            findReplaceBar.setVisibility(View.GONE);
            return;
        }
        super.onBackPressed();
    }

    private void initializeExternalStorage() {
        if (editorDirectory == null) {
            try {
                editorDirectory = getEditorDirectory();
                projectImportManager = new ProjectImportManager(this, editorDirectory);
                projectExportManager = new ProjectExportManager(this);
                projectBuildManager = new ProjectBuildManager(editorDirectory, WINDOWS_EDITOR_DIRECTORY);
                containerRuntimeBridge = new ContainerRuntimeBridge(editorDirectory, WINDOWS_EDITOR_DIRECTORY);
                outputController.setWorkspace(editorDirectory, projectBuildManager);
                projectBuildManager.ensureBuildScript();

                String savedProjectPath = sessionPreferences.getString(PREF_PROJECT_PATH, "");
                projectRoot = savedProjectPath.isEmpty()
                    ? editorDirectory : new File(editorDirectory, savedProjectPath);
                File canonicalEditor = editorDirectory.getCanonicalFile();
                File canonicalProject = projectRoot.getCanonicalFile();
                if (!canonicalProject.equals(canonicalEditor) &&
                    !canonicalProject.getPath().startsWith(canonicalEditor.getPath() + File.separator)) {
                    throw new IOException("The saved project path is outside the Winlator IDE workspace");
                }
                if (!canonicalProject.isDirectory()) {
                    throw new IOException("The saved project directory no longer exists");
                }
                projectRoot = canonicalProject;
                activeProject = IdeProject.loadOrCreate(projectRoot,
                    projectRoot.equals(editorDirectory) ? "Workspace" : projectRoot.getName());
                createDefaultEntryPointIfNeeded();
                loadProjectWorkspace();
                refreshContainers();
            }
            catch (IOException e) {
                Toast.makeText(this, getString(R.string.editor_write_failed) + ": " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
            }
        }
        installCompiler();
        installImageFs();
    }

    private void loadProjectWorkspace() throws IOException {
        tabManager.setProject(projectRoot, activeProject);
        tabManager.loadInitialTabs(
            sessionPreferences,
            sessionPreferences.getString(PREF_LAST_FILE, ""),
            getString(R.string.editor_default_source)
        );
        loadProjectSettings();
        languageSupport.refreshProjectIndexAsync(projectRoot);
    }

    private void createDefaultEntryPointIfNeeded() throws IOException {
        if (activeProject.getEntryPointFile() != null && activeProject.getEntryPointFile().isFile()) return;
        File mainFile = new File(projectRoot, "main.cpp");
        if (!mainFile.isFile()) writeText(mainFile, getString(R.string.editor_default_source));
        activeProject.setEntryPoint(activeProject.relativePathOf(mainFile));
        activeProject.save();
    }

    private void loadProjectSettings() {
        if (activeProject == null) return;
        projectTitleTextView.setText("WINLATOR IDE  /  " + activeProject.getName());
        drawerProjectNameTextView.setText(activeProject.getName());
        if (projectTreeAdapter != null) {
            projectTreeAdapter.setProject(projectRoot, activeProject.getName(), tabManager.getActiveFile());
        }
        settingsController.load(activeProject, projectRoot);
        updateActivePath();
        updateRunButton();
    }

    private boolean isExecutionLocked() {
        return executionCoordinator != null &&
            (executionCoordinator.isOperationActive() || executionCoordinator.isUnknownLockActive());
    }

    private void showStorageRequiredToast() {
        Toast.makeText(this, R.string.editor_storage_permission_required, Toast.LENGTH_LONG).show();
    }

    private void launchFolderImport() {
        if (isExecutionLocked()) {
            dialogHelper.showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        if (projectImportManager == null) {
            showStorageRequiredToast();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, FOLDER_IMPORT_REQUEST_CODE);
    }

    private void launchZipImport() {
        if (isExecutionLocked()) {
            dialogHelper.showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        if (projectImportManager == null) {
            showStorageRequiredToast();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,
            new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, ZIP_IMPORT_REQUEST_CODE);
    }

    private void launchZipExport() {
        if (isExecutionLocked()) {
            dialogHelper.showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        if (activeProject == null || projectExportManager == null) {
            showStorageRequiredToast();
            return;
        }
        if (tabManager.getActiveFile() != null && tabManager.isActiveFileDirty() &&
            !tabManager.saveActiveFile(false)) {
            return;
        }

        String safeName = activeProject.getName().replaceAll("[^A-Za-z0-9._-]", "_");
        if (safeName.isEmpty()) safeName = "WinlatorIDE_Project";

        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE, safeName + ".zip");
        startActivityForResult(intent, ZIP_EXPORT_REQUEST_CODE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == FOLDER_IMPORT_REQUEST_CODE) handleImportUri(uri, true);
        else if (requestCode == ZIP_IMPORT_REQUEST_CODE) handleImportUri(uri, false);
        else if (requestCode == ZIP_EXPORT_REQUEST_CODE) handleZipExportResult(uri);
    }

    private void handleImportUri(Uri uri, boolean folder) {
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            importProject(uri, folder);
        }
        catch (SecurityException | IllegalArgumentException e) {
            Toast.makeText(this, getString(R.string.editor_file_read_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void handleZipExportResult(Uri uri) {
        if (uri == null || activeProject == null || projectExportManager == null) return;
        ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage(getString(R.string.editor_exporting_zip));
        progress.setCancelable(false);
        progress.show();

        IdeProject projectToExport = activeProject;
        new Thread(() -> {
            IOException exportError = null;
            try {
                projectExportManager.exportZip(projectToExport, uri);
            }
            catch (IOException e) {
                exportError = e;
            }
            IOException error = exportError;
            runOnUiThread(() -> {
                progress.dismiss();
                if (error != null) {
                    Toast.makeText(this, getString(R.string.editor_export_zip_failed) + ": " + error.getMessage(),
                        Toast.LENGTH_LONG).show();
                }
                else {
                    projectDrawer.closeDrawers();
                    Toast.makeText(this, R.string.editor_export_zip_success, Toast.LENGTH_SHORT).show();
                }
            });
        }, "WinlatorIDE-project-export").start();
    }

    private void importProject(Uri uri, boolean folder) {
        if (projectImportManager == null) {
            showStorageRequiredToast();
            return;
        }
        ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage(getString(R.string.editor_importing_project));
        progress.setCancelable(false);
        progress.show();
        new Thread(() -> {
            IdeProject importedProject = null;
            IOException importError = null;
            try {
                importedProject = folder
                    ? projectImportManager.importFolder(uri)
                    : projectImportManager.importZip(uri);
            }
            catch (IOException e) {
                importError = e;
            }
            IdeProject result = importedProject;
            IOException error = importError;
            runOnUiThread(() -> {
                progress.dismiss();
                if (error != null) {
                    Toast.makeText(this, getString(R.string.editor_import_failed) + ": " + error.getMessage(),
                        Toast.LENGTH_LONG).show();
                    return;
                }
                activateProject(result);
            });
        }, "WinlatorIDE-project-import").start();
    }

    private void createProject(String name, String projectType, String runMode,
                               String linkerFlags, String defaultSource) {
        ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage(getString(R.string.editor_creating_project));
        progress.setCancelable(false);
        progress.show();
        new Thread(() -> {
            IdeProject project = null;
            IOException creationError = null;
            try {
                project = projectImportManager.createProject(
                    name, projectType, runMode, linkerFlags, defaultSource);
            }
            catch (IOException e) {
                creationError = e;
            }
            IdeProject result = project;
            IOException error = creationError;
            runOnUiThread(() -> {
                progress.dismiss();
                if (error != null) {
                    Toast.makeText(this, getString(R.string.editor_project_create_failed) + ": " + error.getMessage(),
                        Toast.LENGTH_LONG).show();
                    return;
                }
                activateProject(result);
            });
        }, "WinlatorIDE-project-create").start();
    }

    private void activateProject(IdeProject project) {
        if (project == null) return;
        if (isExecutionLocked()) {
            dialogHelper.showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        if (tabManager.getActiveFile() != null && tabManager.isActiveFileDirty() &&
            !tabManager.saveActiveFile(false)) {
            return;
        }
        try {
            tabManager.saveOpenTabsPreference(sessionPreferences);
            activeProject = project;
            projectRoot = project.getRootDirectory().getCanonicalFile();
            String relativeProjectPath = editorDirectory.getCanonicalFile().toURI()
                .relativize(projectRoot.toURI()).getPath();
            sessionPreferences.edit()
                .putString(PREF_PROJECT_PATH, relativeProjectPath)
                .putString(PREF_LAST_FILE, "")
                .apply();
            createDefaultEntryPointIfNeeded();
            loadProjectWorkspace();
            projectDrawer.closeDrawers();
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_file_read_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void createFile(String enteredName, File parentDirectory) {
        String baseName = enteredName.trim();
        if (!baseName.matches("[A-Za-z0-9._-]+") || baseName.equals(".") || baseName.equals("..")) {
            Toast.makeText(this, R.string.editor_invalid_name, Toast.LENGTH_LONG).show();
            return;
        }
        String fileName = hasEditableExtension(baseName)
            ? baseName
            : baseName + SOURCE_EXTENSIONS[fileTypeSpinner.getSelectedItemPosition()];
        File file = new File(parentDirectory, fileName);
        if (file.exists()) {
            tabManager.openFile(file);
            return;
        }
        try {
            if (!file.createNewFile()) throw new IOException("Unable to create file");
            tabManager.openFile(file);
            if (projectTreeAdapter != null) {
                projectTreeAdapter.setProject(projectRoot, activeProject.getName(), tabManager.getActiveFile());
            }
            languageSupport.refreshProjectIndexAsync(projectRoot);
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_write_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void createFolder(String folderName, File parentDirectory) {
        String trimmed = folderName.trim();
        if (!isValidNodeName(trimmed)) {
            Toast.makeText(this, R.string.editor_invalid_name, Toast.LENGTH_LONG).show();
            return;
        }
        File folder = new File(parentDirectory, trimmed);
        if (folder.exists()) {
            Toast.makeText(this, R.string.editor_file_exists, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!folder.mkdirs()) {
            Toast.makeText(this, R.string.editor_folder_create_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        if (projectTreeAdapter != null) {
            projectTreeAdapter.setProject(projectRoot, activeProject.getName(), tabManager.getActiveFile());
        }
        Toast.makeText(this, R.string.editor_folder_created, Toast.LENGTH_SHORT).show();
    }

    private void renameNode(File node, String newName) {
        if (!isValidNodeName(newName)) {
            Toast.makeText(this, R.string.editor_invalid_name, Toast.LENGTH_LONG).show();
            return;
        }
        File target = new File(node.getParentFile(), newName);
        if (target.exists()) {
            Toast.makeText(this, R.string.editor_file_exists, Toast.LENGTH_LONG).show();
            return;
        }
        try {
            File activeFile = tabManager.getActiveFile();
            if (activeFile != null && isDescendantOrSame(node, activeFile) &&
                tabManager.isActiveFileDirty() && !tabManager.saveActiveFile(false)) {
                return;
            }
            String oldEntryPoint = activeProject.getEntryPoint();
            String oldRelativePath = projectRoot.toURI().relativize(node.toURI()).getPath();
            if (!node.renameTo(target)) throw new IOException("Unable to rename the selected project item");

            tabManager.handleRenamedNode(node, target);
            if (oldEntryPoint.equals(oldRelativePath) || oldEntryPoint.startsWith(oldRelativePath + "/")) {
                String newEntryPoint = projectRoot.toURI().relativize(target.toURI()).getPath();
                if (oldEntryPoint.length() > oldRelativePath.length()) {
                    newEntryPoint += oldEntryPoint.substring(oldRelativePath.length());
                }
                activeProject.setEntryPoint(newEntryPoint);
            }
            activeProject.save();
            loadProjectSettings();
            languageSupport.refreshProjectIndexAsync(projectRoot);
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_file_rename_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void deleteNode(File node) {
        try {
            File activeFile = tabManager.getActiveFile();
            if (activeFile != null && isDescendantOrSame(node, activeFile) &&
                tabManager.isActiveFileDirty() && !tabManager.saveActiveFile(false)) {
                return;
            }
            if (!deleteRecursively(node)) throw new IOException("Unable to delete the selected project item");
            tabManager.handleDeletedNode(node);
            if (activeProject.getEntryPointFile() == null || !activeProject.getEntryPointFile().isFile()) {
                activeProject.setEntryPoint("");
            }
            activeProject.save();
            createDefaultEntryPointIfNeeded();
            loadProjectSettings();
            languageSupport.refreshProjectIndexAsync(projectRoot);
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_file_read_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void changeActiveFileType(int type) {
        File activeFile = tabManager.getActiveFile();
        if (activeFile == null) return;
        String extension = SOURCE_EXTENSIONS[type];
        if (extension.equals(getExtension(activeFile))) return;
        if (!tabManager.saveActiveFile(false)) {
            restoreActiveFileType();
            return;
        }

        String fileName = activeFile.getName();
        int dot = fileName.lastIndexOf('.');
        String baseName = dot > 0 ? fileName.substring(0, dot) : fileName;
        File target = new File(activeFile.getParentFile(), baseName + extension);
        if (target.exists()) {
            Toast.makeText(this, R.string.editor_file_exists, Toast.LENGTH_LONG).show();
            restoreActiveFileType();
            return;
        }
        if (!activeFile.renameTo(target)) {
            Toast.makeText(this, R.string.editor_file_rename_failed, Toast.LENGTH_LONG).show();
            restoreActiveFileType();
            return;
        }

        String oldEntryPoint = activeProject.getEntryPoint();
        String oldRelativePath = projectRoot.toURI().relativize(activeFile.toURI()).getPath();
        tabManager.replaceActiveFileReference(activeFile, target);
        if (oldEntryPoint.equals(oldRelativePath)) {
            activeProject.setEntryPoint(projectRoot.toURI().relativize(target.toURI()).getPath());
            saveProjectMetadata();
        }
        editor.setEditorLanguage(languageSupport.createLanguageForFile(target, activeProject.getProjectType()));
        updateActivePath();
        if (projectTreeAdapter != null) projectTreeAdapter.setProject(projectRoot, activeProject.getName(), target);
        saveSession();
    }

    private void restoreActiveFileType() {
        changingFileType = true;
        File activeFile = tabManager.getActiveFile();
        fileTypeSpinner.setSelection(activeFile == null ? 0 : getFileTypeIndex(activeFile));
        changingFileType = false;
    }

    private void installCompiler() {
        if (compilerInstallRequested) return;
        compilerInstallRequested = true;
        setCompilerStatus(R.string.editor_compiler_installing, false);
        CompilerInstaller.installIfNeeded(this, new CompilerInstaller.InstallCallback() {
            @Override
            public void onProgress(String currentFile) {
                compilerStatusTextView.setContentDescription(
                    getString(R.string.compiler_install_progress, currentFile));
            }

            @Override
            public void onComplete(File compilerExecutable) {
                compilerInstalled = CompilerInstaller.isInstalled(EditorActivity.this);
                setCompilerStatus(compilerInstalled ? R.string.editor_compiler_ready : R.string.compiler_install_failed,
                    compilerInstalled);
                updateRunButton();
            }

            @Override
            public void onError(Exception error) {
                compilerInstalled = false;
                setCompilerStatus(R.string.compiler_install_failed, false);
                Toast.makeText(EditorActivity.this,
                    getString(R.string.compiler_install_failed) + ": " + error.getMessage(), Toast.LENGTH_LONG).show();
                updateRunButton();
            }
        });
    }

    private void installImageFs() {
        if (imageFsInstallRequested || imageFsReady) return;
        imageFsInstallRequested = true;
        imageFsInstallInProgress = true;
        systemProgressBar.setVisibility(View.VISIBLE);
        systemProgressBar.setIndeterminate(false);
        systemProgressBar.setProgress(0);
        setSystemStatus(R.string.editor_system_installing, R.color.ide_status_warning);
        ImageFsInstaller.installIfNeeded(this, new ImageFsInstaller.InstallCallback() {
            @Override
            public void onProgress(int progress) {
                systemProgressBar.setProgress(progress);
            }

            @Override
            public void onComplete(boolean success) {
                imageFsInstallInProgress = false;
                imageFsReady = success && isImageFsReady();
                systemProgressBar.setVisibility(View.GONE);
                if (imageFsReady) {
                    setSystemStatus(R.string.editor_system_ready, R.color.ide_status_ready);
                    if (runAfterImageFsInstall) {
                        runAfterImageFsInstall = false;
                        runProject(pendingBuildOnly);
                    }
                }
                else {
                    setSystemStatus(R.string.editor_system_install_failed, R.color.ide_status_error);
                    runAfterImageFsInstall = false;
                    pendingBuildOnly = false;
                }
            }
        });
    }

    private void setSystemStatus(int textResource, int colorResource) {
        systemStatusTextView.setText(R.string.editor_system_badge);
        systemStatusTextView.setContentDescription(getString(textResource));
        systemStatusTextView.setTextColor(getColor(
            textResource == R.string.editor_system_install_failed
                ? R.color.ide_status_error : R.color.ide_text_secondary));
        setStatusDotColor(systemStatusDot, colorResource);
        systemProgressBar.setVisibility(textResource == R.string.editor_system_installing && imageFsInstallInProgress
            ? View.VISIBLE : View.GONE);
    }

    private void setCompilerStatus(int textResource, boolean ready) {
        compilerStatusTextView.setText(R.string.editor_compiler_badge);
        compilerStatusTextView.setContentDescription(getString(textResource));
        int colorResource = ready ? R.color.ide_status_ready
            : textResource == R.string.compiler_install_failed
                ? R.color.ide_status_error : R.color.ide_status_warning;
        compilerStatusTextView.setTextColor(getColor(
            ready || textResource == R.string.compiler_install_failed
                ? colorResource : R.color.ide_text_secondary));
        setStatusDotColor(compilerStatusDot, colorResource);
    }

    private void setStatusDotColor(View dot, int colorResource) {
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(getColor(colorResource));
        dot.setBackground(background);
    }

    private boolean isImageFsReady() {
        ImageFs imageFs = ImageFs.find(this);
        return imageFs.isValid() && imageFs.getVersion() >= ImageFsInstaller.LATEST_VERSION;
    }

    private boolean hasStoragePermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestStoragePermission() {
        ActivityCompat.requestPermissions(this,
            new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE},
            STORAGE_PERMISSION_REQUEST_CODE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == STORAGE_PERMISSION_REQUEST_CODE) {
            if (hasStoragePermission()) initializeExternalStorage();
            else showStorageRequiredToast();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (executionCoordinator != null) {
            executionCoordinator.addListener(executionListener);
            updateRunButton();
        }
    }

    @Override
    protected void onStop() {
        if (executionCoordinator != null) {
            executionCoordinator.removeListener(executionListener);
        }
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (executionCoordinator != null && awaitingContainerReturn) {
            awaitingContainerReturn = false;
            executionCoordinator.onHostActivityResumed();
        }
        if (editorDirectory != null) {
            updateActivePath();
            outputController.refreshBuildOutputOnResume(executionCoordinator, pendingBuildOnly);
            if (executionCoordinator == null || !executionCoordinator.isOperationActive()) {
                pendingBuildOnly = false;
            }
        }
        updateRunButton();
    }

    @Override
    protected void onPause() {
        if (tabManager.getActiveFile() != null && tabManager.isActiveFileDirty()) {
            tabManager.saveActiveFile(false);
        }
        saveSession();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        buildPrepExecutor.shutdownNow();
        super.onDestroy();
    }

    private void refreshContainers() {
        ContainerManager manager = new ContainerManager(this);
        List<Container> containers = manager.getContainers();
        availableContainers.clear();
        availableContainers.addAll(containers);

        ArrayList<String> labels = new ArrayList<>();
        if (availableContainers.isEmpty()) labels.add(getString(R.string.editor_default_container_hint));
        else {
            for (Container container : availableContainers) {
                String name = container.getName();
                labels.add(name == null || name.trim().isEmpty()
                    ? "Container " + container.id : name + "  (#" + container.id + ")");
            }
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        containerSpinner.setAdapter(adapter);
        containerSpinner.setEnabled(!availableContainers.isEmpty());
        containerSpinner.setPopupBackgroundResource(R.color.ide_bg_elevated);

        int preferredId = sessionPreferences.getInt(PREF_CONTAINER_ID, -1);
        int selectedPosition = 0;
        for (int i = 0; i < availableContainers.size(); i++) {
            if (availableContainers.get(i).id == preferredId) selectedPosition = i;
        }
        if (!availableContainers.isEmpty()) containerSpinner.setSelection(selectedPosition);
        containerSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < availableContainers.size()) {
                    sessionPreferences.edit().putInt(PREF_CONTAINER_ID, availableContainers.get(position).id).apply();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private Container getSelectedContainer() {
        int position = containerSpinner.getSelectedItemPosition();
        return position >= 0 && position < availableContainers.size() ? availableContainers.get(position) : null;
    }

    private void runProject(boolean buildOnly) {
        if (containerCreationInProgress) return;
        if (isExecutionLocked()) {
            dialogHelper.showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        File activeFile = tabManager.getActiveFile();
        if (activeFile == null || projectBuildManager == null || activeProject == null) return;
        if (!tabManager.saveAllDirtyFiles()) return;
        IdeAutoCompleteCatalog.invalidateProjectCache(projectRoot);

        pendingBuildOnly = buildOnly;
        boolean scriptFile = getExtension(activeFile).equals(".bat") ||
            getExtension(activeFile).equals(".ps1");
        boolean nativeBuild = buildOnly || !scriptFile;
        if (nativeBuild && (!compilerInstalled || !CompilerInstaller.isInstalled(this))) {
            pendingBuildOnly = false;
            Toast.makeText(this, R.string.compiler_not_ready, Toast.LENGTH_LONG).show();
            return;
        }
        if (nativeBuild && (activeProject.getEntryPointFile() == null ||
            !activeProject.getEntryPointFile().isFile())) {
            pendingBuildOnly = false;
            Toast.makeText(this, R.string.editor_project_entry_missing, Toast.LENGTH_LONG).show();
            return;
        }

        if (!isImageFsReady()) {
            imageFsReady = false;
            runAfterImageFsInstall = true;
            if (!imageFsInstallInProgress) installImageFs();
            setSystemStatus(R.string.editor_system_installing, R.color.ide_status_warning);
            outputController.showWaitingForSystem();
            return;
        }

        Container container = getSelectedContainer();
        if (container == null) {
            createDefaultContainer();
            return;
        }
        launchInContainer(container, nativeBuild, scriptFile, buildOnly);
    }

    private void createDefaultContainer() {
        containerCreationInProgress = true;
        updateRunButton();
        setSystemStatus(R.string.editor_creating_container, R.color.ide_status_warning);
        JSONObject data = new JSONObject();
        try {
            data.put("name", "WinlatorIDE_Default");
            data.put("wineVersion", WineInfo.MAIN_WINE_VERSION.identifier());
            data.put("box64Preset", Box86_64Preset.COMPATIBILITY);
            data.put("graphicsDriver", GPUInformation.getDefaultGraphicsDriver(this));
        }
        catch (JSONException e) {
            containerCreationInProgress = false;
            pendingBuildOnly = false;
            setSystemStatus(R.string.editor_container_creation_failed, R.color.ide_status_error);
            Toast.makeText(this, getString(R.string.editor_container_creation_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
            updateRunButton();
            return;
        }
        new ContainerManager(this).createContainerAsync(data, container -> {
            containerCreationInProgress = false;
            if (container == null) {
                pendingBuildOnly = false;
                setSystemStatus(R.string.editor_container_creation_failed, R.color.ide_status_error);
                Toast.makeText(this, R.string.editor_container_creation_failed, Toast.LENGTH_LONG).show();
                updateRunButton();
                return;
            }
            sessionPreferences.edit().putInt(PREF_CONTAINER_ID, container.id).apply();
            refreshContainers();
            for (int i = 0; i < availableContainers.size(); i++) {
                if (availableContainers.get(i).id == container.id) containerSpinner.setSelection(i);
            }
            setSystemStatus(R.string.editor_system_ready, R.color.ide_status_ready);
            updateRunButton();
            File activeFile = tabManager.getActiveFile();
            boolean scriptFile = activeFile != null && (getExtension(activeFile).equals(".bat") ||
                getExtension(activeFile).equals(".ps1"));
            boolean buildOnly = pendingBuildOnly;
            launchInContainer(container, buildOnly || !scriptFile, scriptFile, buildOnly);
        });
    }

    private void launchInContainer(Container container, boolean nativeBuild, boolean scriptFile,
                                   boolean buildOnly) {
        File activeFile = tabManager.getActiveFile();
        if (activeFile == null || projectBuildManager == null || activeProject == null) {
            pendingBuildOnly = false;
            return;
        }
        if (!nativeBuild && !scriptFile) {
            pendingBuildOnly = false;
            Toast.makeText(this, R.string.editor_project_entry_missing, Toast.LENGTH_LONG).show();
            return;
        }

        boolean graphicalMode = runModeSpinner.getSelectedItemPosition() != 1;
        String runMode = buildOnly ? RUN_MODE_BUILD_ONLY : (graphicalMode ? "gui" : RUN_MODE_CLI);

        BuildExecutionCoordinator coordinator = executionCoordinator != null
            ? executionCoordinator : BuildExecutionCoordinator.getInstance();
        long buildTimeoutMs = activeProject.getBuildTimeoutMs();
        int timeoutSeconds = activeProject.getBuildTimeoutSeconds();
        BuildExecutionCoordinator.AcquisitionResult acquisition =
            coordinator.beginPreparing(container.id, buildOnly, nativeBuild, runMode, buildTimeoutMs);
        if (!acquisition.isAcquired()) {
            pendingBuildOnly = false;
            dialogHelper.showExecutionRecoveryDialog(acquisition.getSnapshot());
            return;
        }

        String sessionId = acquisition.getSnapshot().getSessionId();
        final IdeProject projectSnapshot = activeProject;
        final File projectRootSnapshot = projectRoot;
        buildPrepExecutor.execute(() -> {
            ProjectBuildManager.BuildPreparationResult preparation;
            try {
                if (!projectBuildManager.getExecutionArtifacts().clearAll()) {
                    runOnUiThread(() -> {
                        coordinator.markPreparationFailed(sessionId,
                            getString(R.string.editor_build_artifacts_clear_failed));
                        Toast.makeText(this, R.string.editor_build_artifacts_clear_failed, Toast.LENGTH_LONG).show();
                        pendingBuildOnly = false;
                    });
                    return;
                }
                projectBuildManager.ensureBuildScript();
                preparation = nativeBuild
                    ? projectBuildManager.prepareExecution(projectSnapshot, activeFile, runMode)
                    : projectBuildManager.prepareCommandExecution(projectSnapshot, activeFile, runMode);
                if (nativeBuild && graphicalMode && !buildOnly) {
                    if (containerRuntimeBridge == null) {
                        containerRuntimeBridge = new ContainerRuntimeBridge(editorDirectory, WINDOWS_EDITOR_DIRECTORY);
                    }
                    containerRuntimeBridge.writeGraphicsDiagnostics(container, projectSnapshot, projectRootSnapshot);
                }
            }
            catch (IOException e) {
                runOnUiThread(() -> {
                    coordinator.markPreparationFailed(sessionId, e.getMessage());
                    pendingBuildOnly = false;
                    Toast.makeText(this, getString(R.string.editor_write_failed) + ": " + e.getMessage(),
                        Toast.LENGTH_LONG).show();
                });
                return;
            }

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (nativeBuild) {
                    outputController.showBuildPreparationSummary(
                        preparation.getCompiledUnitCount(),
                        preparation.getSkippedUnitCount(),
                        timeoutSeconds,
                        preparation.isRunningExistingBuild(),
                        preparation.isExecutableOutdated());
                }
                ProcessExecutionHandle handle = coordinator.markContainerLaunching(sessionId, preparation);
                if (handle == null) {
                    coordinator.markPreparationFailed(sessionId, "Unable to create execution handle");
                    pendingBuildOnly = false;
                    return;
                }

                awaitingContainerReturn = true;
                try {
                    if (containerRuntimeBridge == null) {
                        containerRuntimeBridge = new ContainerRuntimeBridge(editorDirectory, WINDOWS_EDITOR_DIRECTORY);
                    }
                    containerRuntimeBridge.launchContainerSession(
                        this, container, projectSnapshot, preparation, nativeBuild, graphicalMode, buildOnly);
                }
                catch (RuntimeException e) {
                    awaitingContainerReturn = false;
                    coordinator.markPreparationFailed(sessionId, e.getMessage());
                    pendingBuildOnly = false;
                    Toast.makeText(this, getString(R.string.editor_write_failed) + ": " + e.getMessage(),
                        Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void onExecutionStateChanged(BuildExecutionCoordinator.ExecutionSnapshot snapshot) {
        if (isFinishing() || isDestroyed()) return;
        updateRunButton();
        if (snapshot.getState() == BuildExecutionCoordinator.State.UNKNOWN ||
            snapshot.getState() == BuildExecutionCoordinator.State.CANCEL_REQUESTED) {
            pendingBuildOnly = false;
            outputController.showExecutionStatus(snapshot);
        }
        else if (snapshot.getState().isTerminal()) {
            if (editorDirectory != null) {
                outputController.refreshBuildOutputOnResume(executionCoordinator, pendingBuildOnly);
            }
            if (projectTreeAdapter != null) {
                projectTreeAdapter.setActiveFile(tabManager.getActiveFile());
            }
            pendingBuildOnly = false;
        }
    }

    private void updateRunButton() {
        BuildExecutionCoordinator.State state = executionCoordinator != null
            ? executionCoordinator.getState() : BuildExecutionCoordinator.State.IDLE;
        boolean busy = state.isActive();
        boolean unknownLock = state == BuildExecutionCoordinator.State.UNKNOWN;
        boolean hasFile = tabManager != null && tabManager.getActiveFile() != null;
        if (buildButton != null) {
            buildButton.setEnabled(!containerCreationInProgress && hasFile && !busy && !unknownLock);
        }
        if (cleanBuildButton != null) {
            cleanBuildButton.setEnabled(!containerCreationInProgress && activeProject != null && !busy && !unknownLock);
        }
        if (runButton != null) {
            runButton.setEnabled(!containerCreationInProgress && (hasFile || busy || unknownLock));
            if (busy) runButton.setText(R.string.editor_toolbar_stop);
            else if (unknownLock) runButton.setText(R.string.editor_toolbar_unlock);
            else runButton.setText(R.string.editor_toolbar_run);
        }
    }

    private void openCompilerError(String path, int line, int column) {
        try {
            String normalizedPath = path.replace('\\', '/');
            String workspacePrefix = "D:/WinlatorIDE/";
            File file = normalizedPath.startsWith(workspacePrefix)
                ? new File(editorDirectory, normalizedPath.substring(workspacePrefix.length()))
                : new File(projectRoot, normalizedPath);
            file = file.getCanonicalFile();
            if (!file.isFile() || !isWithinProject(file) || !isEditableFile(file)) {
                Toast.makeText(this, R.string.editor_error_file_not_found, Toast.LENGTH_LONG).show();
                return;
            }
            tabManager.openFile(file);
            moveCursorTo(line, column);
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_file_read_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void moveCursorTo(int requestedLine, int requestedColumn) {
        String content = editor.getText().toString();
        int line = 0;
        int offset = 0;
        while (line < requestedLine - 1 && offset < content.length()) {
            int newline = content.indexOf('\n', offset);
            if (newline < 0) break;
            offset = newline + 1;
            line++;
        }
        int lineEnd = content.indexOf('\n', offset);
        if (lineEnd < 0) lineEnd = content.length();
        offset += Math.min(Math.max(0, requestedColumn - 1), lineEnd - offset);
        CharPosition position = editor.getText().getIndexer().getCharPosition(offset);
        editor.setSelectionRegion(position.getLine(), position.getColumn(),
            position.getLine(), position.getColumn(), true, SelectionChangeEvent.CAUSE_TEXT_MODIFICATION);
        editor.requestFocus();
    }

    private void insertQuickSymbol(String symbol) {
        if (symbol.equals("UNDO")) {
            editor.undo();
            return;
        }
        if (symbol.equals("REDO")) {
            editor.redo();
            return;
        }
        String insertion = symbol.equals("TAB") ? "    " : symbol;
        String closing = symbol.equals("{") ? "}"
            : symbol.equals("(") ? ")"
            : symbol.equals("[") ? "]"
            : symbol.equals("\"") ? "\"" : null;

        Cursor cursor = editor.getCursor();
        int start = Math.min(cursor.getLeft(), cursor.getRight());
        int end = Math.max(cursor.getLeft(), cursor.getRight());
        String selection = editor.getText().subSequence(start, end).toString();
        boolean wrapSelection = end > start && closing != null;
        if (wrapSelection) insertion = insertion + selection + closing;
        else if (end == start && closing != null) insertion += closing;

        editor.getText().replace(start, end, insertion);
        if (wrapSelection) {
            CharPosition selStart = editor.getText().getIndexer().getCharPosition(start + symbol.length());
            CharPosition selEnd = editor.getText().getIndexer().getCharPosition(start + symbol.length() + selection.length());
            editor.setSelectionRegion(selStart.getLine(), selStart.getColumn(),
                selEnd.getLine(), selEnd.getColumn(), true, SelectionChangeEvent.CAUSE_TEXT_MODIFICATION);
        }
        else {
            int cursorOffset = start + (end == start && closing != null ? symbol.length() : insertion.length());
            CharPosition position = editor.getText().getIndexer().getCharPosition(cursorOffset);
            editor.setSelectionRegion(position.getLine(), position.getColumn(),
                position.getLine(), position.getColumn(), true, SelectionChangeEvent.CAUSE_TEXT_MODIFICATION);
        }
        editor.requestFocus();
    }

    private void changeFontSize(int increment) {
        fontSize = Math.max(10, Math.min(24, fontSize + increment));
        editor.setTextSize(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, fontSize, getResources().getDisplayMetrics()));
        sessionPreferences.edit().putInt(PREF_FONT_SIZE, fontSize).apply();
    }

    private void updateActivePath() {
        File activeFile = tabManager != null ? tabManager.getActiveFile() : null;
        if (activeFile == null || projectRoot == null) {
            pathTextView.setText(getString(R.string.editor_no_file_open));
            pathTextView.setContentDescription(getString(R.string.editor_no_file_open));
            return;
        }
        String relativePath = projectRoot.toURI().relativize(activeFile.toURI()).getPath();
        String winePath = getWindowsProjectDirectory() + "\\" + relativePath.replace('/', '\\');
        pathTextView.setText(winePath);
        pathTextView.setContentDescription("Wine path: " + winePath + ". Android path: " + activeFile.getAbsolutePath());
    }

    private String getWindowsProjectDirectory() {
        if (projectRoot == null || editorDirectory == null) return WINDOWS_EDITOR_DIRECTORY;
        String relativePath = editorDirectory.toURI().relativize(projectRoot.toURI()).getPath();
        return relativePath.isEmpty() ? WINDOWS_EDITOR_DIRECTORY
            : WINDOWS_EDITOR_DIRECTORY + "\\" + relativePath.replace('/', '\\');
    }

    private void saveSession() {
        if (sessionPreferences == null) return;
        File activeFile = tabManager != null ? tabManager.getActiveFile() : null;
        String lastFilePath = activeFile == null || projectRoot == null ? ""
            : projectRoot.toURI().relativize(activeFile.toURI()).getPath();
        String projectPath = projectRoot == null || editorDirectory == null ? ""
            : editorDirectory.toURI().relativize(projectRoot.toURI()).getPath();
        SharedPreferences.Editor preferencesEditor = sessionPreferences.edit()
            .putInt(PREF_FONT_SIZE, fontSize)
            .putInt(PREF_RUN_MODE, runModeSpinner == null ? 0 : runModeSpinner.getSelectedItemPosition())
            .putString(PREF_LAST_FILE, lastFilePath)
            .putString(PREF_PROJECT_PATH, projectPath);
        Container container = containerSpinner == null ? null : getSelectedContainer();
        if (container != null) preferencesEditor.putInt(PREF_CONTAINER_ID, container.id);
        preferencesEditor.apply();
        if (tabManager != null) tabManager.saveOpenTabsPreference(sessionPreferences);
    }

    private void saveProjectMetadata() {
        if (activeProject == null) return;
        try {
            activeProject.save();
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_save_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void ensureBuildScriptSafe() {
        if (projectBuildManager == null) return;
        try {
            projectBuildManager.ensureBuildScript();
        }
        catch (IOException ignored) {}
    }

    private File getEditorDirectory() throws IOException {
        File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File directory = new File(downloadsDir, EDITOR_DIRECTORY);
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Unable to create project directory");
        return directory;
    }

    private boolean isEditableFile(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (name.equals("project.json")) return false;
        return EDITABLE_EXTENSIONS.contains(getExtension(file));
    }

    private boolean hasEditableExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot <= 0) return false;
        return EDITABLE_EXTENSIONS.contains(fileName.substring(dot).toLowerCase(Locale.ROOT));
    }

    private int getFileTypeIndex(File file) {
        String extension = getExtension(file);
        for (int i = 0; i < SOURCE_EXTENSIONS.length; i++) {
            if (SOURCE_EXTENSIONS[i].equals(extension)) return i;
        }
        return 0;
    }

    private String getExtension(File file) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot).toLowerCase(Locale.ROOT) : "";
    }

    private boolean isWithinProject(File file) throws IOException {
        String rootPath = projectRoot.getCanonicalPath();
        String filePath = file.getCanonicalPath();
        return filePath.equals(rootPath) || filePath.startsWith(rootPath + File.separator);
    }

    private boolean isValidNodeName(String name) {
        return name != null && !name.trim().isEmpty() && !name.equals(".") && !name.equals("..") &&
            !name.matches(".*[\\\\/:*?\"<>|%].*");
    }

    private boolean isDescendantOrSame(File parent, File child) throws IOException {
        String parentPath = parent.getCanonicalPath();
        String childPath = child.getCanonicalPath();
        return childPath.equals(parentPath) || childPath.startsWith(parentPath + File.separator);
    }

    private boolean deleteRecursively(File node) {
        if (node.isDirectory()) {
            File[] children = node.listFiles();
            if (children == null) return false;
            for (File child : children) if (!deleteRecursively(child)) return false;
        }
        return node.delete();
    }

    private void writeText(File file, String text) throws IOException {
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            writer.write(text);
        }
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }
}
