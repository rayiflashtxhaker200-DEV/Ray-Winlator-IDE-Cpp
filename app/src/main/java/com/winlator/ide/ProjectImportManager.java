package com.winlator.ide;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import androidx.documentfile.provider.DocumentFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class ProjectImportManager {
    private static final long MAX_IMPORT_BYTES = 1024L * 1024L * 1024L;
    private static final int MAX_IMPORT_FILES = 20000;
    private static final int MAX_DIRECTORY_DEPTH = 64;

    private final Context context;
    private final File projectsDirectory;

    public ProjectImportManager(Context context, File editorDirectory) {
        this.context = context.getApplicationContext();
        this.projectsDirectory = new File(editorDirectory, "projects");
    }

    public IdeProject createProject(String requestedName, String defaultSource) throws IOException {
        ensureProjectsDirectory();
        File projectDirectory = createUniqueProjectDirectory(requestedName);
        try {
            for (String directory : new String[]{"src", "include", "assets", "build"}) {
                File child = new File(projectDirectory, directory);
                if (!child.mkdirs() && !child.isDirectory()) {
                    throw new IOException("Unable to create project directory: " + child.getName());
                }
            }
            File source = new File(projectDirectory, "src/main.cpp");
            try (OutputStream output = new FileOutputStream(source)) {
                output.write(defaultSource.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            IdeProject project = IdeProject.loadOrCreate(projectDirectory, projectDirectory.getName());
            project.setName(projectDirectory.getName());
            project.setEntryPoint("src/main.cpp");
            project.save();
            return project;
        }
        catch (IOException e) {
            if (!deleteRecursively(projectDirectory)) {
                e.addSuppressed(new IOException("Unable to clean the incomplete project directory"));
            }
            throw e;
        }
    }

    public IdeProject importFolder(Uri treeUri) throws IOException {
        ensureProjectsDirectory();
        DocumentFile tree = DocumentFile.fromTreeUri(context, treeUri);
        if (tree == null || !tree.isDirectory()) throw new IOException("The selected URI is not a folder");

        File stagingDirectory = createStagingDirectory();
        File projectDirectory = null;
        try {
            long[] totals = {0, 0};
            copyDocumentDirectory(tree, stagingDirectory, stagingDirectory, totals, 0);
            if (totals[0] == 0) throw new IOException("The selected folder contains no importable files");

            projectDirectory = createUniqueProjectDirectory(tree.getName());
            moveDirectoryContents(stagingDirectory, projectDirectory);
            IdeProject project = loadImportedProject(projectDirectory);
            if (!deleteRecursively(stagingDirectory)) {
                throw new IOException("Unable to remove temporary import files");
            }
            return project;
        }
        catch (IOException e) {
            cleanupAfterFailure(stagingDirectory, projectDirectory, e);
            throw e;
        }
        catch (SecurityException e) {
            IOException error = new IOException("Permission denied while importing the selected folder", e);
            cleanupAfterFailure(stagingDirectory, projectDirectory, error);
            throw error;
        }
    }

    public IdeProject importZip(Uri zipUri) throws IOException {
        ensureProjectsDirectory();
        File stagingDirectory = createStagingDirectory();
        File projectDirectory = null;
        try {
            long[] totals = {0, 0, 0};
            ContentResolver resolver = context.getContentResolver();
            InputStream input = resolver.openInputStream(zipUri);
            if (input == null) throw new IOException("Unable to open the selected ZIP file");

            try (ZipInputStream zip = new ZipInputStream(input)) {
                ZipEntry entry;
                byte[] buffer = new byte[64 * 1024];
                File canonicalRoot = stagingDirectory.getCanonicalFile();
                String rootPrefix = canonicalRoot.getPath() + File.separator;
                while ((entry = zip.getNextEntry()) != null) {
                    if (++totals[2] > MAX_IMPORT_FILES * 2L) {
                        throw new IOException("The ZIP contains too many entries");
                    }

                    String entryName = entry.getName().replace('\\', '/');
                    if (isIgnoredArchiveEntry(entryName)) {
                        zip.closeEntry();
                        continue;
                    }
                    if (entryName.startsWith("/") || entryName.matches("^[A-Za-z]:.*")) {
                        throw new IOException("Unsafe absolute path in ZIP: " + entryName);
                    }

                    File output = new File(stagingDirectory, entryName);
                    String outputPath = output.getCanonicalPath();
                    if (!outputPath.startsWith(rootPrefix)) {
                        throw new IOException("Unsafe path in ZIP: " + entryName);
                    }

                    if (entry.isDirectory()) {
                        if (!output.isDirectory() && !output.mkdirs()) {
                            throw new IOException("Unable to create directory from ZIP: " + entryName);
                        }
                    }
                    else {
                        if (++totals[0] > MAX_IMPORT_FILES) {
                            throw new IOException("The ZIP contains too many files");
                        }
                        File parent = output.getParentFile();
                        if (!parent.isDirectory() && !parent.mkdirs()) {
                            throw new IOException("Unable to create directory from ZIP: " + parent);
                        }
                        try (OutputStream stream = new FileOutputStream(output)) {
                            int count;
                            while ((count = zip.read(buffer)) != -1) {
                                totals[1] += count;
                                if (totals[1] > MAX_IMPORT_BYTES) {
                                    throw new IOException("The ZIP expands beyond the import size limit");
                                }
                                stream.write(buffer, 0, count);
                            }
                        }
                    }
                    zip.closeEntry();
                }
            }
            if (totals[0] == 0) throw new IOException("The ZIP contains no importable files");

            File contentRoot = findSingleRootDirectory(stagingDirectory);
            projectDirectory = createUniqueProjectDirectory(getDisplayName(zipUri));
            moveDirectoryContents(contentRoot, projectDirectory);
            IdeProject project = loadImportedProject(projectDirectory);
            if (!deleteRecursively(stagingDirectory)) {
                throw new IOException("Unable to remove temporary import files");
            }
            return project;
        }
        catch (IOException e) {
            cleanupAfterFailure(stagingDirectory, projectDirectory, e);
            throw e;
        }
        catch (SecurityException e) {
            IOException error = new IOException("Permission denied while importing the selected ZIP", e);
            cleanupAfterFailure(stagingDirectory, projectDirectory, error);
            throw error;
        }
    }

    private IdeProject loadImportedProject(File directory) throws IOException {
        IdeProject project = IdeProject.loadOrCreate(directory, directory.getName());
        project.setName(directory.getName());
        project.save();
        return project;
    }

    private void copyDocumentDirectory(DocumentFile source, File destination, File root,
                                       long[] totals, int depth) throws IOException {
        if (depth > MAX_DIRECTORY_DEPTH) throw new IOException("The selected folder is nested too deeply");
        DocumentFile[] children = source.listFiles();
        if (children == null) throw new IOException("Unable to read the selected folder");
        Arrays.sort(children, (left, right) -> {
            String leftName = left.getName() == null ? "" : left.getName();
            String rightName = right.getName() == null ? "" : right.getName();
            return leftName.compareToIgnoreCase(rightName);
        });
        for (DocumentFile child : children) {
            String name = child.getName();
            validateName(name);
            if (child.isDirectory() && isIgnoredDirectory(name)) continue;

            File output = safeChild(root, destination, name);
            if (child.isDirectory()) {
                if (!output.isDirectory() && !output.mkdirs()) {
                    throw new IOException("Unable to create imported directory: " + output.getName());
                }
                copyDocumentDirectory(child, output, root, totals, depth + 1);
            }
            else if (child.isFile()) {
                if (++totals[0] > MAX_IMPORT_FILES) throw new IOException("The folder contains too many files");
                File parent = output.getParentFile();
                if (!parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("Unable to create imported directory: " + parent);
                }
                InputStream input = context.getContentResolver().openInputStream(child.getUri());
                if (input == null) throw new IOException("Unable to read imported file: " + name);
                try (InputStream stream = input; OutputStream outputStream = new FileOutputStream(output)) {
                    copyBounded(stream, outputStream, totals);
                }
            }
        }
    }

    private void copyBounded(InputStream input, OutputStream output, long[] totals) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        int count;
        while ((count = input.read(buffer)) != -1) {
            totals[1] += count;
            if (totals[1] > MAX_IMPORT_BYTES) {
                throw new IOException("The project exceeds the import size limit");
            }
            output.write(buffer, 0, count);
        }
    }

    private File findSingleRootDirectory(File stagingDirectory) throws IOException {
        File[] children = stagingDirectory.listFiles();
        if (children == null) throw new IOException("Unable to inspect extracted project");
        if (children.length == 1 && children[0].isDirectory()) return children[0];
        return stagingDirectory;
    }

    private void moveDirectoryContents(File source, File destination) throws IOException {
        if (!destination.mkdirs() && !destination.isDirectory()) {
            throw new IOException("Unable to create project directory: " + destination);
        }
        File[] children = source.listFiles();
        if (children == null) throw new IOException("Unable to read imported project");
        for (File child : children) {
            File target = new File(destination, child.getName());
            if (target.exists()) throw new IOException("Duplicate imported path: " + child.getName());
            if (!child.renameTo(target)) throw new IOException("Unable to finalize imported file: " + child.getName());
        }
    }

    private File createStagingDirectory() throws IOException {
        File staging = new File(projectsDirectory, ".import-" + UUID.randomUUID());
        if (!staging.mkdirs()) throw new IOException("Unable to create temporary import directory");
        return staging;
    }

    private File createUniqueProjectDirectory(String requestedName) throws IOException {
        String baseName = sanitizeProjectName(requestedName);
        File projectDirectory = new File(projectsDirectory, baseName);
        int suffix = 2;
        while (projectDirectory.exists()) {
            projectDirectory = new File(projectsDirectory, baseName + "_" + suffix++);
        }
        if (!projectDirectory.mkdir()) throw new IOException("Unable to create project directory: " + projectDirectory);
        return projectDirectory;
    }

    private void ensureProjectsDirectory() throws IOException {
        if (!projectsDirectory.isDirectory() && !projectsDirectory.mkdirs()) {
            throw new IOException("Unable to create projects directory");
        }
    }

    private String getDisplayName(Uri uri) throws IOException {
        try (Cursor cursor = context.getContentResolver().query(
            uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        }
        catch (SecurityException | IllegalArgumentException e) {
            throw new IOException("Unable to read the selected ZIP name", e);
        }
        String lastSegment = uri.getLastPathSegment();
        return lastSegment == null ? "ImportedProject" : lastSegment;
    }

    private File safeChild(File root, File parent, String name) throws IOException {
        File output = new File(parent, name);
        String rootPath = root.getCanonicalPath() + File.separator;
        if (!output.getCanonicalPath().startsWith(rootPath)) {
            throw new IOException("Unsafe path in imported folder: " + name);
        }
        return output;
    }

    private void validateName(String name) throws IOException {
        if (name == null || name.isEmpty() || name.equals(".") || name.equals("..") ||
            name.contains("/") || name.contains("\\") || name.contains(":")) {
            throw new IOException("Invalid imported file name");
        }
    }

    private boolean isIgnoredArchiveEntry(String path) {
        String[] parts = path.split("/");
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            boolean isDirectory = i < parts.length - 1 || path.endsWith("/");
            if (isDirectory && isIgnoredDirectory(parts[i])) return true;
            if (parts[i].equalsIgnoreCase(".DS_Store")) return true;
        }
        return false;
    }

    private boolean isIgnoredDirectory(String name) {
        String lowerName = name.toLowerCase(Locale.ROOT);
        return lowerName.equals(".git") || lowerName.equals(".vs") ||
            lowerName.equals(".idea") || lowerName.equals("__macosx") ||
            lowerName.equals("build") || lowerName.startsWith("cmake-build-");
    }

    private String sanitizeProjectName(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) name = name.substring(0, name.length() - 4);
        name = name.replaceAll("[^A-Za-z0-9._-]+", "_");
        name = name.replaceAll("_+", "_");
        if (name.isEmpty() || name.equals(".") || name.equals("..")) return "ImportedProject";
        return name;
    }

    private void cleanupAfterFailure(File stagingDirectory, File projectDirectory, IOException error) {
        if (!deleteRecursively(stagingDirectory)) {
            error.addSuppressed(new IOException("Unable to clean temporary import files"));
        }
        if (projectDirectory != null && !deleteRecursively(projectDirectory)) {
            error.addSuppressed(new IOException("Unable to clean the incomplete project directory"));
        }
    }

    private boolean deleteRecursively(File file) {
        if (file == null || !file.exists()) return true;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) if (!deleteRecursively(child)) return false;
        }
        else if (file.isDirectory()) return false;
        return file.delete();
    }
}
