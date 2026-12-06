package com.winlator.ide;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.winlator.core.FileUtils;

public final class ProjectBuildManager {
    public static final class ExecutionMarkers {
        private final String compileStatus;
        private final boolean compileErrorsDetected;
        private final boolean runStarted;
        private final boolean runFinished;
        private final String runExitCodeText;
        private final Integer runExitCode;
        private final boolean runLogNonEmpty;
        private final boolean executionErrorDetected;

        public ExecutionMarkers(String compileStatus, boolean compileErrorsDetected,
                                boolean runStarted, boolean runFinished,
                                String runExitCodeText, Integer runExitCode,
                                boolean runLogNonEmpty, boolean executionErrorDetected) {
            this.compileStatus = compileStatus;
            this.compileErrorsDetected = compileErrorsDetected;
            this.runStarted = runStarted;
            this.runFinished = runFinished;
            this.runExitCodeText = runExitCodeText;
            this.runExitCode = runExitCode;
            this.runLogNonEmpty = runLogNonEmpty;
            this.executionErrorDetected = executionErrorDetected;
        }

        public String getCompileStatus() {
            return compileStatus;
        }

        public boolean isCompileSuccess() {
            return "SUCCESS".equalsIgnoreCase(compileStatus);
        }

        public boolean isCompileFailed() {
            return "FAILED".equalsIgnoreCase(compileStatus);
        }

        public boolean isCompileRunning() {
            return "RUNNING".equalsIgnoreCase(compileStatus);
        }

        public boolean hasCompileErrorsDetected() {
            return compileErrorsDetected;
        }

        public boolean isRunStarted() {
            return runStarted;
        }

        public boolean isRunFinished() {
            return runFinished;
        }

        public String getRunExitCodeText() {
            return runExitCodeText;
        }

        public Integer getRunExitCode() {
            return runExitCode;
        }

        public boolean isRunLogNonEmpty() {
            return runLogNonEmpty;
        }

        public boolean hasExecutionErrorDetected() {
            return executionErrorDetected;
        }
    }

    public static final class IdeExecutionArtifacts {
        private final File editorDirectory;
        private final File compileErrorsFile;
        private final File compileStatusFile;
        private final File compileLogFile;
        private final File runLogFile;
        private final File runExitCodeFile;
        private final File runStartedFile;
        private final File runFinishedFile;
        private final File runDiagnosticsFile;
        private final File runGuestStatusFile;

        public IdeExecutionArtifacts(File editorDirectory) {
            this.editorDirectory = editorDirectory;
            this.compileErrorsFile = new File(editorDirectory, "compile_errors.txt");
            this.compileStatusFile = new File(editorDirectory, "compile_status.txt");
            this.compileLogFile = new File(editorDirectory, "compile_log.txt");
            this.runLogFile = new File(editorDirectory, "run_log.txt");
            this.runExitCodeFile = new File(editorDirectory, "run_exit_code.txt");
            this.runStartedFile = new File(editorDirectory, "run_started.txt");
            this.runFinishedFile = new File(editorDirectory, "run_finished.txt");
            this.runDiagnosticsFile = new File(editorDirectory, "run_diagnostics.txt");
            this.runGuestStatusFile = new File(editorDirectory, "run_guest_status.txt");
        }

        public File getEditorDirectory() {
            return editorDirectory;
        }

        public File getCompileErrorsFile() {
            return compileErrorsFile;
        }

        public File getCompileStatusFile() {
            return compileStatusFile;
        }

        public File getCompileLogFile() {
            return compileLogFile;
        }

        public File getRunLogFile() {
            return runLogFile;
        }

        public File getRunExitCodeFile() {
            return runExitCodeFile;
        }

        public File getRunStartedFile() {
            return runStartedFile;
        }

        public File getRunFinishedFile() {
            return runFinishedFile;
        }

        public File getRunDiagnosticsFile() {
            return runDiagnosticsFile;
        }

        public File getRunGuestStatusFile() {
            return runGuestStatusFile;
        }

        public boolean clearAll() {
            File[] files = {
                compileErrorsFile, compileStatusFile, compileLogFile,
                runLogFile, runExitCodeFile, runFinishedFile, runStartedFile,
                runGuestStatusFile, runDiagnosticsFile
            };
            for (File artifact : files) {
                if (artifact.exists() && !artifact.delete()) return false;
            }
            return true;
        }

