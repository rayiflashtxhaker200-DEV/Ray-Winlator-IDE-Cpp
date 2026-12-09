package com.winlator.ide;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Manages the legacy marker and log files stored in {@code Descargas/WinlatorIDE/}
 * for build/run synchronization between Android and the Wine guest scripts.
 */
public final class IdeExecutionArtifacts {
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

        public boolean isCompileCancelled() {
            return "CANCELLED".equalsIgnoreCase(compileStatus);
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
    private final File cancelFlagFile;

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
        this.cancelFlagFile = new File(editorDirectory, "cancel_requested.flag");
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

    public File getCancelFlagFile() {
        return cancelFlagFile;
    }

    public boolean writeCancelFlag() {
        if (editorDirectory == null || (!editorDirectory.isDirectory() && !editorDirectory.mkdirs())) {
            return false;
        }
        try (OutputStreamWriter writer = new OutputStreamWriter(
            new FileOutputStream(cancelFlagFile), StandardCharsets.UTF_8)) {
            writer.write("cancel\n");
            return true;
        }
        catch (IOException ignored) {
            return false;
        }
    }

    public boolean isCancelFlagPresent() {
        return cancelFlagFile.isFile();
    }

    public boolean clearAll() {
        File[] files = {
            compileErrorsFile, compileStatusFile, compileLogFile,
            runLogFile, runExitCodeFile, runFinishedFile, runStartedFile,
            runGuestStatusFile, runDiagnosticsFile, cancelFlagFile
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
        if ("FAILED".equalsIgnoreCase(compileStatus) ||
            "RUNNING".equalsIgnoreCase(compileStatus) ||
            "CANCELLED".equalsIgnoreCase(compileStatus)) {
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
