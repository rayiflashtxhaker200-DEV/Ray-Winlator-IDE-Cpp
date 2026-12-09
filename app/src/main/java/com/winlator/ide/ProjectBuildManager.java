package com.winlator.ide;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Plans and prepares incremental C/C++ builds, resource synchronization, and script execution.
 */
public final class ProjectBuildManager {
    public static final class CompileUnit {
        public final File sourceFile;
        public final File objectFile;
        public final String relativeSource;
        public final String objectRelative;
        public final String windowsSource;
        public final String windowsObject;
        public final String windowsDep;
        public final boolean cSource;
        public final boolean needsCompile;

        CompileUnit(File sourceFile, File objectFile, String relativeSource, String objectRelative,
                    String windowsSource, String windowsObject, String windowsDep,
                    boolean cSource, boolean needsCompile) {
            this.sourceFile = sourceFile;
            this.objectFile = objectFile;
            this.relativeSource = relativeSource;
            this.objectRelative = objectRelative;
            this.windowsSource = windowsSource;
            this.windowsObject = windowsObject;
            this.windowsDep = windowsDep;
            this.cSource = cSource;
            this.needsCompile = needsCompile;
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
        private final int compiledUnitCount;
        private final int skippedUnitCount;
        private final boolean runningExistingBuild;
        private final boolean executableOutdated;

        public BuildPreparationResult(File outputBinary, boolean nativeBuild, String runMode,
                                      ProcessExecutionHandle.GuestRole initialGuestRole,
                                      String initialGuestExecutable, String targetGuestExecutable,
                                      IdeExecutionArtifacts artifacts) {
            this(outputBinary, nativeBuild, runMode, initialGuestRole,
                initialGuestExecutable, targetGuestExecutable, artifacts, 0, 0, false);
        }

        public BuildPreparationResult(File outputBinary, boolean nativeBuild, String runMode,
                                      ProcessExecutionHandle.GuestRole initialGuestRole,
                                      String initialGuestExecutable, String targetGuestExecutable,
                                      IdeExecutionArtifacts artifacts,
                                      int compiledUnitCount, int skippedUnitCount) {
            this(outputBinary, nativeBuild, runMode, initialGuestRole,
                initialGuestExecutable, targetGuestExecutable, artifacts,
                compiledUnitCount, skippedUnitCount, false);
        }

        public BuildPreparationResult(File outputBinary, boolean nativeBuild, String runMode,
                                      ProcessExecutionHandle.GuestRole initialGuestRole,
                                      String initialGuestExecutable, String targetGuestExecutable,
                                      IdeExecutionArtifacts artifacts,
                                      int compiledUnitCount, int skippedUnitCount,
                                      boolean runningExistingBuild) {
            this(outputBinary, nativeBuild, runMode, initialGuestRole,
                initialGuestExecutable, targetGuestExecutable, artifacts,
                compiledUnitCount, skippedUnitCount, runningExistingBuild, false);
        }

        public BuildPreparationResult(File outputBinary, boolean nativeBuild, String runMode,
                                      ProcessExecutionHandle.GuestRole initialGuestRole,
                                      String initialGuestExecutable, String targetGuestExecutable,
                                      IdeExecutionArtifacts artifacts,
                                      int compiledUnitCount, int skippedUnitCount,
                                      boolean runningExistingBuild, boolean executableOutdated) {
            this.outputBinary = outputBinary;
            this.nativeBuild = nativeBuild;
            this.runMode = runMode;
            this.initialGuestRole = initialGuestRole;
            this.initialGuestExecutable = initialGuestExecutable;
            this.targetGuestExecutable = targetGuestExecutable;
            this.artifacts = artifacts;
            this.compiledUnitCount = compiledUnitCount;
            this.skippedUnitCount = skippedUnitCount;
            this.runningExistingBuild = runningExistingBuild;
            this.executableOutdated = executableOutdated;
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

        public int getCompiledUnitCount() {
            return compiledUnitCount;
        }

        public int getSkippedUnitCount() {
            return skippedUnitCount;
        }

        public boolean isRunningExistingBuild() {
            return runningExistingBuild;
        }

        public boolean isExecutableOutdated() {
            return executableOutdated;
        }
    }

    private static final long TIMESTAMP_TOLERANCE_MS = 1000L;

    private final File editorDirectory;
    private final String windowsEditorDirectory;
    private final BuildScriptGenerator scriptGenerator;

    public ProjectBuildManager(File editorDirectory, String windowsEditorDirectory) {
        this.editorDirectory = editorDirectory;
        this.windowsEditorDirectory = windowsEditorDirectory;
        this.scriptGenerator = new BuildScriptGenerator(editorDirectory, windowsEditorDirectory);
    }

    public IdeExecutionArtifacts getExecutionArtifacts() {
        return new IdeExecutionArtifacts(editorDirectory);
    }

    public void ensureBuildScript() throws IOException {
        scriptGenerator.ensureBuildScript();
    }

    public boolean cleanBuild(IdeProject project) throws IOException {
        if (project == null) return false;
        File projectRoot = project.getRootDirectory().getCanonicalFile();
        File buildDirectory = new File(projectRoot, "build");
        if (!buildDirectory.exists()) return true;

        boolean ok = true;
        File appExe = new File(buildDirectory, "app.exe");
        if (appExe.exists() && !appExe.delete()) ok = false;

        File internalDir = new File(buildDirectory, ".winlator");
        File objectsDir = new File(internalDir, "objects");
        if (objectsDir.exists() && !deleteRecursively(objectsDir)) ok = false;
        File depsDir = new File(internalDir, "deps");
        if (depsDir.exists() && !deleteRecursively(depsDir)) ok = false;

        for (String name : new String[]{
            "build_fingerprint.txt", "skip_link.flag", "compile_sources.bat",
            "build_objects.txt", "build_flags.txt", "build_c_flags.txt", "build_linker_flags.txt"
        }) {
            File file = new File(internalDir, name);
            if (file.exists() && !file.delete()) ok = false;
        }
        return ok;
    }

    public File prepare(IdeProject project, File activeFile, String runMode) throws IOException {
        return prepareExecution(project, activeFile, runMode).getOutputBinary();
    }

    public BuildPreparationResult prepareExecution(IdeProject project, File activeFile, String runMode)
        throws IOException {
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
        String cCompilerFlags = sanitizeCCompilerFlags(compilerFlags);
        BuildScriptGenerator.writeText(
            new File(internalDirectory, "build_flags.txt"),
            buildCompilerFlagsText(project, compilerFlags));
        BuildScriptGenerator.writeText(
            new File(internalDirectory, "build_c_flags.txt"),
            buildCompilerFlagsText(project, cCompilerFlags));

        String linkerFlags = project.getLinkerFlags();
        if (linkerFlags.trim().isEmpty() && IdeProject.TYPE_RAYLIB.equals(project.getProjectType())) {
            linkerFlags = "-L. -lraylib -lopengl32 -lgdi32 -lwinmm";
        }
        BuildScriptGenerator.writeText(
            new File(internalDirectory, "build_linker_flags.txt"),
            linkerFlags == null ? "" : linkerFlags.trim().replace('\\', '/') + "\n");

        String fingerprint = computeBuildFingerprint(
            projectRoot, project, compilerFlags, cCompilerFlags, linkerFlags, sources);
        File fingerprintFile = new File(internalDirectory, "build_fingerprint.txt");
        boolean fingerprintMatches = fingerprintFile.isFile() &&
            fingerprint.equals(readText(fingerprintFile).trim());
        long newestHeaderTimestamp = findNewestHeaderTimestamp(projectRoot);

        ArrayList<CompileUnit> units = new ArrayList<>();
        int compiledCount = 0;
        int skippedCount = 0;
        long newestObjectTimestamp = 0L;
        for (File source : sources) {
            String relativeSource = relativePath(projectRoot, source);
            if (relativeSource.contains("%") || relativeSource.contains("\"")) {
                throw new IOException("Source paths containing percent signs or quotes cannot be compiled");
            }
            String objectRelative = "build/.winlator/objects/" + relativeSource + ".o";
            File objectFile = new File(projectRoot, objectRelative);
            File objectParent = objectFile.getParentFile();
            if (objectParent != null && !objectParent.isDirectory() && !objectParent.mkdirs()) {
                throw new IOException("Unable to create object output directory");
            }

            String depRelative = "build/.winlator/deps/" + relativeSource + ".d";
            File depFile = new File(projectRoot, depRelative);
            File depParent = depFile.getParentFile();
            if (depParent != null && !depParent.isDirectory() && !depParent.mkdirs()) {
                throw new IOException("Unable to create dependency output directory");
            }

            boolean cSource = source.getName().toLowerCase(Locale.ROOT).endsWith(".c");
            boolean upToDate = fingerprintMatches && isObjectUpToDate(
                projectRoot, source, objectFile, depFile, newestHeaderTimestamp);
            if (upToDate) {
                skippedCount++;
                newestObjectTimestamp = Math.max(newestObjectTimestamp, objectFile.lastModified());
            }
            else {
                compiledCount++;
            }

            units.add(new CompileUnit(
                source,
                objectFile,
                relativeSource,
                objectRelative,
                toWindowsRelativePath(relativeSource),
                toWindowsRelativePath(objectRelative),
                toWindowsRelativePath(depRelative),
                cSource,
                !upToDate));
        }

        BuildScriptGenerator.writeText(fingerprintFile, fingerprint + "\n");
        scriptGenerator.writeCompileSourcesScript(internalDirectory, units);
        BuildScriptGenerator.writeText(
            new File(internalDirectory, "build_sources.txt"),
            sourcesToText(projectRoot, sources));

        File outputBinary = new File(projectRoot, "build/app.exe");
        File skipBuildFlag = new File(internalDirectory, "skip_build.flag");
        boolean runExistingBuild = !"build-only".equalsIgnoreCase(runMode) &&
            outputBinary.isFile() && outputBinary.length() > 0;
        if (runExistingBuild) {
            BuildScriptGenerator.writeText(skipBuildFlag, "skip\n");
        }
        else if (skipBuildFlag.exists()) {
            skipBuildFlag.delete();
        }
        File skipLinkFlag = new File(internalDirectory, "skip_link.flag");
        boolean canSkipLink = fingerprintMatches &&
            compiledCount == 0 &&
            outputBinary.isFile() &&
            outputBinary.length() > 0 &&
            newestObjectTimestamp <= outputBinary.lastModified();
        if (canSkipLink) {
            BuildScriptGenerator.writeText(skipLinkFlag, "skip\n");
        }
        else if (skipLinkFlag.exists()) {
            skipLinkFlag.delete();
        }

        File entryForLog = activeFile != null && isInside(projectRoot, activeFile)
            && isSourceFile(activeFile) ? activeFile : entryPoint;
        writeCommandFiles(projectRoot, editorRoot, entryForLog, runMode, entryPoint);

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
        boolean executableOutdated = runExistingBuild &&
            isExecutableOutdated(projectRoot, outputBinary, sources, newestHeaderTimestamp, fingerprintMatches);
        return new BuildPreparationResult(
            outputBinary, true, runMode, initialRole, initialExecutable, "app.exe",
            getExecutionArtifacts(), compiledCount, skippedCount, runExistingBuild, executableOutdated);
    }

    public void prepareCommand(IdeProject project, File activeFile, String runMode) throws IOException {
        prepareCommandExecution(project, activeFile, runMode);
    }

    public BuildPreparationResult prepareCommandExecution(IdeProject project, File activeFile, String runMode)
        throws IOException {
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

    static String sanitizeCCompilerFlags(String compilerFlags) {
        if (compilerFlags == null) return "";
        String sanitized = compilerFlags
            .replaceAll("(?i)(^|\\s)-std=(?:gnu\\+\\+|c\\+\\+)\\S*", " ")
            .replaceAll("(?i)(^|\\s)-(?:fno-exceptions|fexceptions|fno-rtti|frtti|Weffc\\+\\+|Wold-style-cast|Woverloaded-virtual)(?=\\s|$)", " ")
            .replaceAll("\\s+", " ")
            .trim();
        return sanitized;
    }

    private boolean isObjectUpToDate(File projectRoot, File source, File objectFile,
                                     File depFile, long newestHeaderTimestamp) {
        if (!objectFile.isFile() || objectFile.length() == 0) return false;
        long objectModified = objectFile.lastModified();
        if (source.lastModified() > objectModified) return false;
        if (depFile != null && depFile.isFile()) {
            List<File> deps = parseDepFileDependencies(projectRoot, depFile);
            if (!deps.isEmpty()) {
                for (File dep : deps) {
                    if (!dep.isFile() || dep.lastModified() > objectModified) return false;
                }
                return true;
            }
        }
        return newestHeaderTimestamp <= objectModified;
    }

    static List<File> parseDepFileDependencies(File projectRoot, File depFile) {
        List<File> deps = new ArrayList<>();
        try {
            String content = IdeFileUtils.readText(depFile);
            if (content.isEmpty()) return deps;
            String joined = content.replace("\\\r\n", " ").replace("\\\n", " ");
            int colonIndex = joined.indexOf(':');
            if (colonIndex < 0) return deps;
            String rhs = joined.substring(colonIndex + 1).trim();
            String[] tokens = rhs.split("\\s+");
            for (String token : tokens) {
                String clean = token.trim();
                if (clean.isEmpty()) continue;
                String normalized = clean.replace('\\', '/');
                File f = new File(projectRoot, normalized);
                if (f.isFile()) deps.add(f);
            }
        }
        catch (IOException ignored) {}
        return deps;
    }

    private boolean isExecutableOutdated(File projectRoot, File outputBinary,
                                         List<File> sources, long newestHeaderTimestamp,
                                         boolean fingerprintMatches) {
        if (!fingerprintMatches) return true;
        long exeModified = outputBinary.lastModified();
        if (newestHeaderTimestamp > exeModified) return true;
        for (File source : sources) {
            if (source.lastModified() > exeModified) return true;
        }
        File projectJson = new File(projectRoot, "project.json");
        return projectJson.isFile() && projectJson.lastModified() > exeModified;
    }

    private long findNewestHeaderTimestamp(File projectRoot) {
        long[] newest = {0L};
        scanHeaderTimestamps(projectRoot, newest);
        return newest[0];
    }

    private void scanHeaderTimestamps(File directory, long[] newest) {
        File[] children = directory.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                if (!isIgnoredDirectory(child.getName())) scanHeaderTimestamps(child, newest);
            }
            else if (isHeaderFile(child)) {
                long modified = child.lastModified();
                if (modified > newest[0]) newest[0] = modified;
            }
        }
    }