        public ExecutionMarkers readMarkers() throws IOException {
            String compileStatus = compileStatusFile.isFile() ? readText(compileStatusFile).trim() : "";
            boolean compileErrors = hasCompilationErrors(compileStatus);
            boolean runStarted = runStartedFile.isFile();
            boolean runFinished = runFinishedFile.isFile();
            String exitCodeText = runExitCodeFile.isFile() ? readText(runExitCodeFile).trim() : "";
            Integer parsedExitCode = null;
            if (!exitCodeText.isEmpty()) {
                try {
                    parsedExitCode = Integer.parseInt(exitCodeText);
                }
                catch (NumberFormatException ignored) {}
            }
            boolean runLogNonEmpty = runLogFile.isFile() && runLogFile.length() > 0;
            boolean executionError = hasExecutionErrors(exitCodeText);
            return new ExecutionMarkers(
                compileStatus, compileErrors, runStarted, runFinished,
                exitCodeText, parsedExitCode, runLogNonEmpty, executionError);
        }

        private boolean hasCompilationErrors(String compileStatus) throws IOException {
            if ("FAILED".equalsIgnoreCase(compileStatus) || "RUNNING".equalsIgnoreCase(compileStatus)) {
                return true;
            }
            if ("SUCCESS".equalsIgnoreCase(compileStatus)) return false;

            File errorFile = compileLogFile.isFile() ? compileLogFile : compileErrorsFile;
            if (!errorFile.isFile()) return false;
            String errors = readText(errorFile).toLowerCase(Locale.ROOT);
            return errors.contains("[error]") || errors.contains("[build failed]") ||
                errors.contains("error:") || errors.contains("fatal error:") ||
                errors.contains("undefined reference");
        }

        private boolean hasExecutionErrors(String exitCodeText) throws IOException {
            if (!exitCodeText.isEmpty() && !"0".equals(exitCodeText)) return true;
            if (!runLogFile.isFile()) return false;
            String output = readText(runLogFile).toLowerCase(Locale.ROOT);
            return output.contains("glfw: error:") || output.contains("failed to initialize window") ||
                output.contains("wgl: failed to set pixel format") || output.contains("invalid window handle");
        }
    }

    public static final class BuildPreparationResult {
        private final File outputBinary;
        private final boolean nativeBuild;
        private final String runMode;
        private final ProcessExecutionHandle.GuestRole initialGuestRole;
        private final String initialGuestExecutable;
        private final String targetGuestExecutable;
        private final IdeExecutionArtifacts artifacts;

        public BuildPreparationResult(File outputBinary, boolean nativeBuild, String runMode,
                                      ProcessExecutionHandle.GuestRole initialGuestRole,
                                      String initialGuestExecutable, String targetGuestExecutable,
                                      IdeExecutionArtifacts artifacts) {
            this.outputBinary = outputBinary;
            this.nativeBuild = nativeBuild;
            this.runMode = runMode;
            this.initialGuestRole = initialGuestRole;
            this.initialGuestExecutable = initialGuestExecutable;
            this.targetGuestExecutable = targetGuestExecutable;
            this.artifacts = artifacts;
        }

        public File getOutputBinary() {
            return outputBinary;
        }

        public boolean isNativeBuild() {
            return nativeBuild;
        }

        public String getRunMode() {
            return runMode;
        }

        public ProcessExecutionHandle.GuestRole getInitialGuestRole() {
            return initialGuestRole;
        }

        public String getInitialGuestExecutable() {
            return initialGuestExecutable;
        }

        public String getTargetGuestExecutable() {
            return targetGuestExecutable;
        }

        public IdeExecutionArtifacts getArtifacts() {
            return artifacts;
        }
    }

    private final File editorDirectory;
    private final String windowsEditorDirectory;

    public ProjectBuildManager(File editorDirectory, String windowsEditorDirectory) {
        this.editorDirectory = editorDirectory;
        this.windowsEditorDirectory = windowsEditorDirectory;
    }

    public IdeExecutionArtifacts getExecutionArtifacts() {
        return new IdeExecutionArtifacts(editorDirectory);
    }

    public File prepare(IdeProject project, File activeFile, String runMode) throws IOException {
        return prepareExecution(project, activeFile, runMode).getOutputBinary();
    }

