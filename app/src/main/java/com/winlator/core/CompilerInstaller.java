package com.winlator.core;

import android.content.Context;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class CompilerInstaller {
    private static final String ASSET_NAME = "TDM-GCC-64.zip";
    private static final String INSTALL_DIRECTORY = "WinlatorIDE/compiler";
    private static final String COMPILER_DIRECTORY = "TDM-GCC-64";
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    public interface InstallCallback {
        void onProgress(String currentFile);
        void onComplete(File compilerExecutable);
        void onError(Exception error);
    }

    private CompilerInstaller() {}

    public static File getCompilerExecutable(Context context) {
        return new File(getCompilerDirectory(context), "bin/g++.exe");
    }

    public static boolean isInstalled(Context context) {
        File compilerDirectory = getCompilerDirectory(context);
        File compilerExecutable = new File(compilerDirectory, "bin/g++.exe");
        File cCompilerExecutable = new File(compilerDirectory, "bin/gcc.exe");
        File installMarker = new File(compilerDirectory, ".winlator-ide-installed");
        return isNonEmptyFile(compilerExecutable) && isNonEmptyFile(cCompilerExecutable) && installMarker.isFile();
    }

    private static boolean isNonEmptyFile(File file) {
        return file.isFile() && file.length() > 0;
    }

    private static File getCompilerDirectory(Context context) {
        File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        return new File(new File(downloadsDir, INSTALL_DIRECTORY), COMPILER_DIRECTORY);
    }

    public static void installIfNeeded(Context context, InstallCallback callback) {
        File compilerDirectory = getCompilerDirectory(context);
        File compilerExecutable = new File(compilerDirectory, "bin/g++.exe");
        File cCompilerExecutable = new File(compilerDirectory, "bin/gcc.exe");
        File installMarker = new File(compilerDirectory, ".winlator-ide-installed");
        if (isNonEmptyFile(compilerExecutable) && isNonEmptyFile(cCompilerExecutable) && installMarker.isFile()) {
            MAIN_HANDLER.post(() -> callback.onComplete(compilerExecutable));
            return;
        }

        Context appContext = context.getApplicationContext();
        File compilerRoot = compilerDirectory.getParentFile();
        new Thread(() -> {
            try {
                if (installMarker.exists() && !installMarker.delete()) {
                    throw new IOException("Unable to clear the previous compiler installation marker");
                }
                extract(appContext, compilerRoot, compilerDirectory, callback);
                if (!isNonEmptyFile(compilerExecutable) || !isNonEmptyFile(cCompilerExecutable)) {
                    throw new IOException("TDM-GCC archive does not contain both bin/g++.exe and bin/gcc.exe");
                }
                try (FileOutputStream marker = new FileOutputStream(installMarker)) {
                    marker.write("TDM-GCC 9.2.0".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                MAIN_HANDLER.post(() -> callback.onComplete(compilerExecutable));
            }
            catch (IOException | SecurityException e) {
                MAIN_HANDLER.post(() -> callback.onError(e));
            }
        }, "TDM-GCC-installer").start();
    }

    private static void extract(Context context, File extractionRoot, File compilerDirectory, InstallCallback callback) throws IOException {
        if (!compilerDirectory.isDirectory() && !compilerDirectory.mkdirs()) {
            throw new IOException("Unable to create compiler installation directory");
        }

        String compilerRootPath = compilerDirectory.getCanonicalPath();
        String compilerRootPrefix = compilerRootPath + File.separator;
        long lastProgressUpdate = 0;

        try (InputStream asset = new BufferedInputStream(context.getAssets().open(ASSET_NAME));
             ZipInputStream zip = new ZipInputStream(asset)) {
            ZipEntry entry;
            byte[] buffer = new byte[64 * 1024];
            while ((entry = zip.getNextEntry()) != null) {
                File output = new File(extractionRoot, entry.getName());
                String outputPath = output.getCanonicalPath();
                if (!outputPath.equals(compilerRootPath) && !outputPath.startsWith(compilerRootPrefix)) {
                    throw new IOException("Unsafe path in TDM-GCC archive: " + entry.getName());
                }

                if (entry.isDirectory()) {
                    if (!output.isDirectory() && !output.mkdirs()) {
                        throw new IOException("Unable to create compiler directory: " + entry.getName());
                    }
                }
                else {
                    File parent = output.getParentFile();
                    if (!parent.isDirectory() && !parent.mkdirs()) {
                        throw new IOException("Unable to create compiler directory: " + parent);
                    }
                    try (BufferedOutputStream stream = new BufferedOutputStream(new FileOutputStream(output))) {
                        int count;
                        while ((count = zip.read(buffer)) != -1) stream.write(buffer, 0, count);
                    }
                }

                zip.closeEntry();
                long now = SystemClock.elapsedRealtime();
                if (now - lastProgressUpdate >= 250) {
                    lastProgressUpdate = now;
                    String currentFile = entry.getName();
                    MAIN_HANDLER.post(() -> callback.onProgress(currentFile));
                }
            }
        }
    }
}
