package com.winlator.ide;

import org.json.JSONArray;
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
import java.util.Comparator;

public final class IdeProject {
    public static final String TYPE_CONSOLE = "console";
    public static final String TYPE_RAYLIB = "raylib";
    public static final String TYPE_WIN32 = "win32";

    private final File rootDirectory;
    private String name;
    private String entryPoint;
    private boolean compileAllCpp = true;
    private ArrayList<String> includeDirs = new ArrayList<>(Arrays.asList("include"));
    private String compilerFlags = "-std=c++17 -O2";
    private String linkerFlags = "";
    private String projectType = TYPE_CONSOLE;
    private String runMode = "cli";
    private int buildTimeoutSeconds = 180;

    private IdeProject(File rootDirectory, String name) {
        this.rootDirectory = rootDirectory;
        this.name = name;
        this.entryPoint = findEntryPoint(rootDirectory);
    }

    public static IdeProject loadOrCreate(File rootDirectory, String defaultName) throws IOException {
        if (!rootDirectory.isDirectory() && !rootDirectory.mkdirs()) {
            throw new IOException("Unable to create project directory: " + rootDirectory);
        }

        File metadata = new File(rootDirectory, "project.json");
        IdeProject project = new IdeProject(rootDirectory, defaultName);
        if (metadata.isFile()) {
            try {
                String text = IdeFileUtils.readText(metadata);
                JSONObject json = new JSONObject(text);
                project.name = json.optString("name", defaultName);
                String entryPoint = normalizeRelativePath(json.optString("entryPoint", ""));
                if (!entryPoint.isEmpty() && new File(rootDirectory, entryPoint).isFile()) {
                    project.entryPoint = entryPoint;
                }
                project.compileAllCpp = json.optBoolean("compileAllCpp", true);
                project.compilerFlags = json.optString("compilerFlags", project.compilerFlags);
                project.linkerFlags = json.optString("linkerFlags", "");
                project.projectType = normalizeProjectType(json.optString("projectType", TYPE_CONSOLE));
                project.runMode = "gui".equalsIgnoreCase(json.optString("runMode", "cli")) ? "gui" : "cli";
                project.buildTimeoutSeconds = Math.max(0, json.optInt("buildTimeoutSeconds", 180));

                JSONArray directories = json.optJSONArray("includeDirs");
                if (directories != null) {
                    project.includeDirs.clear();
                    for (int i = 0; i < directories.length(); i++) {
                        String path = normalizeRelativePath(directories.optString(i, ""));
                        if (!path.isEmpty()) project.includeDirs.add(path);
                    }
                }
            }
            catch (JSONException e) {
                throw new IOException("Invalid project.json: " + e.getMessage(), e);
            }
        }
        else {
            project.save();
        }
        return project;
    }

    public void save() throws IOException {
        JSONObject json = new JSONObject();
        String metadataText;
        try {
            json.put("name", name);
            json.put("entryPoint", normalizeRelativePath(entryPoint));
            json.put("compileAllCpp", compileAllCpp);
            json.put("includeDirs", new JSONArray(includeDirs));
            json.put("compilerFlags", compilerFlags);
            json.put("linkerFlags", linkerFlags);
            json.put("projectType", projectType);
            json.put("runMode", runMode);
            json.put("buildTimeoutSeconds", buildTimeoutSeconds);
            metadataText = json.toString(2);
        }
        catch (JSONException e) {
            throw new IOException("Unable to serialize project settings", e);
        }

        File metadata = new File(rootDirectory, "project.json");
        File temporary = new File(rootDirectory, "project.json.tmp");
        try (OutputStreamWriter writer = new OutputStreamWriter(
            new FileOutputStream(temporary), StandardCharsets.UTF_8)) {
            writer.write(metadataText);
        }
        if (metadata.exists() && !metadata.delete()) {
            temporary.delete();
            throw new IOException("Unable to replace project.json");
        }
        if (!temporary.renameTo(metadata)) {
            temporary.delete();
            throw new IOException("Unable to save project.json");
        }
    }