    public BuildPreparationResult prepareExecution(IdeProject project, File activeFile, String runMode) throws IOException {
        File projectRoot = project.getRootDirectory().getCanonicalFile();
        File editorRoot = editorDirectory.getCanonicalFile();
        String editorPrefix = editorRoot.getPath() + File.separator;
        if (!projectRoot.equals(editorRoot) && !projectRoot.getPath().startsWith(editorPrefix)) {
            throw new IOException("Project directory is outside the Winlator IDE workspace");
        }

        File buildDirectory = new File(projectRoot, "build");
        File internalDirectory = new File(buildDirectory, ".winlator");
        if (!internalDirectory.isDirectory() && !internalDirectory.mkdirs()) {
            throw new IOException("Unable to create project build directory");
        }
        copyOpenGlRuntime(projectRoot, buildDirectory);
        copyProjectResources(projectRoot, buildDirectory);

        ArrayList<File> sources = collectSources(project);
        if (sources.isEmpty()) throw new IOException("No C or C++ source files were found in this project");
        File entryPoint = project.getEntryPointFile();
        if (entryPoint == null || !entryPoint.isFile()) {
            throw new IOException("The project's entry point does not exist");
        }

        String compilerFlags = project.getCompilerFlags();
        if (compilerFlags.trim().isEmpty()) compilerFlags = "-std=c++17 -O2";
        String cCompilerFlags = compilerFlags.replaceAll(
            "(?i)(^|\\s)-std=(?:gnu\\+\\+|c\\+\\+)\\S*", " ").trim();
        writeCompilerFlags(new File(internalDirectory, "build_flags.txt"), project,
            compilerFlags);
        writeCompilerFlags(new File(internalDirectory, "build_c_flags.txt"), project,
            cCompilerFlags);
        String linkerFlags = project.getLinkerFlags();
        if (linkerFlags.trim().isEmpty() && IdeProject.TYPE_RAYLIB.equals(project.getProjectType())) {
            linkerFlags = "-L. -lraylib -lopengl32 -lgdi32 -lwinmm";
        }
        writeLinkerFlags(new File(internalDirectory, "build_linker_flags.txt"), linkerFlags);

        File objectsResponse = new File(internalDirectory, "build_objects.txt");
        StringBuilder compileCommands = new StringBuilder("@echo off\r\n");
        StringBuilder objectArguments = new StringBuilder();
        for (File source : sources) {
            String relativeSource = relativePath(projectRoot, source);
            String objectRelative = "build/.winlator/objects/" + relativeSource + ".o";
            if (relativeSource.contains("%") || relativeSource.contains("\"")) {
                throw new IOException("Source paths containing percent signs or quotes cannot be compiled");
            }
            File objectFile = new File(projectRoot, objectRelative);
            File objectParent = objectFile.getParentFile();
            if (!objectParent.isDirectory() && !objectParent.mkdirs()) {
                throw new IOException("Unable to create object output directory");
            }
            String windowsSource = toWindowsRelativePath(relativeSource);
            String windowsObject = toWindowsRelativePath(objectRelative);
            boolean cSource = source.getName().toLowerCase(Locale.ROOT).endsWith(".c");
            String responseFile = cSource
                ? "build\\.winlator\\build_c_flags.txt"
                : "build\\.winlator\\build_flags.txt";
            String compiler = cSource ? "%COMPILER_GCC%" : "%COMPILER_GXX%";
            compileCommands.append('"').append(compiler).append("\" @")
                .append(responseFile).append(" -c \"").append(windowsSource)
                .append("\" -o \"").append(windowsObject)
                .append("\" >> \"").append(windowsEditorDirectory)
                .append("\\compile_log.txt\" 2>&1\r\n")
                .append("if errorlevel 1 exit /b 1\r\n");
            objectArguments.append(responseQuote(objectRelative)).append('\n');
        }
        writeText(new File(internalDirectory, "compile_sources.bat"), compileCommands.toString());
        writeText(objectsResponse, objectArguments.toString());
        writeText(new File(internalDirectory, "build_sources.txt"),
            sourcesToText(projectRoot, sources));

        File entryForLog = activeFile != null && isInside(projectRoot, activeFile)
            && isSourceFile(activeFile) ? activeFile : entryPoint;
        writeCommandFiles(projectRoot, editorRoot, entryForLog, runMode, entryPoint);
        File outputBinary = new File(projectRoot, "build/app.exe");
        boolean allCSources = true;
        for (File source : sources) {
            if (!source.getName().toLowerCase(Locale.ROOT).endsWith(".c")) {
                allCSources = false;
                break;
            }
        }
        ProcessExecutionHandle.GuestRole initialRole = allCSources
            ? ProcessExecutionHandle.GuestRole.COMPILER_C
            : ProcessExecutionHandle.GuestRole.COMPILER_CPP;
        String initialExecutable = allCSources ? "gcc.exe" : "g++.exe";
        return new BuildPreparationResult(
            outputBinary, true, runMode, initialRole, initialExecutable, "app.exe",
            getExecutionArtifacts());
    }