    private String computeBuildFingerprint(File projectRoot, IdeProject project,
                                           String compilerFlags, String cCompilerFlags,
                                           String linkerFlags, List<File> sources)
        throws IOException {
        StringBuilder raw = new StringBuilder();
        raw.append("type=").append(project.getProjectType()).append('\n');
        raw.append("cxx=").append(compilerFlags).append('\n');
        raw.append("c=").append(cCompilerFlags).append('\n');
        raw.append("ld=").append(linkerFlags == null ? "" : linkerFlags.trim()).append('\n');
        for (String includeDir : project.getIncludeDirs()) {
            raw.append("inc=").append(includeDir).append('\n');
        }
        for (File source : sources) {
            raw.append("src=").append(relativePath(projectRoot, source)).append('\n');
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format(Locale.ROOT, "%02x", b));
            }
            return hex.toString();
        }
        catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(raw.toString().hashCode());
        }
    }

    private void copyOpenGlRuntime(File projectRoot, File buildDirectory) throws IOException {
        File source = new File(projectRoot, "opengl32.dll");
        if (source.isFile()) {
            copyFileIfChanged(source, new File(buildDirectory, "opengl32.dll"));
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
                copyFileIfChanged(child, destination);
            }
            else {
                throw new IOException("Unsupported project resource: " + child);
            }
        }
    }

    private void copyFileIfChanged(File source, File destination) throws IOException {
        if (destination.isFile() &&
            destination.length() == source.length() &&
            Math.abs(destination.lastModified() - source.lastModified()) <= TIMESTAMP_TOLERANCE_MS) {
            return;
        }
        File parent = destination.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Unable to create destination directory: " + parent);
        }
        try (FileInputStream in = new FileInputStream(source);
             FileOutputStream out = new FileOutputStream(destination)) {
            byte[] buffer = new byte[16 * 1024];
            int count;
            while ((count = in.read(buffer)) != -1) {
                out.write(buffer, 0, count);
            }
        }
        destination.setLastModified(source.lastModified());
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
        scriptGenerator.writeCommandFiles(windowsProjectDirectory, sourceArgument, runMode);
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

    private String buildCompilerFlagsText(IdeProject project, String compilerFlags) throws IOException {
        StringBuilder flags = new StringBuilder();
        if (!compilerFlags.trim().isEmpty()) flags.append(compilerFlags.trim()).append('\n');
        File root = project.getRootDirectory().getCanonicalFile();
        for (String includeDirectory : project.getIncludeDirs()) {
            File directory = new File(root, includeDirectory).getCanonicalFile();
            if (!isInside(root, directory)) {
                throw new IOException("Include directory is outside the project: " + includeDirectory);
            }
            flags.append("-I\n")
                .append(BuildScriptGenerator.responseQuote(relativePath(root, directory)))
                .append('\n');
        }
        return flags.toString();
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

    private boolean isHeaderFile(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".h") || name.endsWith(".hpp") ||
            name.endsWith(".hh") || name.endsWith(".hxx");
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

    private boolean deleteRecursively(File node) {
        if (node == null || !node.exists()) return true;
        if (node.isDirectory()) {
            File[] children = node.listFiles();
            if (children != null) {
                for (File child : children) if (!deleteRecursively(child)) return false;
            }
        }
        return node.delete();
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
}
