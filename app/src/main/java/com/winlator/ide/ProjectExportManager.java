package com.winlator.ide;

import android.content.Context;
import android.net.Uri;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ProjectExportManager {
    private final Context context;

    public ProjectExportManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public void exportZip(IdeProject project, Uri destinationUri) throws IOException {
        if (project == null || destinationUri == null) {
            throw new IOException("Invalid project or destination URI");
        }
        File rootDir = project.getRootDirectory().getCanonicalFile();
        if (!rootDir.isDirectory()) {
            throw new IOException("Project directory does not exist");
        }

        OutputStream output = context.getContentResolver().openOutputStream(destinationUri);
        if (output == null) throw new IOException("Unable to open destination file");
        try (OutputStream out = output;
             ZipOutputStream zipOut = new ZipOutputStream(new BufferedOutputStream(out))) {
            zipDirectoryRecursive(rootDir, rootDir, zipOut);
            zipOut.finish();
        }
    }

    private void zipDirectoryRecursive(File rootDir, File currentDir,
                                       ZipOutputStream zipOut) throws IOException {
        File[] children = currentDir.listFiles();
        if (children == null) {
            throw new IOException("Unable to read project directory: " + currentDir);
        }
        Arrays.sort(children, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));

        for (File child : children) {
            String name = child.getName();
            if (child.isDirectory()) {
                if (isIgnoredExportDirectory(name)) continue;
                zipDirectoryRecursive(rootDir, child, zipOut);
            } else {
                String relativePath = rootDir.toURI().relativize(child.toURI()).getPath();
                ZipEntry entry = new ZipEntry(relativePath);
                entry.setTime(child.lastModified());
                zipOut.putNextEntry(entry);
                try (FileInputStream in = new FileInputStream(child)) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = in.read(buffer)) != -1) {
                        zipOut.write(buffer, 0, count);
                    }
                }
                zipOut.closeEntry();
            }
        }
    }

    private boolean isIgnoredExportDirectory(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.equals("build") || lower.equals(".git") || lower.equals(".vs") ||
               lower.equals(".idea") || lower.equals("compiler") || lower.equals("projects") ||
               lower.startsWith(".import-") || lower.startsWith("cmake-build-");
    }
}