    private void copyOpenGlRuntime(File projectRoot, File buildDirectory) throws IOException {
        File source = new File(projectRoot, "opengl32.dll");
        if (source.isFile() && !FileUtils.copy(source, new File(buildDirectory, "opengl32.dll"))) {
            throw new IOException("Unable to copy project opengl32.dll beside the executable");
        }
    }

    private void copyProjectResources(File projectRoot, File buildDirectory) throws IOException {
        Set<String> visitedDirectories = new HashSet<>();
        for (String directoryName : new String[]{"assets", "resources", "res", "data"}) {
            File source = new File(projectRoot, directoryName);
            if (!source.exists()) continue;
            if (!source.isDirectory()) {
                throw new IOException("Project resource path is not a directory: " + directoryName);
            }
            copyResourceDirectory(projectRoot, source, new File(buildDirectory, directoryName),
                visitedDirectories);
        }
    }

    private void copyResourceDirectory(File projectRoot, File sourceDirectory,
                                       File destinationDirectory, Set<String> visitedDirectories)
        throws IOException {
        File canonicalRoot = projectRoot.getCanonicalFile();
        File canonicalSource = sourceDirectory.getCanonicalFile();
        File canonicalBuild = new File(projectRoot, "build").getCanonicalFile();
        String rootPath = canonicalRoot.getPath();
        String sourcePath = canonicalSource.getPath();
        String buildPath = canonicalBuild.getPath();
        if (!sourcePath.startsWith(rootPath + File.separator) ||
            sourcePath.equals(buildPath) || sourcePath.startsWith(buildPath + File.separator)) {
            throw new IOException("Project resource directory resolves outside the source tree: " +
                sourceDirectory);
        }
        if (!visitedDirectories.add(sourcePath)) {
            throw new IOException("Cyclic or duplicate project resource directory: " + sourceDirectory);
        }
        if (!destinationDirectory.isDirectory() &&
            !destinationDirectory.mkdirs() && !destinationDirectory.isDirectory()) {
            throw new IOException("Unable to create build resource directory: " + destinationDirectory);
        }

        File[] children = sourceDirectory.listFiles();
        if (children == null) {
            throw new IOException("Unable to read project resource directory: " + sourceDirectory);
        }
        Arrays.sort(children, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File child : children) {
            File destination = new File(destinationDirectory, child.getName());
            if (child.isDirectory()) {
                copyResourceDirectory(projectRoot, child, destination, visitedDirectories);
            }
            else if (child.isFile()) {
                if (!FileUtils.copy(child, destination)) {
                    throw new IOException("Unable to copy project resource: " + child);
                }
            }
            else {
                throw new IOException("Unsupported project resource: " + child);
            }
        }
    }

    public void prepareCommand(IdeProject project, File activeFile, String runMode) throws IOException {
        prepareCommandExecution(project, activeFile, runMode);
    }

    public BuildPreparationResult prepareCommandExecution(IdeProject project, File activeFile, String runMode) throws IOException {
        File projectRoot = project.getRootDirectory().getCanonicalFile();
        File editorRoot = editorDirectory.getCanonicalFile();
        String editorPrefix = editorRoot.getPath() + File.separator;
        if (!projectRoot.equals(editorRoot) && !projectRoot.getPath().startsWith(editorPrefix)) {
            throw new IOException("Project directory is outside the Winlator IDE workspace");
        }
        writeCommandFiles(projectRoot, editorRoot, activeFile, runMode,
            project.getEntryPointFile());
        boolean isPowerShell = activeFile != null &&
            activeFile.getName().toLowerCase(Locale.ROOT).endsWith(".ps1");
        ProcessExecutionHandle.GuestRole guestRole = isPowerShell
            ? ProcessExecutionHandle.GuestRole.POWERSHELL_SCRIPT
            : ProcessExecutionHandle.GuestRole.BATCH_SCRIPT;
        String executable = isPowerShell ? "powershell.exe" : "cmd.exe";
        return new BuildPreparationResult(
            null, false, runMode, guestRole, executable, executable, getExecutionArtifacts());
    }

