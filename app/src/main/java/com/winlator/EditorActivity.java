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
import android.text.InputType;
import android.text.SpannableString;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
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
import com.winlator.ide.IdeProject;
import com.winlator.ide.ProcessExecutionHandle;
import com.winlator.ide.ProjectBuildManager;
import com.winlator.ide.ProjectImportManager;
import com.winlator.ide.ProjectExportManager;
import com.winlator.ide.ProjectTreeAdapter;
import com.winlator.xenvironment.ImageFs;
import com.winlator.xenvironment.ImageFsInstaller;

import org.eclipse.tm4e.core.registry.IThemeSource;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.rosemoe.sora.event.ContentChangeEvent;
import io.github.rosemoe.sora.event.SelectionChangeEvent;
import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel;
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver;
import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.Cursor;
import io.github.rosemoe.sora.widget.CodeEditor;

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
            ".cpp", ".c", ".cc", ".cxx", ".h", ".hpp", ".hh",
            ".bat", ".ps1", ".txt", ".json", ".md", ".cmake", ".ini", ".vert", ".frag"
        )));
    private static final String[] PROJECT_TYPES = {"Console", "Raylib", "Win32 GUI"};
    private static final Pattern COMPILER_ERROR_PATTERN =
        Pattern.compile("(?m)^(.+?):(\\d+):(\\d+):\\s*(?:fatal\\s+)?error:");
    private static boolean textMateInitialized;

    private final ArrayList<File> openFiles = new ArrayList<>();
    private final ArrayList<Container> availableContainers = new ArrayList<>();

    private CodeEditor editor;
    private Spinner fileTypeSpinner;
    private Spinner containerSpinner;
    private Spinner runModeSpinner;
    private Button buildButton;
    private Button runButton;
    private Button saveButton;
    private Button outputToggleButton;
    private TextView pathTextView;
    private TextView projectTitleTextView;
    private TextView drawerProjectNameTextView;
    private TextView systemStatusTextView;
    private TextView compilerStatusTextView;
    private TextView saveStateTextView;
    private TextView outputTextView;
    private View systemStatusDot;
    private View compilerStatusDot;
    private ProgressBar systemProgressBar;
    private LinearLayout fileTabsLayout;
    private LinearLayout quickSymbolsLayout;
    private LinearLayout outputPanel;
    private LinearLayout fullscreenControls;
    private DrawerLayout projectDrawer;
    private RecyclerView projectTreeView;
    private ScrollView outputLogScrollView;
    private ScrollView projectSettingsScrollView;
    private Spinner projectTypeSpinner;
    private EditText entryPointEditText;
    private EditText includeDirsEditText;
    private EditText compilerFlagsEditText;
    private EditText linkerFlagsEditText;
    private CheckBox compileAllCheckBox;
    private SharedPreferences sessionPreferences;
    private File editorDirectory;
    private File projectRoot;
    private File activeFile;
    private IdeProject activeProject;
    private ProjectImportManager projectImportManager;
    private ProjectExportManager projectExportManager;
    private ProjectBuildManager projectBuildManager;
    private ContainerRuntimeBridge containerRuntimeBridge;
    private ProjectTreeAdapter projectTreeAdapter;
    private BuildExecutionCoordinator executionCoordinator;
    private final BuildExecutionCoordinator.Listener executionListener = this::onExecutionStateChanged;
    private boolean awaitingContainerReturn;
    private boolean dirty;
    private boolean loadingEditorContent;
    private boolean changingFileType;
    private boolean imageFsInstallRequested;
    private boolean compilerInstallRequested;
    private boolean compilerInstalled;
    private boolean imageFsReady;
    private boolean imageFsInstallInProgress;
    private boolean runAfterImageFsInstall;
    private boolean containerCreationInProgress;
    private boolean pendingBuildOnly;
    private boolean loadingProjectSettings;
    private int outputTab;
    private int fontSize;
    private View[] fullscreenHiddenViews;
    private int[] fullscreenPreviousVisibilities;
    private boolean fullscreenEditing;
    private int previousSystemUiVisibility;
    private TextMateColorScheme textMateColorScheme;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_editor);

        bindViews();
        executionCoordinator = BuildExecutionCoordinator.getInstance();
        sessionPreferences = getSharedPreferences(SESSION_PREFERENCES, MODE_PRIVATE);
        fontSize = sessionPreferences.getInt(PREF_FONT_SIZE, 14);
        setupEditor();
        setupSpinners();
        setupProjectSettings();
        setupQuickSymbols();
        setupProjectTree();
        setupActions();
        setSystemStatus(R.string.editor_system_installing, R.color.ide_status_warning);
        setCompilerStatus(R.string.editor_compiler_installing, false);

        imageFsReady = isImageFsReady();
        if (imageFsReady) setSystemStatus(R.string.editor_system_ready, R.color.ide_status_ready);

        if (hasStoragePermission()) initializeExternalStorage();
        else requestStoragePermission();
    }

    private boolean hasExecutionErrors() throws IOException {
        if (projectBuildManager != null) {
            return projectBuildManager.getExecutionArtifacts().readMarkers().hasExecutionErrorDetected();
        }
        File exitCodeFile = new File(editorDirectory, "run_exit_code.txt");
        if (exitCodeFile.isFile() && !"0".equals(readText(exitCodeFile).trim())) return true;

        File runLog = new File(editorDirectory, "run_log.txt");
        if (!runLog.isFile()) return false;
        String output = readText(runLog).toLowerCase(Locale.ROOT);
        return output.contains("glfw: error:") || output.contains("failed to initialize window") ||
            output.contains("wgl: failed to set pixel format") || output.contains("invalid window handle");
    }

    private void bindViews() {
        editor = findViewById(R.id.ETSource);
        fileTypeSpinner = findViewById(R.id.SFileType);
        containerSpinner = findViewById(R.id.SContainer);
        runModeSpinner = findViewById(R.id.SRunMode);
        buildButton = findViewById(R.id.BTBuild);
        runButton = findViewById(R.id.BTRun);
        saveButton = findViewById(R.id.BTSave);
        outputToggleButton = findViewById(R.id.BTOutputToggle);
        pathTextView = findViewById(R.id.TVPath);
        projectTitleTextView = findViewById(R.id.TVProjectTitle);
        drawerProjectNameTextView = findViewById(R.id.TVDrawerProjectName);
        systemStatusTextView = findViewById(R.id.TVSystemStatus);
        compilerStatusTextView = findViewById(R.id.TVCompilerStatus);
        saveStateTextView = findViewById(R.id.TVSaveState);
        outputTextView = findViewById(R.id.TVOutput);
        systemStatusDot = findViewById(R.id.VDot);
        compilerStatusDot = findViewById(R.id.VCompilerDot);
        systemProgressBar = findViewById(R.id.PBSystem);
        fileTabsLayout = findViewById(R.id.LLFileTabs);
        quickSymbolsLayout = findViewById(R.id.LLQuickSymbols);
        outputPanel = findViewById(R.id.LLOutputPanel);
        fullscreenControls = findViewById(R.id.LLFullscreenControls);
        fullscreenHiddenViews = new View[] {
            findViewById(R.id.LLEditorHeader),
            findViewById(R.id.HSVEditorTools),
            findViewById(R.id.LLFileTabBar),
            pathTextView,
            systemProgressBar,
            findViewById(R.id.LLOutputBar),
            outputPanel,
            findViewById(R.id.HSVQuickSymbols)
        };
        fullscreenPreviousVisibilities = new int[fullscreenHiddenViews.length];
        projectDrawer = findViewById(R.id.DLProject);
        projectTreeView = findViewById(R.id.RVProjectTree);
        outputLogScrollView = findViewById(R.id.SVOutputLog);
        projectSettingsScrollView = findViewById(R.id.SVProjectSettings);
        projectTypeSpinner = findViewById(R.id.SProjectType);
        entryPointEditText = findViewById(R.id.ETEntryPoint);
        includeDirsEditText = findViewById(R.id.ETIncludeDirs);
        compilerFlagsEditText = findViewById(R.id.ETCompilerFlags);
        linkerFlagsEditText = findViewById(R.id.ETLinkerFlags);
        compileAllCheckBox = findViewById(R.id.CBCompileAll);
    }

    private void setupEditor() {
        editor.setTypefaceText(Typeface.MONOSPACE);
        editor.setTextSize(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, fontSize, getResources().getDisplayMetrics()));
        editor.setTabWidth(4);
        editor.setLineNumberEnabled(true);
        editor.setWordwrap(false);
        editor.setColorScheme(new io.github.rosemoe.sora.widget.schemes.SchemeDarcula());
        editor.setEditorLanguage(new EmptyLanguage());
        editor.subscribeEvent(ContentChangeEvent.class, (event, unsubscribe) -> {
            if (!loadingEditorContent) {
                dirty = true;
                updateSaveState();
                updateFileTabs();
            }
        });
        setupTextMate();
    }

    private void setupTextMate() {
        if (textMateInitialized) {
            try {
                textMateColorScheme = TextMateColorScheme.create(ThemeRegistry.getInstance());
                editor.setColorScheme(textMateColorScheme);
            }
            catch (Exception e) {
                showSyntaxError(e);
            }
            return;
        }

        try {
            FileProviderRegistry.getInstance().addFileProvider(new AssetsFileResolver(getAssets()));
            String themePath = "ide/textmate/theme.json";
            IThemeSource themeSource = IThemeSource.fromInputStream(
                FileProviderRegistry.getInstance().tryGetInputStream(themePath), themePath, null);
            if (themeSource == null) throw new IOException("Unable to load the editor color theme");
            ThemeRegistry themeRegistry = ThemeRegistry.getInstance();
            themeRegistry.loadTheme(new ThemeModel(themeSource, "Winlator IDE Dark"));
            GrammarRegistry.getInstance().loadGrammars("ide/textmate/languages.json");
            textMateColorScheme = TextMateColorScheme.create(themeRegistry);
            editor.setColorScheme(textMateColorScheme);
            textMateInitialized = true;
        }
        catch (Exception e) {
            showSyntaxError(e);
        }
    }

    private void showSyntaxError(Exception error) {
        systemStatusTextView.setText(R.string.editor_system_badge);
        systemStatusTextView.setContentDescription(
            "Syntax highlighting unavailable: " + error.getMessage());
        systemStatusTextView.setTextColor(getColor(R.color.ide_status_error));
        setStatusDotColor(systemStatusDot, R.color.ide_status_error);
    }

    private void setupSpinners() {
        ArrayAdapter<CharSequence> fileTypeAdapter = ArrayAdapter.createFromResource(
            this, R.array.editor_file_types, android.R.layout.simple_spinner_item);
        fileTypeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        fileTypeSpinner.setAdapter(fileTypeAdapter);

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
                if (activeProject != null && !loadingProjectSettings &&
                    !activeProject.getRunMode().equals(position == 0 ? "gui" : "cli")) {
                    activeProject.setRunMode(position == 0 ? "gui" : "cli");
                    saveProjectMetadata();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        fileTypeSpinner.setPopupBackgroundResource(R.color.ide_bg_elevated);
        fileTypeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!changingFileType && activeFile != null) changeActiveFileType(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void setupProjectSettings() {
        ArrayAdapter<String> projectTypeAdapter = new ArrayAdapter<>(
            this, android.R.layout.simple_spinner_item, PROJECT_TYPES);
        projectTypeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        projectTypeSpinner.setAdapter(projectTypeAdapter);
        projectTypeSpinner.setPopupBackgroundResource(R.color.ide_bg_elevated);
        projectTypeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (loadingProjectSettings || activeProject == null ||
                    position == getProjectTypeIndex(activeProject.getProjectType())) return;
                applyProjectTypePreset(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        findViewById(R.id.BTSaveProjectSettings).setOnClickListener(view -> saveProjectSettings());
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
                if (!openFiles.contains(file)) openFiles.add(file);
                openFile(file);
                projectDrawer.closeDrawers();
            }

            @Override
            public void onNodeOptions(File file, View anchor) {
                showNodeOptions(file, anchor);
            }
        });
        projectTreeView.setLayoutManager(new LinearLayoutManager(this));
        projectTreeView.setAdapter(projectTreeAdapter);
    }

    private void setupActions() {
        findViewById(R.id.BTProject).setOnClickListener(view -> projectDrawer.openDrawer(Gravity.LEFT));
        projectTitleTextView.setOnClickListener(view -> projectDrawer.openDrawer(Gravity.LEFT));
        buildButton.setOnClickListener(view -> runProject(true));
        saveButton.setOnClickListener(view -> saveActiveFile(true));
        findViewById(R.id.BTManage).setOnClickListener(view -> startActivity(new Intent(this, MainActivity.class)));
        findViewById(R.id.BTNewFile).setOnClickListener(view -> showNewFileDialog());
        findViewById(R.id.BTImportFolder).setOnClickListener(view -> launchFolderImport());
        findViewById(R.id.BTImportZip).setOnClickListener(view -> launchZipImport());
        findViewById(R.id.BTExportZip).setOnClickListener(view -> launchZipExport());
        findViewById(R.id.BTNewProject).setOnClickListener(view -> showNewProjectDialog());
        findViewById(R.id.BTSwitchProject).setOnClickListener(view -> showProjectSelectionDialog());
        runButton.setOnClickListener(view -> runProject(false));
        findViewById(R.id.BTFontDown).setOnClickListener(view -> changeFontSize(-1));
        findViewById(R.id.BTFontUp).setOnClickListener(view -> changeFontSize(1));
        findViewById(R.id.BTFullscreen).setOnClickListener(view -> setFullscreenEditing(true));
        findViewById(R.id.BTFullscreenFontDown).setOnClickListener(view -> changeFontSize(-1));
        findViewById(R.id.BTFullscreenFontUp).setOnClickListener(view -> changeFontSize(1));
        findViewById(R.id.BTExitFullscreen).setOnClickListener(view -> setFullscreenEditing(false));
        outputToggleButton.setOnClickListener(view -> {
            boolean show = outputPanel.getVisibility() != View.VISIBLE;
            outputPanel.setVisibility(show ? View.VISIBLE : View.GONE);
            updateOutputToggle(show);
            if (show) renderOutputTab();
        });
        findViewById(R.id.BTOutputLog).setOnClickListener(view -> selectOutputTab(0));
        findViewById(R.id.BTOutputPaths).setOnClickListener(view -> selectOutputTab(1));
        findViewById(R.id.BTOutputSettings).setOnClickListener(view -> selectOutputTab(2));
        findViewById(R.id.BTSettings).setOnClickListener(view -> selectOutputTab(2));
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
                ensureBuildScript(editorDirectory);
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
                loadProjectFiles();
                loadProjectSettings();
                refreshContainers();
            }
            catch (IOException e) {
                Toast.makeText(this, getString(R.string.editor_write_failed) + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
        installCompiler();
        installImageFs();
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
        loadingProjectSettings = true;
        projectTitleTextView.setText("WINLATOR IDE  /  " + activeProject.getName());
        drawerProjectNameTextView.setText(activeProject.getName());
        if (projectTreeAdapter != null) {
            projectTreeAdapter.setProject(projectRoot, activeProject.getName(), activeFile);
        }
        projectTypeSpinner.setSelection(getProjectTypeIndex(activeProject.getProjectType()));
        entryPointEditText.setText(activeProject.getEntryPoint());
        compileAllCheckBox.setChecked(activeProject.isCompileAllCpp());
        includeDirsEditText.setText(joinLines(activeProject.getIncludeDirs()));
        compilerFlagsEditText.setText(activeProject.getCompilerFlags());
        linkerFlagsEditText.setText(activeProject.getLinkerFlags());
        runModeSpinner.setSelection("gui".equals(activeProject.getRunMode()) ? 0 : 1);
        loadingProjectSettings = false;
        updateActivePath();
        updateRunButton();
    }

    private int getProjectTypeIndex(String projectType) {
        if (IdeProject.TYPE_RAYLIB.equals(projectType)) return 1;
        if (IdeProject.TYPE_WIN32.equals(projectType)) return 2;
        return 0;
    }

    private String joinLines(List<String> values) {
        StringBuilder text = new StringBuilder();
        for (String value : values) {
            if (text.length() > 0) text.append('\n');
            text.append(value);
        }
        return text.toString();
    }

    private void saveProjectSettings() {
        if (activeProject == null) return;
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
            activeProject.setProjectType(projectTypeSpinner.getSelectedItemPosition() == 1
                ? IdeProject.TYPE_RAYLIB
                : projectTypeSpinner.getSelectedItemPosition() == 2
                    ? IdeProject.TYPE_WIN32 : IdeProject.TYPE_CONSOLE);
            activeProject.setRunMode(runModeSpinner.getSelectedItemPosition() == 0 ? "gui" : "cli");
            activeProject.save();
            loadProjectSettings();
            Toast.makeText(this, R.string.editor_project_settings_saved, Toast.LENGTH_SHORT).show();
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_save_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private boolean containsParentSegment(String path) {
        for (String part : path.split("/")) if (part.equals("..") || part.equals(".")) return true;
        return false;
    }

    private boolean isWithinProject(File file) throws IOException {
        String rootPath = projectRoot.getCanonicalPath();
        String filePath = file.getCanonicalPath();
        return filePath.equals(rootPath) || filePath.startsWith(rootPath + File.separator);
    }

    private boolean isExecutionLocked() {
        return executionCoordinator != null &&
            (executionCoordinator.isOperationActive() || executionCoordinator.isUnknownLockActive());
    }

    private void launchFolderImport() {
        if (isExecutionLocked()) {
            showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        if (projectImportManager == null) {
            Toast.makeText(this, R.string.editor_storage_permission_required, Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION |
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, FOLDER_IMPORT_REQUEST_CODE);
    }

    private void launchZipImport() {
        if (isExecutionLocked()) {
            showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        if (projectImportManager == null) {
            Toast.makeText(this, R.string.editor_storage_permission_required, Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,
            new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION |
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, ZIP_IMPORT_REQUEST_CODE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        if (requestCode == FOLDER_IMPORT_REQUEST_CODE) handleFolderImportResult(data.getData());
        else if (requestCode == ZIP_IMPORT_REQUEST_CODE) handleZipImportResult(data.getData());
        else if (requestCode == ZIP_EXPORT_REQUEST_CODE) handleZipExportResult(data.getData());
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

    private void handleFolderImportResult(Uri uri) {
        if (uri == null) return;
        try {
            getContentResolver().takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            importProject(uri, true);
        }
        catch (SecurityException | IllegalArgumentException e) {
            Toast.makeText(this, getString(R.string.editor_file_read_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void handleZipImportResult(Uri uri) {
        if (uri == null) return;
        try {
            getContentResolver().takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            importProject(uri, false);
        }
        catch (SecurityException | IllegalArgumentException e) {
            Toast.makeText(this, getString(R.string.editor_file_read_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

        private void launchZipExport() {
        if (isExecutionLocked()) {
            showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        if (activeProject == null || projectExportManager == null) {
            Toast.makeText(this, R.string.editor_storage_permission_required, Toast.LENGTH_LONG).show();
            return;
        }
        if (activeFile != null && dirty && !saveActiveFile(false)) return;

        String safeName = activeProject.getName().replaceAll("[^A-Za-z0-9._-]", "_");
        if (safeName.isEmpty()) safeName = "WinlatorIDE_Project";

        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE, safeName + ".zip");
        startActivityForResult(intent, ZIP_EXPORT_REQUEST_CODE);
    }

    private void handleZipExportResult(Uri uri) {
        if (uri == null || activeProject == null || projectExportManager == null) return;
        ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage("Exportando proyecto ZIP...");
        progress.setCancelable(false);
        progress.show();

        IdeProject projectToExport = activeProject;
        new Thread(() -> {
            IOException exportError = null;
            try {
                projectExportManager.exportZip(projectToExport, uri);
            } catch (IOException e) {
                exportError = e;
            }
            IOException error = exportError;
            runOnUiThread(() -> {
                progress.dismiss();
                if (error != null) {
                    Toast.makeText(this, "Error al exportar ZIP: " + error.getMessage(),
                        Toast.LENGTH_LONG).show();
                } else {
                    projectDrawer.closeDrawers();
                    Toast.makeText(this, "Proyecto exportado correctamente", Toast.LENGTH_SHORT).show();
                }
            });
        }, "WinlatorIDE-project-export").start();
    }


    private void importProject(Uri uri, boolean folder) {
        if (projectImportManager == null) {
            Toast.makeText(this, R.string.editor_storage_permission_required, Toast.LENGTH_LONG).show();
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
                    Toast.makeText(this, getString(R.string.editor_import_failed) + ": " +
                        error.getMessage(), Toast.LENGTH_LONG).show();
                    return;
                }
                activateProject(result);
            });
        }, "WinlatorIDE-project-import").start();
    }

    private void showNewProjectDialog() {
        if (isExecutionLocked()) {
            showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        if (projectImportManager == null) {
            Toast.makeText(this, R.string.editor_storage_permission_required, Toast.LENGTH_LONG).show();
            return;
        }
        EditText projectNameInput = new EditText(this);
        projectNameInput.setSingleLine(true);
        projectNameInput.setInputType(InputType.TYPE_CLASS_TEXT);
        projectNameInput.setHint(R.string.editor_project_name);
        projectNameInput.setTextColor(getColor(R.color.ide_text_primary));
        projectNameInput.setHintTextColor(getColor(R.color.ide_text_secondary));
        projectNameInput.setPadding(dp(16), dp(12), dp(16), dp(12));
        new AlertDialog.Builder(this)
            .setTitle(R.string.editor_new_project)
            .setView(projectNameInput)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok, (dialog, which) -> createProject(projectNameInput.getText().toString()))
            .show();
    }

    private void createProject(String name) {
        ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage(getString(R.string.editor_creating_project));
        progress.setCancelable(false);
        progress.show();
        new Thread(() -> {
            IdeProject project = null;
            IOException creationError = null;
            try {
                project = projectImportManager.createProject(name, getString(R.string.editor_default_source));
            }
            catch (IOException e) {
                creationError = e;
            }
            IdeProject result = project;
            IOException error = creationError;
            runOnUiThread(() -> {
                progress.dismiss();
                if (error != null) {
                    Toast.makeText(this, getString(R.string.editor_project_create_failed) + ": " +
                        error.getMessage(), Toast.LENGTH_LONG).show();
                    return;
                }
                activateProject(result);
            });
        }, "WinlatorIDE-project-create").start();
    }

    private void activateProject(IdeProject project) {
        if (project == null) return;
        if (isExecutionLocked()) {
            showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        if (activeFile != null && dirty && !saveActiveFile(false)) return;
        try {
            activeProject = project;
            projectRoot = project.getRootDirectory().getCanonicalFile();
            String relativeProjectPath = editorDirectory.getCanonicalFile().toURI()
                .relativize(projectRoot.toURI()).getPath();
            sessionPreferences.edit().putString(PREF_PROJECT_PATH, relativeProjectPath).apply();
            createDefaultEntryPointIfNeeded();
            loadProjectFiles();
            loadProjectSettings();
            projectDrawer.closeDrawers();
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_file_read_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void showProjectSelectionDialog() {
        if (isExecutionLocked()) {
            showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        if (editorDirectory == null) {
            Toast.makeText(this, R.string.editor_storage_permission_required, Toast.LENGTH_LONG).show();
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
            Toast.makeText(this, getString(R.string.editor_file_read_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
            return;
        }

        String[] names = new String[projects.size()];
        for (int i = 0; i < projects.size(); i++) {
            IdeProject project = projects.get(i);
            names[i] = project.getRootDirectory().equals(editorDirectory)
                ? project.getName() + " (Workspace)" : project.getName();
        }
        new AlertDialog.Builder(this)
            .setTitle(R.string.editor_switch_project)
            .setItems(names, (dialog, which) -> activateProject(projects.get(which)))
            .setNegativeButton(R.string.cancel, null)
            .show();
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
            else Toast.makeText(this, R.string.editor_storage_permission_required, Toast.LENGTH_LONG).show();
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
            refreshBuildOutputOnResume();
        }
        updateRunButton();
    }

    @Override
    protected void onPause() {
        if (activeFile != null && dirty) saveActiveFile(false);
        saveSession();
        super.onPause();
    }

    private File getEditorDirectory() throws IOException {
        File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File directory = new File(downloadsDir, EDITOR_DIRECTORY);
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Unable to create project directory");
        return directory;
    }

    private void loadProjectFiles() throws IOException {
        ArrayList<File> files = new ArrayList<>();
        collectEditableFiles(projectRoot, files);
        files.sort(Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        openFiles.clear();
        openFiles.addAll(files);

        String lastFilePath = sessionPreferences.getString(PREF_LAST_FILE, "");
        File initialFile = null;
        for (File file : openFiles) {
            if (activeProject.relativePathOf(file).equals(lastFilePath)) {
                initialFile = file;
                break;
            }
        }

        if (initialFile == null) {
            File entryPoint = activeProject.getEntryPointFile();
            if (entryPoint != null && openFiles.contains(entryPoint)) initialFile = entryPoint;
        }
        if (initialFile == null && !openFiles.isEmpty()) initialFile = openFiles.get(0);
        if (initialFile == null) {
            initialFile = activeProject.getEntryPointFile();
            if (initialFile == null) initialFile = new File(projectRoot, "main.cpp");
            try {
                if (!initialFile.isFile()) writeText(initialFile, getString(R.string.editor_default_source));
                openFiles.add(initialFile);
                activeProject.setEntryPoint(activeProject.relativePathOf(initialFile));
                activeProject.save();
            }
            catch (IOException e) {
                setActiveFile(null);
                Toast.makeText(this, getString(R.string.editor_write_failed) + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
                return;
            }
        }
        setActiveFile(initialFile);
    }

    private void collectEditableFiles(File directory, ArrayList<File> files) throws IOException {
        File[] children = directory.listFiles();
        if (children == null) throw new IOException("Unable to read project directory: " + directory);
        Arrays.sort(children, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File child : children) {
            if (child.isDirectory()) {
                if (!isIgnoredProjectDirectory(child.getName())) collectEditableFiles(child, files);
            }
            else if (isEditableFile(child)) files.add(child);
        }
    }

    private boolean isIgnoredProjectDirectory(String name) {
        String lowerName = name.toLowerCase(Locale.ROOT);
        return lowerName.equals(".git") || lowerName.equals(".vs") ||
            lowerName.equals(".idea") || lowerName.equals("build") ||
            lowerName.equals("compiler") || lowerName.equals("projects") ||
            lowerName.startsWith(".import-") || lowerName.startsWith("cmake-build-");
    }

    private boolean isEditableFile(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (name.equals("project.json")) return false;
        return EDITABLE_EXTENSIONS.contains(getExtension(file));
    }

    private void setActiveFile(File file) {
        activeFile = file;
        dirty = false;
        loadingEditorContent = true;
        try {
            editor.setText(file == null ? "" : readText(file));
        }
        catch (IOException e) {
            activeFile = null;
            editor.setText("");
            Toast.makeText(this, getString(R.string.editor_file_read_failed) + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
        finally {
            loadingEditorContent = false;
        }

        changingFileType = true;
        fileTypeSpinner.setSelection(file == null ? 0 : getFileTypeIndex(file));
        changingFileType = false;
        setEditorLanguage(file);
        updateActivePath();
        updateFileTabs();
        if (projectTreeAdapter != null) projectTreeAdapter.setActiveFile(activeFile);
        updateRunButton();
        saveSession();
    }

    private void setEditorLanguage(File file) {
        if (file == null || textMateColorScheme == null) {
            editor.setEditorLanguage(new EmptyLanguage());
            return;
        }
        String extension = getExtension(file);
        if (extension.equals(".c")) editor.setEditorLanguage(TextMateLanguage.create("source.c", true));
        else if (extension.equals(".cpp")) editor.setEditorLanguage(TextMateLanguage.create("source.cpp", true));
        else editor.setEditorLanguage(new EmptyLanguage());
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
        return dot >= 0 ? name.substring(dot).toLowerCase() : "";
    }

    private String getExtensionForType(int type) {
        return SOURCE_EXTENSIONS[type];
    }

    private void changeActiveFileType(int type) {
        String extension = getExtensionForType(type);
        if (extension.equals(getExtension(activeFile))) return;
        if (!saveActiveFile(false)) {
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

        int index = openFiles.indexOf(activeFile);
        String oldEntryPoint = activeProject.getEntryPoint();
        String oldRelativePath = projectRoot.toURI().relativize(activeFile.toURI()).getPath();
        if (index >= 0) openFiles.set(index, target);
        activeFile = target;
        if (oldEntryPoint.equals(oldRelativePath)) {
            activeProject.setEntryPoint(projectRoot.toURI().relativize(target.toURI()).getPath());
            saveProjectMetadata();
        }
        setEditorLanguage(target);
        updateActivePath();
        updateFileTabs();
        if (projectTreeAdapter != null) projectTreeAdapter.setProject(projectRoot, activeProject.getName(), target);
        saveSession();
    }

    private void restoreActiveFileType() {
        changingFileType = true;
        fileTypeSpinner.setSelection(activeFile == null ? 0 : getFileTypeIndex(activeFile));
        changingFileType = false;
    }

    private void showNewFileDialog() {
        showNewFileDialog(activeFile == null ? projectRoot : activeFile.getParentFile());
    }

    private void showNewFileDialog(File parentDirectory) {
        EditText fileNameInput = new EditText(this);
        fileNameInput.setSingleLine(true);
        fileNameInput.setInputType(InputType.TYPE_CLASS_TEXT);
        fileNameInput.setHint(R.string.editor_file_name_prompt);
        fileNameInput.setTextColor(getColor(R.color.ide_text_primary));
        fileNameInput.setHintTextColor(getColor(R.color.ide_text_secondary));
        fileNameInput.setPadding(dp(16), dp(12), dp(16), dp(12));

        new AlertDialog.Builder(this)
            .setTitle(R.string.editor_new_file)
            .setView(fileNameInput)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok, (dialog, which) -> createFile(
                fileNameInput.getText().toString(), parentDirectory))
            .show();
    }

    private void createFile(String enteredName, File parentDirectory) {
        String baseName = enteredName.trim();
        if (!baseName.matches("[A-Za-z0-9._-]+") || baseName.equals(".") || baseName.equals("..")) {
            Toast.makeText(this, R.string.editor_invalid_name, Toast.LENGTH_LONG).show();
            return;
        }
        String fileName = baseName + getExtensionForType(fileTypeSpinner.getSelectedItemPosition());
        File file = new File(parentDirectory, fileName);
        if (file.exists()) {
            if (!openFiles.contains(file)) openFiles.add(file);
            openFile(file);
            return;
        }
        try {
            if (!file.createNewFile()) throw new IOException("Unable to create file");
            openFiles.add(file);
            openFile(file);
            updateFileTabs();
            if (projectTreeAdapter != null) projectTreeAdapter.setProject(projectRoot, activeProject.getName(), activeFile);
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_write_failed) + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void openFile(File file) {
        if (projectRoot == null || !isEditableFile(file)) return;
        try {
            if (!file.getCanonicalPath().startsWith(projectRoot.getCanonicalPath() + File.separator)) {
                Toast.makeText(this, R.string.editor_file_read_failed, Toast.LENGTH_LONG).show();
                return;
            }
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_file_read_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
            return;
        }
        if (file.equals(activeFile)) return;
        if (activeFile != null && !saveActiveFile(false)) return;
        setActiveFile(file);
    }

    private void showNodeOptions(File node, View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        if (node.isFile() && isEditableFile(node)) menu.getMenu().add(0, 1, 0, R.string.edit);
        if (node.isDirectory()) menu.getMenu().add(0, 2, 1, R.string.editor_new_file);
        if (!node.equals(projectRoot)) {
            menu.getMenu().add(0, 3, 2, R.string.editor_rename);
            menu.getMenu().add(0, 4, 3, R.string.editor_delete);
        }
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                if (!openFiles.contains(node)) openFiles.add(node);
                openFile(node);
                projectDrawer.closeDrawers();
                return true;
            }
            if (item.getItemId() == 2) {
                showNewFileDialog(node);
                return true;
            }
            if (item.getItemId() == 3) {
                showRenameDialog(node);
                return true;
            }
            if (item.getItemId() == 4) {
                confirmDeleteNode(node);
                return true;
            }
            return false;
        });
        menu.show();
    }

    private void showRenameDialog(File node) {
        EditText nameInput = new EditText(this);
        nameInput.setSingleLine(true);
        nameInput.setInputType(InputType.TYPE_CLASS_TEXT);
        nameInput.setText(node.getName());
        nameInput.setTextColor(getColor(R.color.ide_text_primary));
        new AlertDialog.Builder(this)
            .setTitle(R.string.editor_rename)
            .setView(nameInput)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok, (dialog, which) ->
                renameNode(node, nameInput.getText().toString().trim()))
            .show();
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
            if (activeFile != null && isDescendantOrSame(node, activeFile) && dirty &&
                !saveActiveFile(false)) return;
            String oldEntryPoint = activeProject.getEntryPoint();
            String oldRelativePath = projectRoot.toURI().relativize(node.toURI()).getPath();
            if (!node.renameTo(target)) throw new IOException("Unable to rename the selected project item");

            ArrayList<File> renamedOpenFiles = new ArrayList<>();
            for (File openFile : openFiles) {
                renamedOpenFiles.add(isDescendantOrSame(node, openFile)
                    ? replacePathPrefix(openFile, node, target) : openFile);
            }
            File renamedActiveFile = activeFile != null && isDescendantOrSame(node, activeFile)
                ? replacePathPrefix(activeFile, node, target) : activeFile;
            openFiles.clear();
            openFiles.addAll(renamedOpenFiles);
            activeFile = renamedActiveFile;
            if (oldEntryPoint.equals(oldRelativePath) || oldEntryPoint.startsWith(oldRelativePath + "/")) {
                String newEntryPoint = projectRoot.toURI().relativize(target.toURI()).getPath();
                if (oldEntryPoint.length() > oldRelativePath.length()) {
                    newEntryPoint += oldEntryPoint.substring(oldRelativePath.length());
                }
                activeProject.setEntryPoint(newEntryPoint);
            }
            activeProject.save();
            loadProjectFiles();
            loadProjectSettings();
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_file_rename_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void confirmDeleteNode(File node) {
        new AlertDialog.Builder(this)
            .setMessage(getString(R.string.editor_confirm_delete, node.getName()))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.editor_delete, (dialog, which) -> deleteNode(node))
            .show();
    }

    private void deleteNode(File node) {
        try {
            if (activeFile != null && isDescendantOrSame(node, activeFile) && dirty &&
                !saveActiveFile(false)) return;
            if (!deleteRecursively(node)) throw new IOException("Unable to delete the selected project item");
            ArrayList<File> remainingFiles = new ArrayList<>();
            for (File openFile : openFiles) {
                if (!isDescendantOrSame(node, openFile)) remainingFiles.add(openFile);
            }
            openFiles.clear();
            openFiles.addAll(remainingFiles);
            if (activeProject.getEntryPointFile() == null ||
                !activeProject.getEntryPointFile().isFile()) {
                activeProject.setEntryPoint("");
            }
            activeProject.save();
            createDefaultEntryPointIfNeeded();
            loadProjectFiles();
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_file_read_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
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

    private File replacePathPrefix(File file, File oldRoot, File newRoot) throws IOException {
        String relative = oldRoot.getCanonicalFile().toURI().relativize(file.getCanonicalFile().toURI()).getPath();
        return new File(newRoot, relative);
    }

    private boolean deleteRecursively(File node) {
        if (node.isDirectory()) {
            File[] children = node.listFiles();
            if (children == null) return false;
            for (File child : children) if (!deleteRecursively(child)) return false;
        }
        return node.delete();
    }

    private void updateFileTabs() {
        fileTabsLayout.removeAllViews();
        for (File file : openFiles) {
            LinearLayout tab = new LinearLayout(this);
            tab.setGravity(Gravity.CENTER_VERTICAL);
            tab.setOrientation(LinearLayout.HORIZONTAL);
            tab.setSelected(file.equals(activeFile));
            tab.setBackgroundResource(R.drawable.ide_tab_background);
            LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
            tabParams.setMarginEnd(dp(4));
            fileTabsLayout.addView(tab, tabParams);

            TextView title = new TextView(this);
            String relativeName = projectRoot.toURI().relativize(file.toURI()).getPath();
            title.setText(relativeName + (file.equals(activeFile) && dirty ? " ●" : ""));
            title.setTextColor(file.equals(activeFile) ? getColor(R.color.ide_accent_teal) : getColor(R.color.ide_text_primary));
            title.setTextSize(12);
            title.setGravity(Gravity.CENTER_VERTICAL);
            title.setCompoundDrawablesRelativeWithIntrinsicBounds(getFileTabIconRes(relativeName), 0, 0, 0);
            title.setCompoundDrawablePadding(dp(6));
            title.setPadding(dp(10), 0, dp(4), 0);
            tab.addView(title);
            title.setOnClickListener(view -> openFile(file));

            TextView close = new TextView(this);
            close.setText("×");
            close.setTextColor(getColor(R.color.ide_text_secondary));
            close.setTextSize(13);
            close.setGravity(Gravity.CENTER);
            close.setPadding(dp(8), 0, dp(8), 0);
            tab.addView(close);
            close.setOnClickListener(view -> closeFile(file));
        }
        updateSaveState();
    }

    private int getFileTabIconRes(String fileName) {
        if (fileName == null) return R.drawable.ic_ide_code;
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".bat") || lower.endsWith(".cmd") || lower.endsWith(".ps1") || lower.endsWith(".exe")) {
            return R.drawable.ic_ide_terminal;
        }
        if (lower.endsWith(".a") || lower.endsWith(".lib") || lower.endsWith(".o")) {
            return R.drawable.ic_ide_library;
        }
        if (lower.endsWith(".dll") || lower.endsWith(".json") || lower.endsWith(".ini") || lower.endsWith(".cfg")) {
            return R.drawable.ic_ide_dll;
        }
        return R.drawable.ic_ide_code;
    }

    private void closeFile(File file) {
        if (file.equals(activeFile) && dirty) {
            new AlertDialog.Builder(this)
                .setMessage(R.string.editor_save_changes)
                .setPositiveButton(R.string.editor_save, (dialog, which) -> {
                    if (saveActiveFile(false)) closeFileNow(file);
                })
                    .setNegativeButton(R.string.editor_discard, (dialog, which) -> closeFileNow(file))
                .setNeutralButton(R.string.cancel, null)
                .show();
        }
        else closeFileNow(file);
    }

    private void closeFileNow(File file) {
        if (file.equals(activeFile) && dirty) {
            openFiles.remove(file);
            setActiveFile(openFiles.isEmpty() ? null : openFiles.get(0));
            return;
        }
        if (file.equals(activeFile) && !saveActiveFile(false)) return;
        openFiles.remove(file);
        if (file.equals(activeFile)) setActiveFile(openFiles.isEmpty() ? null : openFiles.get(0));
        else updateFileTabs();
    }

    private boolean saveActiveFile(boolean showSuccess) {
        if (activeFile == null || editorDirectory == null) {
            Toast.makeText(this, R.string.editor_no_file_open, Toast.LENGTH_SHORT).show();
            return false;
        }
        try {
            writeText(activeFile, editor.getText().toString());
            ensureBuildScript(editorDirectory);
            dirty = false;
            updateSaveState();
            updateFileTabs();
            if (showSuccess) Toast.makeText(this, R.string.editor_saved, Toast.LENGTH_SHORT).show();
            return true;
        }
        catch (IOException e) {
            Toast.makeText(this, getString(R.string.editor_save_failed) + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
            return false;
        }
    }

    private void writeText(File file, String text) throws IOException {
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            writer.write(text);
        }
    }

    private String readText(File file) throws IOException {
        StringBuilder text = new StringBuilder();
        try (InputStreamReader reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            char[] buffer = new char[4096];
            int count;
            while ((count = reader.read(buffer)) != -1) text.append(buffer, 0, count);
        }
        return text.toString();
    }

    private void ensureBuildScript(File workspaceDir) throws IOException {
        if (projectBuildManager != null && workspaceDir != null && workspaceDir.equals(editorDirectory)) {
            projectBuildManager.ensureBuildScript();
            return;
        }
        new ProjectBuildManager(workspaceDir, WINDOWS_EDITOR_DIRECTORY).ensureBuildScript();
    }

    private void refreshContainers() {
        ContainerManager manager = new ContainerManager(this);
        List<Container> containers = manager.getContainers();
        availableContainers.clear();
        availableContainers.addAll(containers);

        ArrayList<String> labels = new ArrayList<>();
        if (availableContainers.isEmpty()) labels.add("Create default container on Run");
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
            showExecutionRecoveryDialog(executionCoordinator.getSnapshot());
            return;
        }
        if (activeFile == null || projectBuildManager == null || activeProject == null) return;
        if (!saveActiveFile(false)) return;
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
            selectOutputTab(0);
            outputTextView.setText(R.string.editor_run_waiting_system);
            return;
        }

        Container container = getSelectedContainer();
        if (container == null) {
            createDefaultContainer();
            return;
        }
        launchInContainer(container, nativeBuild, scriptFile, buildOnly);
    }

    private boolean isCompiledSource(File file) {
        String extension = getExtension(file);
        return extension.equals(".c") || extension.equals(".cpp") ||
            extension.equals(".cc") || extension.equals(".cxx");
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
            Toast.makeText(this, getString(R.string.editor_container_creation_failed) + ": " +
                e.getMessage(), Toast.LENGTH_LONG).show();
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
            boolean scriptFile = activeFile != null && (getExtension(activeFile).equals(".bat") ||
                getExtension(activeFile).equals(".ps1"));
            boolean buildOnly = pendingBuildOnly;
            launchInContainer(container, buildOnly || !scriptFile, scriptFile, buildOnly);
        });
    }

    private void launchInContainer(Container container, boolean nativeBuild, boolean scriptFile,
                                   boolean buildOnly) {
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
        String runMode = buildOnly ? RUN_MODE_BUILD_ONLY
            : (graphicalMode ? "gui" : RUN_MODE_CLI);

        BuildExecutionCoordinator coordinator = executionCoordinator != null
            ? executionCoordinator : BuildExecutionCoordinator.getInstance();
        BuildExecutionCoordinator.AcquisitionResult acquisition =
            coordinator.beginPreparing(container.id, buildOnly, nativeBuild, runMode);
        if (!acquisition.isAcquired()) {
            pendingBuildOnly = false;
            showExecutionRecoveryDialog(acquisition.getSnapshot());
            return;
        }

        String sessionId = acquisition.getSnapshot().getSessionId();
        ProjectBuildManager.BuildPreparationResult preparation;
        try {
            if (!clearPreviousBuildOutput()) {
                coordinator.markPreparationFailed(sessionId,
                    getString(R.string.editor_build_artifacts_clear_failed));
                pendingBuildOnly = false;
                return;
            }
            ensureBuildScript(editorDirectory);
            preparation = nativeBuild
                ? projectBuildManager.prepareExecution(activeProject, activeFile, runMode)
                : projectBuildManager.prepareCommandExecution(activeProject, activeFile, runMode);
        }
        catch (IOException e) {
            coordinator.markPreparationFailed(sessionId, e.getMessage());
            pendingBuildOnly = false;
            Toast.makeText(this, getString(R.string.editor_write_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
            return;
        }

        if (nativeBuild && graphicalMode && !buildOnly) {
            try {
                if (containerRuntimeBridge == null) {
                    containerRuntimeBridge = new ContainerRuntimeBridge(
                        editorDirectory, WINDOWS_EDITOR_DIRECTORY);
                }
                containerRuntimeBridge.writeGraphicsDiagnostics(container, activeProject, projectRoot);
            }
            catch (IOException e) {
                Toast.makeText(this,
                    getString(R.string.editor_diagnostics_write_failed) + ": " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
            }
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
                containerRuntimeBridge = new ContainerRuntimeBridge(
                    editorDirectory, WINDOWS_EDITOR_DIRECTORY);
            }
            containerRuntimeBridge.launchContainerSession(
                this, container, activeProject, preparation, nativeBuild, graphicalMode, buildOnly);
        }
        catch (RuntimeException e) {
            awaitingContainerReturn = false;
            coordinator.markPreparationFailed(sessionId, e.getMessage());
            pendingBuildOnly = false;
            Toast.makeText(this, getString(R.string.editor_write_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private void updateActivePath() {
        if (activeFile == null) {
            pathTextView.setText(getString(R.string.editor_no_file_open));
            pathTextView.setContentDescription(getString(R.string.editor_no_file_open));
            return;
        }
        String relativePath = projectRoot.toURI().relativize(activeFile.toURI()).getPath();
        String winePath = getWindowsProjectDirectory() + "\\" + relativePath.replace('/', '\\');
        pathTextView.setText(winePath);
        pathTextView.setContentDescription("Wine path: " + winePath +
            ". Android path: " + activeFile.getAbsolutePath());
    }

    private String getWindowsProjectDirectory() {
        if (projectRoot == null || editorDirectory == null) return WINDOWS_EDITOR_DIRECTORY;
        String relativePath = editorDirectory.toURI().relativize(projectRoot.toURI()).getPath();
        return relativePath.isEmpty() ? WINDOWS_EDITOR_DIRECTORY
            : WINDOWS_EDITOR_DIRECTORY + "\\" + relativePath.replace('/', '\\');
    }

    private void updateSaveState() {
        saveStateTextView.setText(activeFile == null ? "" : dirty
            ? getString(R.string.editor_save_state_modified)
            : getString(R.string.editor_save_state_saved));
        saveStateTextView.setTextColor(getColor(dirty ? R.color.ide_status_warning : R.color.ide_text_secondary));
    }

    private boolean clearPreviousBuildOutput() {
        boolean cleared = projectBuildManager != null
            ? projectBuildManager.getExecutionArtifacts().clearAll()
            : new ProjectBuildManager.IdeExecutionArtifacts(editorDirectory).clearAll();
        if (!cleared) {
            Toast.makeText(this, R.string.editor_build_artifacts_clear_failed, Toast.LENGTH_LONG).show();
            return false;
        }
        return true;
    }

    private void updateOutputToggle(boolean expanded) {
        outputToggleButton.setText(expanded
            ? R.string.editor_output_expanded : R.string.editor_output_collapsed);
    }

    private void updateRunButton() {
        BuildExecutionCoordinator.State state = executionCoordinator != null
            ? executionCoordinator.getState() : BuildExecutionCoordinator.State.IDLE;
        boolean busy = state.isActive();
        boolean unknownLock = state == BuildExecutionCoordinator.State.UNKNOWN;
        if (buildButton != null) {
            buildButton.setEnabled(!containerCreationInProgress && activeFile != null &&
                !busy && !unknownLock);
        }
        if (runButton != null) {
            runButton.setEnabled(!containerCreationInProgress &&
                (activeFile != null || busy || unknownLock));
            if (busy) runButton.setText("STOP");
            else if (unknownLock) runButton.setText("UNLOCK");
            else runButton.setText(R.string.editor_toolbar_run);
        }
    }

    private void onExecutionStateChanged(BuildExecutionCoordinator.ExecutionSnapshot snapshot) {
        if (isFinishing() || isDestroyed()) return;
        updateRunButton();
        if (snapshot.getState() == BuildExecutionCoordinator.State.UNKNOWN ||
            snapshot.getState() == BuildExecutionCoordinator.State.CANCEL_REQUESTED) {
            pendingBuildOnly = false;
            showExecutionStatusInConsole(snapshot);
        }
        else if (snapshot.getState().isTerminal()) {
            if (editorDirectory != null) refreshBuildOutputOnResume();
            pendingBuildOnly = false;
        }
    }

    private void showExecutionStatusInConsole(BuildExecutionCoordinator.ExecutionSnapshot snapshot) {
        if (snapshot == null || snapshot.getStatusMessage() == null ||
            snapshot.getStatusMessage().isEmpty()) {
            return;
        }
        outputPanel.setVisibility(View.VISIBLE);
        updateOutputToggle(true);
        outputLogScrollView.setVisibility(View.VISIBLE);
        projectSettingsScrollView.setVisibility(View.GONE);
        outputTextView.setText("[" + snapshot.getState().name() + "] " + snapshot.getStatusMessage());
        outputTextView.setTextColor(getColor(snapshot.getState() == BuildExecutionCoordinator.State.UNKNOWN
            ? R.color.ide_status_warning : R.color.ide_text_primary));
    }

    private void showExecutionRecoveryDialog(BuildExecutionCoordinator.ExecutionSnapshot snapshot) {
        if (snapshot == null || executionCoordinator == null) return;
        BuildExecutionCoordinator.State state = snapshot.getState();
        String guestInfo = "";
        if (snapshot.getHandle() != null) {
            ProcessExecutionHandle.GuestProcessInfo guest = snapshot.getHandle().getGuest();
            guestInfo = "\nGuest target: " + guest.getExecutableName() +
                " (" + guest.getRunMode() + ")";
        }
        String message = "Current state: " + state.name() + "\n" +
            snapshot.getStatusMessage() + guestInfo +
            "\n\nPRoot/XServer will remain untouched.";

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
            .setTitle(state == BuildExecutionCoordinator.State.UNKNOWN
                ? "Execution Lock Recovery" : "Operation In Progress")
            .setMessage(message)
            .setNegativeButton(R.string.cancel, null);

        if (state == BuildExecutionCoordinator.State.BUILDING ||
            state == BuildExecutionCoordinator.State.RUNNING ||
            state == BuildExecutionCoordinator.State.PREPARING) {
            builder.setNeutralButton("Cancel Run", (dialog, which) -> {
                executionCoordinator.requestCancel();
                updateRunButton();
            });
        }
        builder.setPositiveButton("Release Lock", (dialog, which) -> {
            executionCoordinator.releaseLockSafely("Lock released safely by user");
            pendingBuildOnly = false;
            updateRunButton();
        });
        builder.show();
    }

    private void selectOutputTab(int tab) {
        outputTab = tab;
        outputPanel.setVisibility(View.VISIBLE);
        updateOutputToggle(true);
        boolean settingsSelected = tab == 2;
        outputLogScrollView.setVisibility(settingsSelected ? View.GONE : View.VISIBLE);
        projectSettingsScrollView.setVisibility(settingsSelected ? View.VISIBLE : View.GONE);
        renderOutputTab();
    }

    private void renderOutputTab() {
        if (outputTab == 0) loadBuildOutput();
        else if (outputTab == 1) loadProgramOutput();
    }

    private void refreshBuildOutputOnResume() {
        try {
            if (executionCoordinator != null &&
                executionCoordinator.getState() == BuildExecutionCoordinator.State.UNKNOWN) {
                pendingBuildOnly = false;
                showExecutionStatusInConsole(executionCoordinator.getSnapshot());
                return;
            }
            if (hasCompilationErrors()) {
                pendingBuildOnly = false;
                selectOutputTab(0);
            }
            else if (hasExecutionErrors() ||
                new File(editorDirectory, "run_log.txt").isFile() &&
                    new File(editorDirectory, "run_log.txt").length() > 0) {
                selectOutputTab(1);
            }
            else if (pendingBuildOnly ||
                (executionCoordinator != null && executionCoordinator.getSnapshot().isBuildOnly())) {
                pendingBuildOnly = false;
                selectOutputTab(0);
            }
            else if (outputPanel.getVisibility() == View.VISIBLE) {
                renderOutputTab();
            }
        }
        catch (IOException e) {
            outputPanel.setVisibility(View.VISIBLE);
            updateOutputToggle(true);
            outputTextView.setText(getString(R.string.editor_file_read_failed) + ": " + e.getMessage());
            outputTextView.setTextColor(getColor(R.color.ide_status_error));
        }
    }

    private boolean hasCompilationErrors() throws IOException {
        if (projectBuildManager != null) {
            return projectBuildManager.getExecutionArtifacts().readMarkers().hasCompileErrorsDetected();
        }
        File statusFile = new File(editorDirectory, "compile_status.txt");
        if (statusFile.isFile()) {
            String status = readText(statusFile).trim();
            if ("FAILED".equalsIgnoreCase(status) || "RUNNING".equalsIgnoreCase(status)) return true;
            if ("SUCCESS".equalsIgnoreCase(status)) return false;
        }

        File errorFile = new File(editorDirectory, "compile_log.txt");
        if (!errorFile.isFile()) errorFile = new File(editorDirectory, "compile_errors.txt");
        if (!errorFile.isFile()) return false;
        String errors = readText(errorFile).toLowerCase(Locale.ROOT);
        return errors.contains("[error]") || errors.contains("[build failed]") ||
            errors.contains("error:") || errors.contains("fatal error:") ||
            errors.contains("undefined reference");
    }

    private void loadBuildOutput() {
        if (editorDirectory == null) {
            outputTextView.setText(R.string.editor_log_empty);
            return;
        }
        File compileLog = new File(editorDirectory, "compile_log.txt");
        File legacyCompileErrors = new File(editorDirectory, "compile_errors.txt");
        if (!compileLog.isFile() && !legacyCompileErrors.isFile()) {
            outputTextView.setText(R.string.editor_log_empty);
            outputTextView.setTextColor(getColor(R.color.ide_text_primary));
            return;
        }
        try {
            StringBuilder output = new StringBuilder();
            File compileOutput = compileLog.isFile() ? compileLog : legacyCompileErrors;
            if (compileOutput.isFile()) {
                String compileText = readText(compileOutput);
                if (!compileText.trim().isEmpty()) output.append(compileText);
            }
            String log = output.toString();
            boolean hasErrors = hasCompilationErrors();
            if (hasErrors && log.trim().isEmpty()) log = "[BUILD FAILED]";
            setBuildOutputText(log.trim().isEmpty() ? getString(R.string.editor_log_empty) : log, hasErrors);
        }
        catch (IOException e) {
            outputTextView.setText(getString(R.string.editor_file_read_failed) + ": " + e.getMessage());
            outputTextView.setTextColor(getColor(R.color.ide_status_error));
        }
    }

    private void loadProgramOutput() {
        if (editorDirectory == null) {
            outputTextView.setText(R.string.editor_log_empty);
            return;
        }
        try {
            StringBuilder output = new StringBuilder();
            File runLog = new File(editorDirectory, "run_log.txt");
            File exitCode = new File(editorDirectory, "run_exit_code.txt");
            File diagnostics = new File(editorDirectory, "run_diagnostics.txt");
            if (runLog.isFile()) output.append(readText(runLog));
            if (exitCode.isFile()) {
                if (output.length() > 0) output.append('\n');
                output.append("Exit code: ").append(readText(exitCode).trim()).append('\n');
            }
            if (diagnostics.isFile()) {
                if (output.length() > 0) output.append('\n');
                output.append("Run diagnostics:\n").append(readText(diagnostics));
            }
            String text = output.toString().trim();
            outputTextView.setText(text.isEmpty() ? getString(R.string.editor_log_empty) : text);
            outputTextView.setTextColor(getColor(
                hasExecutionErrors() ? R.color.ide_status_error : R.color.ide_text_primary));
        }
        catch (IOException e) {
            outputTextView.setText(getString(R.string.editor_file_read_failed) + ": " + e.getMessage());
            outputTextView.setTextColor(getColor(R.color.ide_status_error));
        }
    }

    private void setBuildOutputText(String text, boolean hasErrors) {
        SpannableString output = new SpannableString(text);
        Matcher matcher = COMPILER_ERROR_PATTERN.matcher(text);
        while (matcher.find()) {
            int start = matcher.start(1);
            int end = matcher.end(3);
            String path = matcher.group(1).trim();
            int line = Integer.parseInt(matcher.group(2));
            int column = Integer.parseInt(matcher.group(3));
            output.setSpan(new ClickableSpan() {
                @Override
                public void onClick(@NonNull View widget) {
                    openCompilerError(path, line, column);
                }

                @Override
                public void updateDrawState(@NonNull TextPaint drawState) {
                    drawState.setColor(getColor(R.color.ide_accent_teal));
                    drawState.setUnderlineText(true);
                }
            }, start, end, SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        outputTextView.setText(output);
        outputTextView.setMovementMethod(LinkMovementMethod.getInstance());
        outputTextView.setTextColor(getColor(hasErrors
            ? R.color.ide_status_error : R.color.ide_text_primary));
    }

    private void openCompilerError(String path, int line, int column) {
        try {
            String normalizedPath = path.replace('\\', '/');
            String workspacePrefix = "D:/WinlatorIDE/";
            File file;
            if (normalizedPath.startsWith(workspacePrefix)) {
                file = new File(editorDirectory, normalizedPath.substring(workspacePrefix.length()));
            }
            else {
                file = new File(projectRoot, normalizedPath);
            }
            file = file.getCanonicalFile();
            if (!file.isFile() || !isWithinProject(file) || !isEditableFile(file)) {
                Toast.makeText(this, R.string.editor_error_file_not_found, Toast.LENGTH_LONG).show();
                return;
            }
            if (!openFiles.contains(file)) openFiles.add(file);
            openFile(file);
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
        String closing = null;
        if (symbol.equals("{")) closing = "}";
        else if (symbol.equals("(")) closing = ")";
        else if (symbol.equals("[")) closing = "]";
        else if (symbol.equals("\"")) closing = "\"";

        Cursor cursor = editor.getCursor();
        int start = Math.min(cursor.getLeft(), cursor.getRight());
        int end = Math.max(cursor.getLeft(), cursor.getRight());
        String selection = editor.getText().subSequence(start, end).toString();
        boolean wrapSelection = end > start && closing != null;

        if (wrapSelection) insertion = insertion + selection + closing;
        else if (end == start && closing != null) insertion += closing;
        editor.getText().replace(start, end, insertion);

        if (wrapSelection) {
            CharPosition selectionStart = editor.getText().getIndexer().getCharPosition(start + symbol.length());
            CharPosition selectionEnd = editor.getText().getIndexer().getCharPosition(start + symbol.length() + selection.length());
            editor.setSelectionRegion(selectionStart.getLine(), selectionStart.getColumn(),
                selectionEnd.getLine(), selectionEnd.getColumn(), true, SelectionChangeEvent.CAUSE_TEXT_MODIFICATION);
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

    private void saveSession() {
        if (sessionPreferences == null) return;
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
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }
}
