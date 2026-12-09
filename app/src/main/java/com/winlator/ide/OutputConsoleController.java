package com.winlator.ide;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.SpannableString;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.winlator.R;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Controls the IDE bottom output panel (Build output, Program output, Settings),
 * clickable compiler diagnostics, and Copy / Clear / Errors-only actions.
 */
public final class OutputConsoleController {
    public interface Listener {
        void onOpenCompilerError(String path, int line, int column);
    }

    private static final Pattern COMPILER_DIAGNOSTIC_PATTERN =
        Pattern.compile("(?m)^(.+?):(\\d+):(?:(\\d+):)?\\s*(?:fatal\\s+)?(error|warning):");

    private final Context context;
    private final LinearLayout outputPanel;
    private final Button outputToggleButton;
    private final ScrollView outputLogScrollView;
    private final ScrollView projectSettingsScrollView;
    private final TextView outputTextView;
    private final TextView saveStateTextView;
    private final Button errorsOnlyButton;
    private final Listener listener;

    private File editorDirectory;
    private ProjectBuildManager projectBuildManager;
    private int outputTab;
    private boolean errorsOnly;
    private String lastBuildLogPath = "";
    private long lastBuildLogLength = -1L;
    private long lastBuildLogModified = -1L;
    private boolean lastBuildErrorsOnly;
    private long lastProgramLogLength = -1L;
    private long lastProgramLogModified = -1L;

    public OutputConsoleController(Context context,
                                   LinearLayout outputPanel,
                                   Button outputToggleButton,
                                   ScrollView outputLogScrollView,
                                   ScrollView projectSettingsScrollView,
                                   TextView outputTextView,
                                   TextView saveStateTextView,
                                   Button errorsOnlyButton,
                                   Listener listener) {
        this.context = context;
        this.outputPanel = outputPanel;
        this.outputToggleButton = outputToggleButton;
        this.outputLogScrollView = outputLogScrollView;
        this.projectSettingsScrollView = projectSettingsScrollView;
        this.outputTextView = outputTextView;
        this.saveStateTextView = saveStateTextView;
        this.errorsOnlyButton = errorsOnlyButton;
        this.listener = listener;
    }

    public void setWorkspace(File editorDirectory, ProjectBuildManager projectBuildManager) {
        this.editorDirectory = editorDirectory;
        this.projectBuildManager = projectBuildManager;
        invalidateLogCache();
    }

    private void invalidateLogCache() {
        lastBuildLogPath = "";
        lastBuildLogLength = -1L;
        lastBuildLogModified = -1L;
        lastProgramLogLength = -1L;
        lastProgramLogModified = -1L;
    }

    public void togglePanel() {
        boolean show = outputPanel.getVisibility() != View.VISIBLE;
        outputPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        updateOutputToggle(show);
        if (show) renderOutputTab();
    }

    public void selectOutputTab(int tab) {
        outputTab = tab;
        outputPanel.setVisibility(View.VISIBLE);
        updateOutputToggle(true);
        boolean settingsSelected = tab == 2;
        outputLogScrollView.setVisibility(settingsSelected ? View.GONE : View.VISIBLE);
        projectSettingsScrollView.setVisibility(settingsSelected ? View.VISIBLE : View.GONE);
        renderOutputTab();
    }

    public void toggleErrorsOnly() {
        errorsOnly = !errorsOnly;
        if (errorsOnlyButton != null) {
            errorsOnlyButton.setTextColor(context.getColor(
                errorsOnly ? R.color.ide_accent_teal : R.color.ide_text_primary));
        }
        if (outputTab == 0) loadBuildOutput();
    }