    public void ensureBuildScript() throws IOException {
        String root = windowsEditorDirectory;
        String script = "@echo off\r\n" +
            "title Winlator IDE - TDM-GCC 9.2.0 64-bit\r\n" +
            "cd /d \"" + root + "\"\r\n" +
            "set \"SOURCE_FILE=%~1\"\r\n" +
            "set \"RUN_MODE=%~2\"\r\n" +
            "set \"PROJECT_DIR=%~3\"\r\n" +
            "set \"BUILD_RESULT=1\"\r\n" +
            "set \"PROJECT_PUSHED=\"\r\n" +
            "if \"%PROJECT_DIR%\"==\"\" set \"PROJECT_DIR=" + root + "\"\r\n" +
            "if exist \"compile_errors.txt\" del /q \"compile_errors.txt\"\r\n" +
            "if exist \"compile_status.txt\" del /q \"compile_status.txt\"\r\n" +
            "if exist \"compile_log.txt\" del /q \"compile_log.txt\"\r\n" +
            "if exist \"run_log.txt\" del /q \"run_log.txt\"\r\n" +
            "if exist \"run_exit_code.txt\" del /q \"run_exit_code.txt\"\r\n" +
            "if exist \"run_started.txt\" del /q \"run_started.txt\"\r\n" +
            "if exist \"run_finished.txt\" del /q \"run_finished.txt\"\r\n" +
            "echo [Winlator IDE] Working dir: " + root + ">\"compile_log.txt\"\r\n" +
            "echo [Winlator IDE] Raw arg1: \"%~1\">>\"compile_log.txt\"\r\n" +
            "echo [Winlator IDE] Raw arg2: \"%~2\">>\"compile_log.txt\"\r\n" +
            "echo [Winlator IDE] Raw arg3: \"%~3\">>\"compile_log.txt\"\r\n" +
            "echo [Winlator IDE] Project dir: %PROJECT_DIR%>>\"compile_log.txt\"\r\n" +
            "echo RUNNING>\"compile_status.txt\"\r\n" +
            "set \"COMPILER_BIN=" + root + "\\compiler\\TDM-GCC-64\\bin\\\"\r\n" +
            "if not exist \"%COMPILER_BIN%g++.exe\" (\r\n" +
            "    for /r \"" + root + "\\compiler\" %%F in (g++.exe) do set \"COMPILER_BIN=%%~dpF\"\r\n" +
            ")\r\n" +
            "set \"COMPILER_GCC=%COMPILER_BIN%gcc.exe\"\r\n" +
            "set \"COMPILER_GXX=%COMPILER_BIN%g++.exe\"\r\n" +
            "set \"PATH=%COMPILER_BIN%;%PATH%\"\r\n" +
            "echo [Winlator IDE] Compiler bin: %COMPILER_BIN%>>\"compile_log.txt\"\r\n" +
            "if \"%SOURCE_FILE%\"==\"\" (\r\n" +
            "    echo [ERROR] No source file was specified.>>\"compile_log.txt\"\r\n" +
            "    goto compile_error\r\n" +
            ")\r\n" +
            "pushd \"%PROJECT_DIR%\"\r\n" +
            "if errorlevel 1 (\r\n" +
            "    echo [ERROR] Project directory was not found: %PROJECT_DIR%>>\"" + root + "\\compile_log.txt\"\r\n" +
            "    goto compile_error\r\n" +
            ")\r\n" +
            "set \"PROJECT_PUSHED=1\"\r\n" +
            "if not exist \"%SOURCE_FILE%\" (\r\n" +
            "    echo [ERROR] Source file was not found: \"%SOURCE_FILE%\">>\"" + root + "\\compile_log.txt\"\r\n" +
            "    goto compile_error\r\n" +
            ")\r\n" +
            "echo [Winlator IDE] Building \"%SOURCE_FILE%\">>\"" + root + "\\compile_log.txt\"\r\n" +
            "for %%F in (\"%SOURCE_FILE%\") do set \"EXT=%%~xF\"\r\n" +
            "if /I \"%EXT%\"==\".bat\" goto run_batch\r\n" +
            "if /I \"%EXT%\"==\".ps1\" goto run_powershell\r\n" +
            "if not exist \"build\\.winlator\\compile_sources.bat\" (\r\n" +
            "    echo [ERROR] Project build files are missing. Rebuild the project from the IDE.>>\"" + root + "\\compile_log.txt\"\r\n" +
            "    goto compile_error\r\n" +
            ")\r\n" +
            "if not exist \"build\" mkdir \"build\"\r\n" +
            "if exist \"build\\app.exe\" del /q \"build\\app.exe\"\r\n" +
            "call \"build\\.winlator\\compile_sources.bat\"\r\n" +
            "if errorlevel 1 goto compile_error\r\n" +
            "\"%COMPILER_GXX%\" @build\\.winlator\\build_objects.txt @build\\.winlator\\build_linker_flags.txt -o \"build\\app.exe\" >> \"" + root + "\\compile_log.txt\" 2>&1\r\n" +
            "if errorlevel 1 goto compile_error\r\n" +
            "echo SUCCESS>\"" + root + "\\compile_status.txt\"\r\n" +
            "echo [BUILD SUCCEEDED]>>\"" + root + "\\compile_log.txt\"\r\n" +
            "set \"BUILD_RESULT=0\"\r\n" +
            "if /I \"%RUN_MODE%\"==\"build-only\" goto finish\r\n" +
            "echo started>\"" + root + "\\run_started.txt\"\r\n" +
            "if /I \"%RUN_MODE%\"==\"cli\" goto run_cli\r\n" +
            "\"build\\app.exe\" > \"" + root + "\\run_log.txt\" 2>&1\r\n" +
            "goto report_exit\r\n" +
            "\r\n" +
            ":run_cli\r\n" +
            "\"build\\app.exe\" > \"" + root + "\\run_log.txt\" 2>&1\r\n" +
            "\r\n" +
            ":report_exit\r\n" +
            "set \"EXIT_CODE=%errorlevel%\"\r\n" +
            "echo Program exited with code: %EXIT_CODE%>>\"" + root + "\\run_log.txt\"\r\n" +
            "echo %EXIT_CODE%>\"" + root + "\\run_exit_code.txt\"\r\n" +
            "goto finish\r\n" +
            "\r\n" +
            ":run_batch\r\n" +
            "echo SUCCESS>\"" + root + "\\compile_status.txt\"\r\n" +
            "if /I \"%RUN_MODE%\"==\"cli\" goto run_batch_cli\r\n" +
            "call \"%SOURCE_FILE%\"\r\n" +
            "goto run_batch_result\r\n" +
            ":run_batch_cli\r\n" +
            "call \"%SOURCE_FILE%\" > \"" + root + "\\run_log.txt\" 2>&1\r\n" +
            ":run_batch_result\r\n" +
            "set \"EXIT_CODE=%errorlevel%\"\r\n" +
            "echo Program exited with code: %EXIT_CODE%>>\"" + root + "\\run_log.txt\"\r\n" +
            "echo %EXIT_CODE%>\"" + root + "\\run_exit_code.txt\"\r\n" +
            "set \"BUILD_RESULT=0\"\r\n" +
            "goto finish\r\n" +
            "\r\n" +
            ":run_powershell\r\n" +
            "echo SUCCESS>\"" + root + "\\compile_status.txt\"\r\n" +
            "powershell -NoProfile -ExecutionPolicy Bypass -File \"%SOURCE_FILE%\" > \"" + root + "\\run_log.txt\" 2>&1\r\n" +
            "set \"EXIT_CODE=%errorlevel%\"\r\n" +
            "echo Program exited with code: %EXIT_CODE%>>\"" + root + "\\run_log.txt\"\r\n" +
            "echo %EXIT_CODE%>\"" + root + "\\run_exit_code.txt\"\r\n" +
            "set \"BUILD_RESULT=0\"\r\n" +
            "goto finish\r\n" +
            "\r\n" +
            ":compile_error\r\n" +
            "echo FAILED>\"" + root + "\\compile_status.txt\"\r\n" +
            "echo [BUILD FAILED]>>\"" + root + "\\compile_log.txt\"\r\n" +
            "copy /y \"" + root + "\\compile_log.txt\" \"" + root + "\\compile_errors.txt\" >nul\r\n" +
            "type \"" + root + "\\compile_log.txt\"\r\n" +
            "set \"BUILD_RESULT=1\"\r\n" +
            "goto finish\r\n" +
            "\r\n" +
            ":finish\r\n" +
            "if exist \"" + root + "\\run_started.txt\" echo done>\"" + root + "\\run_finished.txt\"\r\n" +
            "if defined PROJECT_PUSHED popd\r\n" +
            "exit /b %BUILD_RESULT%\r\n";
        writeText(new File(editorDirectory, "build_and_run.bat"), script);
    }

