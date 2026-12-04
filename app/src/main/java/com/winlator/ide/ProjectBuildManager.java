package com.winlator.ide;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.winlator.core.FileUtils;

public final class ProjectBuildManager {
    private final File editorDirectory;
    private final String windowsEditorDirectory;

    public ProjectBuildManager(File editorDirectory, String windowsEditorDirectory) {
        this.editorDirectory = editorDirectory;
        this.windowsEditorDirectory = windowsEditorDirectory;
    }

    public File prepare(IdeProject project, File activeFile, String runMode) throws IOException {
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
        writeLinkerFlags(new File(internalDirectory, "build_linker_flags.txt"),
            project.getLinkerFlags());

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
        return new File(projectRoot, "build/app.exe");
    }

    private void copyOpenGlRuntime(File projectRoot, File buildDirectory) throws IOException {
        File source = new File(projectRoot, "opengl32.dll");
        if (source.isFile() && !FileUtils.copy(source, new File(buildDirectory, "opengl32.dll"))) {
            throw new IOException("Unable to copy project opengl32.dll beside the executable");
        }
    }

    public void prepareCommand(IdeProject project, File activeFile, String runMode) throws IOException {
        File projectRoot = project.getRootDirectory().getCanonicalFile();
        File editorRoot = editorDirectory.getCanonicalFile();
        String editorPrefix = editorRoot.getPath() + File.separator;
        if (!projectRoot.equals(editorRoot) && !projectRoot.getPath().startsWith(editorPrefix)) {
            throw new IOException("Project directory is outside the Winlator IDE workspace");
        }
        writeCommandFiles(projectRoot, editorRoot, activeFile, runMode,
            project.getEntryPointFile());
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
        writeText(file, linkerFlags == null ? "" : linkerFlags.trim() + "\n");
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