    public File getRootDirectory() {
        return rootDirectory;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEntryPoint() {
        return entryPoint;
    }

    public void setEntryPoint(String entryPoint) {
        this.entryPoint = normalizeRelativePath(entryPoint);
    }

    public boolean isCompileAllCpp() {
        return compileAllCpp;
    }

    public void setCompileAllCpp(boolean compileAllCpp) {
        this.compileAllCpp = compileAllCpp;
    }

    public ArrayList<String> getIncludeDirs() {
        return new ArrayList<>(includeDirs);
    }

    public void setIncludeDirs(ArrayList<String> includeDirs) {
        this.includeDirs = new ArrayList<>();
        for (String path : includeDirs) {
            String normalized = normalizeRelativePath(path);
            if (!normalized.isEmpty()) this.includeDirs.add(normalized);
        }
    }

    public String getCompilerFlags() {
        return compilerFlags;
    }

    public void setCompilerFlags(String compilerFlags) {
        this.compilerFlags = compilerFlags == null ? "" : compilerFlags.trim();
    }

    public String getLinkerFlags() {
        return linkerFlags;
    }

    public void setLinkerFlags(String linkerFlags) {
        this.linkerFlags = linkerFlags == null ? "" : linkerFlags.trim();
    }

    public String getProjectType() {
        return projectType;
    }

    public void setProjectType(String projectType) {
        this.projectType = normalizeProjectType(projectType);
    }

    public String getRunMode() {
        return runMode;
    }

    public void setRunMode(String runMode) {
        this.runMode = "gui".equalsIgnoreCase(runMode) ? "gui" : "cli";
    }

    public int getBuildTimeoutSeconds() {
        return buildTimeoutSeconds;
    }

    public void setBuildTimeoutSeconds(int buildTimeoutSeconds) {
        this.buildTimeoutSeconds = Math.max(0, buildTimeoutSeconds);
    }

    public long getBuildTimeoutMs() {
        return buildTimeoutSeconds <= 0 ? 0L : buildTimeoutSeconds * 1000L;
    }

    public File getEntryPointFile() {
        return entryPoint.isEmpty() ? null : new File(rootDirectory, entryPoint);
    }

    public String getExecutableRelativePath() {
        return "build/app.exe";
    }

    public String relativePathOf(File file) throws IOException {
        String rootPath = rootDirectory.getCanonicalPath();
        String filePath = file.getCanonicalPath();
        if (!filePath.startsWith(rootPath + File.separator)) {
            throw new IOException("File is outside the active project");
        }
        return rootDirectory.toURI().relativize(file.toURI()).getPath();
    }

    private static String normalizeProjectType(String value) {
        if (TYPE_RAYLIB.equalsIgnoreCase(value)) return TYPE_RAYLIB;
        if (TYPE_WIN32.equalsIgnoreCase(value)) return TYPE_WIN32;
        return TYPE_CONSOLE;
    }

    private static String normalizeRelativePath(String path) {
        if (path == null) return "";
        String normalized = path.trim().replace('\\', '/');
        if (normalized.isEmpty() || normalized.startsWith("/") || normalized.contains(":")) return "";
        for (String part : normalized.split("/")) {
            if (part.equals("..") || part.equals(".")) return "";
        }
        return normalized;
    }

    private static String findEntryPoint(File rootDirectory) {
        File srcMain = new File(rootDirectory, "src/main.cpp");
        if (srcMain.isFile()) return "src/main.cpp";
        File rootMain = new File(rootDirectory, "main.cpp");
        if (rootMain.isFile()) return "main.cpp";

        ArrayList<File> sources = new ArrayList<>();
        collectSources(rootDirectory, sources);
        sources.sort(Comparator.comparing(File::getAbsolutePath, String.CASE_INSENSITIVE_ORDER));
        for (File source : sources) {
            String name = source.getName().toLowerCase();
            if (name.endsWith(".cpp") || name.endsWith(".cc") || name.endsWith(".cxx")) {
                return relativePath(rootDirectory, source);
            }
        }
        for (File source : sources) {
            if (source.getName().toLowerCase().endsWith(".c")) return relativePath(rootDirectory, source);
        }
        return "";
    }

    private static void collectSources(File directory, ArrayList<File> files) {
        File[] children = directory.listFiles();
        if (children == null) return;
        Arrays.sort(children, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File child : children) {
            if (child.isDirectory()) {
                if (!isIgnoredDirectory(child.getName())) collectSources(child, files);
            }
            else {
                String name = child.getName().toLowerCase();
                if (name.endsWith(".cpp") || name.endsWith(".cc") ||
                    name.endsWith(".cxx") || name.endsWith(".c")) files.add(child);
            }
        }
    }

    private static boolean isIgnoredDirectory(String name) {
        String lowerName = name.toLowerCase();
        return lowerName.equals(".git") || lowerName.equals(".vs") ||
            lowerName.equals(".idea") || lowerName.equals("build") ||
            lowerName.equals("compiler") || lowerName.equals("projects") ||
            lowerName.startsWith(".import-") || lowerName.startsWith("cmake-build-");
    }

    private static String relativePath(File root, File file) {
        return root.toURI().relativize(file.toURI()).getPath();
    }
}