    private void writeCommandFiles(File projectRoot, File editorRoot, File activeFile,
                                   String runMode, File entryPoint) throws IOException {
        String windowsProjectDirectory = toWindowsProjectDirectory(editorRoot, projectRoot);
        File entryForLog = activeFile != null && isInside(projectRoot, activeFile)
            ? activeFile : entryPoint;
        if (entryForLog == null || !entryForLog.isFile()) {
            throw new IOException("The project's selected source file does not exist");
        }
        String sourceArgument = toWindowsRelativePath(relativePath(projectRoot, entryForLog));
        if (sourceArgument.contains("%") || sourceArgument.contains("\"")) {
            throw new IOException("Source paths containing percent signs or quotes cannot be passed to the build script");
        }
        String projectArgument = windowsProjectDirectory;
        if (projectArgument.contains("%") || projectArgument.contains("\"")) {
            throw new IOException("The project path contains unsupported command characters");
        }

        String launcher = "@echo off\r\n" +
            "call \"" + windowsEditorDirectory + "\\build_and_run.bat\" \"" +
            sourceArgument + "\" \"" + runMode + "\" \"" + projectArgument + "\"\r\n" +
            "exit /b %errorlevel%\r\n";
        writeText(new File(editorDirectory, "ide_run.bat"), launcher);
        writeRunProgramScript(windowsProjectDirectory);
    }