    public void copyOutput() {
        CharSequence text = outputTextView.getText();
        if (text == null || text.length() == 0) return;
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("Winlator IDE Output", text));
            Toast.makeText(context, R.string.editor_output_copied, Toast.LENGTH_SHORT).show();
        }
    }

    public void clearOutput() {
        invalidateLogCache();
        outputTextView.setText(R.string.editor_log_empty);
        outputTextView.setTextColor(context.getColor(R.color.ide_text_primary));
    }

    public void showBuildPreparationSummary(int compiledCount, int skippedCount,
                                            int timeoutSeconds, boolean runningExistingBuild) {
        showBuildPreparationSummary(compiledCount, skippedCount, timeoutSeconds, runningExistingBuild, false);
    }

    public void showBuildPreparationSummary(int compiledCount, int skippedCount,
                                            int timeoutSeconds, boolean runningExistingBuild,
                                            boolean executableOutdated) {
        invalidateLogCache();
        outputPanel.setVisibility(View.VISIBLE);
        updateOutputToggle(true);
        outputLogScrollView.setVisibility(View.VISIBLE);
        projectSettingsScrollView.setVisibility(View.GONE);
        String summary;
        if (runningExistingBuild) {
            summary = context.getString(R.string.editor_build_running_existing);
            if (executableOutdated) {
                summary += "\n[Warning] Sources or settings changed since last build. Press Build to update.";
            }
        }
        else {
            summary = String.format(Locale.ROOT,
                "[Winlator IDE] Preparing build: %d to compile, %d cached, timeout=%s",
                compiledCount, skippedCount,
                timeoutSeconds <= 0 ? "unlimited" : timeoutSeconds + "s");
        }
        outputTextView.setText(summary);
        outputTextView.setTextColor(context.getColor(
            runningExistingBuild && executableOutdated ? R.color.ide_status_warning : R.color.ide_text_primary));
    }

    public void showWaitingForSystem() {
        selectOutputTab(0);
        outputTextView.setText(R.string.editor_run_waiting_system);
        outputTextView.setTextColor(context.getColor(R.color.ide_text_primary));
    }

    public void showExecutionStatus(BuildExecutionCoordinator.ExecutionSnapshot snapshot) {
        if (snapshot == null || snapshot.getStatusMessage() == null ||
            snapshot.getStatusMessage().isEmpty()) {
            return;
        }
        outputPanel.setVisibility(View.VISIBLE);
        updateOutputToggle(true);
        outputLogScrollView.setVisibility(View.VISIBLE);
        projectSettingsScrollView.setVisibility(View.GONE);
        outputTextView.setText("[" + snapshot.getState().name() + "] " + snapshot.getStatusMessage());
        outputTextView.setTextColor(context.getColor(snapshot.getState() == BuildExecutionCoordinator.State.UNKNOWN
            ? R.color.ide_status_warning : R.color.ide_text_primary));
    }

    public void updateSaveState(boolean hasActiveFile, boolean dirty) {
        saveStateTextView.setText(!hasActiveFile ? "" : dirty
            ? context.getString(R.string.editor_save_state_modified)
            : context.getString(R.string.editor_save_state_saved));
        saveStateTextView.setTextColor(context.getColor(
            dirty ? R.color.ide_status_warning : R.color.ide_text_secondary));
    }

    public void refreshBuildOutputOnResume(BuildExecutionCoordinator coordinator, boolean pendingBuildOnly) {
        try {
            if (coordinator != null &&
                coordinator.getState() == BuildExecutionCoordinator.State.UNKNOWN) {
                showExecutionStatus(coordinator.getSnapshot());
                return;
            }
            if (hasCompilationErrors()) {
                selectOutputTab(0);
            }
            else if (hasExecutionErrors() ||
                (editorDirectory != null &&
                    new File(editorDirectory, "run_log.txt").isFile() &&
                    new File(editorDirectory, "run_log.txt").length() > 0)) {
                selectOutputTab(1);
            }
            else if (pendingBuildOnly ||
                (coordinator != null && coordinator.getSnapshot().isBuildOnly())) {
                selectOutputTab(0);
            }
            else if (outputPanel.getVisibility() == View.VISIBLE) {
                renderOutputTab();
            }
        }
        catch (IOException e) {
            outputPanel.setVisibility(View.VISIBLE);
            updateOutputToggle(true);
            outputTextView.setText(context.getString(R.string.editor_file_read_failed) + ": " + e.getMessage());
            outputTextView.setTextColor(context.getColor(R.color.ide_status_error));
        }
    }

    public void renderOutputTab() {
        if (outputTab == 0) loadBuildOutput();
        else if (outputTab == 1) loadProgramOutput();
    }

    private void updateOutputToggle(boolean expanded) {
        outputToggleButton.setText(expanded
            ? R.string.editor_output_expanded : R.string.editor_output_collapsed);
    }

    private boolean hasCompilationErrors() throws IOException {
        if (projectBuildManager != null) {
            return projectBuildManager.getExecutionArtifacts().readMarkers().hasCompileErrorsDetected();
        }
        return editorDirectory != null &&
            new IdeExecutionArtifacts(editorDirectory).readMarkers().hasCompileErrorsDetected();
    }

    private boolean hasExecutionErrors() throws IOException {
        if (projectBuildManager != null) {
            return projectBuildManager.getExecutionArtifacts().readMarkers().hasExecutionErrorDetected();
        }
        return editorDirectory != null &&
            new IdeExecutionArtifacts(editorDirectory).readMarkers().hasExecutionErrorDetected();
    }

    private void loadBuildOutput() {
        if (editorDirectory == null) {
            clearOutput();
            return;
        }
        File compileLog = new File(editorDirectory, "compile_log.txt");
        File legacyCompileErrors = new File(editorDirectory, "compile_errors.txt");
        if (!compileLog.isFile() && !legacyCompileErrors.isFile()) {
            clearOutput();
            return;
        }
        try {
            File compileOutput = compileLog.isFile() ? compileLog : legacyCompileErrors;
            String path = compileOutput.getAbsolutePath();
            long length = compileOutput.length();
            long modified = compileOutput.lastModified();
            if (path.equals(lastBuildLogPath) && length == lastBuildLogLength &&
                modified == lastBuildLogModified && errorsOnly == lastBuildErrorsOnly) {
                return;
            }
            lastBuildLogPath = path;
            lastBuildLogLength = length;
            lastBuildLogModified = modified;
            lastBuildErrorsOnly = errorsOnly;

            String log = compileOutput.isFile() ? IdeFileUtils.readText(compileOutput) : "";
            boolean hasErrors = hasCompilationErrors();
            if (hasErrors && log.trim().isEmpty()) log = "[BUILD FAILED]";
            if (errorsOnly && !log.trim().isEmpty()) {
                log = filterDiagnosticLines(log);
            }
            setBuildOutputText(log.trim().isEmpty()
                ? context.getString(R.string.editor_log_empty) : log, hasErrors);
        }
        catch (IOException e) {
            outputTextView.setText(context.getString(R.string.editor_file_read_failed) + ": " + e.getMessage());
            outputTextView.setTextColor(context.getColor(R.color.ide_status_error));
        }
    }

    private void loadProgramOutput() {
        if (editorDirectory == null) {
            clearOutput();
            return;
        }
        try {
            StringBuilder output = new StringBuilder();
            File runLog = new File(editorDirectory, "run_log.txt");
            File exitCode = new File(editorDirectory, "run_exit_code.txt");
            File diagnostics = new File(editorDirectory, "run_diagnostics.txt");
            long length = runLog.isFile() ? runLog.length() : -1L;
            long modified = runLog.isFile() ? runLog.lastModified() : -1L;
            if (length == lastProgramLogLength && modified == lastProgramLogModified &&
                !exitCode.isFile() && !diagnostics.isFile()) {
                return;
            }
            lastProgramLogLength = length;
            lastProgramLogModified = modified;
            if (runLog.isFile()) output.append(IdeFileUtils.readText(runLog));
            if (exitCode.isFile()) {
                if (output.length() > 0) output.append('\n');
                output.append("Exit code: ").append(IdeFileUtils.readText(exitCode).trim()).append('\n');
            }
            if (diagnostics.isFile()) {
                if (output.length() > 0) output.append('\n');
                output.append("Run diagnostics:\n").append(IdeFileUtils.readText(diagnostics));
            }
            String text = output.toString().trim();
            outputTextView.setText(text.isEmpty() ? context.getString(R.string.editor_log_empty) : text);
            outputTextView.setTextColor(context.getColor(
                hasExecutionErrors() ? R.color.ide_status_error : R.color.ide_text_primary));
        }
        catch (IOException e) {
            outputTextView.setText(context.getString(R.string.editor_file_read_failed) + ": " + e.getMessage());
            outputTextView.setTextColor(context.getColor(R.color.ide_status_error));
        }
    }

    private String filterDiagnosticLines(String log) {
        StringBuilder filtered = new StringBuilder();
        for (String line : log.split("\\r?\\n")) {
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.contains("error:") || lower.contains("fatal error:") ||
                lower.contains("warning:") || lower.contains("undefined reference") ||
                lower.contains("multiple definition") || lower.contains("[build failed]") ||
                lower.contains("[build cancelled]") || lower.contains("[error]")) {
                if (filtered.length() > 0) filtered.append('\n');
                filtered.append(line);
            }
        }
        return filtered.toString();
    }

    private void setBuildOutputText(String text, boolean hasErrors) {
        SpannableString output = new SpannableString(text);
        Matcher matcher = COMPILER_DIAGNOSTIC_PATTERN.matcher(text);
        while (matcher.find()) {
            int start = matcher.start(1);
            int end = matcher.group(3) != null ? matcher.end(3) : matcher.end(2);
            String path = matcher.group(1).trim();
            int line = Integer.parseInt(matcher.group(2));
            int column = matcher.group(3) != null ? Integer.parseInt(matcher.group(3)) : 1;
            boolean isWarning = "warning".equalsIgnoreCase(matcher.group(4));
            output.setSpan(new ClickableSpan() {
                @Override
                public void onClick(@NonNull View widget) {
                    listener.onOpenCompilerError(path, line, column);
                }

                @Override
                public void updateDrawState(@NonNull TextPaint drawState) {
                    drawState.setColor(context.getColor(
                        isWarning ? R.color.ide_status_warning : R.color.ide_accent_teal));
                    drawState.setUnderlineText(true);
                }
            }, start, end, SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        outputTextView.setText(output);
        outputTextView.setMovementMethod(LinkMovementMethod.getInstance());
        outputTextView.setTextColor(context.getColor(
            hasErrors ? R.color.ide_status_error : R.color.ide_text_primary));
    }
}