    private ArrayList<File> collectSources(IdeProject project) throws IOException {
        ArrayList<File> sources = new ArrayList<>();
        File root = project.getRootDirectory().getCanonicalFile();
        if (project.isCompileAllCpp()) collectSources(root, root, sources);
        else {
            File entryPoint = project.getEntryPointFile();
            if (entryPoint != null && isSourceFile(entryPoint)) sources.add(entryPoint);
        }

        File entryPoint = project.getEntryPointFile();
        if (entryPoint != null && isSourceFile(entryPoint) && !sources.contains(entryPoint)) {
            sources.add(entryPoint);
        }
        sources.sort(Comparator.comparing(File::getAbsolutePath, String.CASE_INSENSITIVE_ORDER));
        if (entryPoint != null && sources.remove(entryPoint)) sources.add(0, entryPoint);
        return sources;
    }

    private void collectSources(File root, File directory, ArrayList<File> sources) throws IOException {
        File[] children = directory.listFiles();
        if (children == null) throw new IOException("Unable to read project source directory: " + directory);
        Arrays.sort(children, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File child : children) {
            if (child.isDirectory()) {
                if (!isIgnoredDirectory(child.getName())) collectSources(root, child, sources);
            }
            else if (isSourceFile(child)) sources.add(child);
        }
    }

    private void writeCompilerFlags(File file, IdeProject project, String compilerFlags) throws IOException {
        StringBuilder flags = new StringBuilder();
        if (!compilerFlags.trim().isEmpty()) flags.append(compilerFlags.trim()).append('\n');
        File root = project.getRootDirectory().getCanonicalFile();
        for (String includeDirectory : project.getIncludeDirs()) {
            File directory = new File(root, includeDirectory).getCanonicalFile();
            if (!isInside(root, directory)) {
                throw new IOException("Include directory is outside the project: " + includeDirectory);
            }
            flags.append("-I\n").append(responseQuote(relativePath(root, directory))).append('\n');
        }
        writeText(file, flags.toString());
    }

    private void writeLinkerFlags(File file, String linkerFlags) throws IOException {
        writeText(file, linkerFlags == null ? "" : linkerFlags.trim().replace('\\', '/') + "\n");
    }

    private void writeRunProgramScript(String windowsProjectDirectory) throws IOException {
        String root = windowsEditorDirectory;
        String script = "@echo off\r\n" +
            "echo started>\"" + root + "\\run_started.txt\"\r\n" +
            "cd /d \"" + windowsProjectDirectory + "\"\r\n" +
            "if exist \"" + root + "\\run_finished.txt\" del /q \"" + root + "\\run_finished.txt\"\r\n" +
            "if exist \"" + root + "\\run_exit_code.txt\" del /q \"" + root + "\\run_exit_code.txt\"\r\n" +
            "if exist \"" + root + "\\run_log.txt\" del /q \"" + root + "\\run_log.txt\"\r\n" +
            "if not exist \"build\\app.exe\" (\r\n" +
            "    echo [ERROR] build\\app.exe was not found.>\"" + root + "\\run_log.txt\"\r\n" +
            "    echo 1 >\"" + root + "\\run_exit_code.txt\"\r\n" +
            "    goto finished\r\n" +
            ")\r\n" +
            "\"build\\app.exe\" > \"" + root + "\\run_log.txt\" 2>&1\r\n" +
            "set \"EXIT_CODE=%errorlevel%\"\r\n" +
            "echo Program exited with code: %EXIT_CODE%>>\"" + root + "\\run_log.txt\"\r\n" +
            "echo %EXIT_CODE%>\"" + root + "\\run_exit_code.txt\"\r\n" +
            ":finished\r\n" +
            "echo done>\"" + root + "\\run_finished.txt\"\r\n";
        writeText(new File(editorDirectory, "run_program.bat"), script);
    }

    private String toWindowsProjectDirectory(File editorRoot, File projectRoot) throws IOException {
        if (editorRoot.equals(projectRoot)) return windowsEditorDirectory;
        String relative = relativePath(editorRoot, projectRoot);
        return windowsEditorDirectory + "\\" + toWindowsRelativePath(relative);
    }

    private String relativePath(File root, File file) throws IOException {
        String rootPath = root.getCanonicalPath();
        String filePath = file.getCanonicalPath();
        if (filePath.equals(rootPath)) return "";
        if (!filePath.startsWith(rootPath + File.separator)) {
            throw new IOException("Path is outside the project: " + file);
        }
        return root.toURI().relativize(file.toURI()).getPath();
    }

    private boolean isInside(File root, File file) throws IOException {
        String rootPath = root.getCanonicalPath();
        String filePath = file.getCanonicalPath();
        return filePath.equals(rootPath) || filePath.startsWith(rootPath + File.separator);
    }

    private boolean isSourceFile(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".cpp") || name.endsWith(".cc") ||
            name.endsWith(".cxx") || name.endsWith(".c");
    }

    private boolean isIgnoredDirectory(String name) {
        String lowerName = name.toLowerCase(Locale.ROOT);
        return lowerName.equals(".git") || lowerName.equals(".vs") ||
            lowerName.equals(".idea") || lowerName.equals("build") ||
            lowerName.equals("compiler") || lowerName.equals("projects") ||
            lowerName.startsWith(".import-") || lowerName.startsWith("cmake-build-");
    }

    private String sourcesToText(File root, List<File> sources) throws IOException {
        StringBuilder text = new StringBuilder();
        for (File source : sources) text.append(relativePath(root, source)).append('\n');
        return text.toString();
    }

    private String toWindowsRelativePath(String path) {
        return path.replace('/', '\\');
    }

    private String responseQuote(String argument) {
        if (argument.indexOf(' ') < 0 && argument.indexOf('\t') < 0 && argument.indexOf('"') < 0) {
            return argument;
        }
        return "\"" + argument.replace("\"", "\\\"") + "\"";
    }

    private static String readText(File file) throws IOException {
        StringBuilder text = new StringBuilder();
        try (InputStreamReader reader = new InputStreamReader(
            new FileInputStream(file), StandardCharsets.UTF_8)) {
            char[] buffer = new char[4096];
            int count;
            while ((count = reader.read(buffer)) != -1) text.append(buffer, 0, count);
        }
        return text.toString();
    }

    private void writeText(File file, String text) throws IOException {
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Unable to create directory: " + parent);
        }
        try (OutputStreamWriter writer = new OutputStreamWriter(
            new FileOutputStream(file), StandardCharsets.UTF_8)) {
            writer.write(text);
        }
    }
}
