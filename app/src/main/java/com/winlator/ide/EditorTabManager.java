package com.winlator.ide;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.winlator.R;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.rosemoe.sora.event.SelectionChangeEvent;
import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.Cursor;
import io.github.rosemoe.sora.widget.CodeEditor;

/**
 * Manages open editor tabs, per-document in-memory buffers, dirty state, and cursor restoration.
 */
public final class EditorTabManager {
    public interface Listener {
        void onActiveFileChanged(File activeFile);
        void onSaveStateChanged(boolean hasActiveFile, boolean dirty);
        boolean isEditableFile(File file);
    }

    private static final class DocumentState {
        String content;
        boolean dirty;
        int cursorLine;
        int cursorColumn;

        DocumentState(String content, boolean dirty, int cursorLine, int cursorColumn) {
            this.content = content;
            this.dirty = dirty;
            this.cursorLine = cursorLine;
            this.cursorColumn = cursorColumn;
        }
    }

    private static final int MAX_CACHED_DOCUMENTS = 16;
    private static final String PREF_OPEN_TABS_PREFIX = "open_tabs_";

    private final Context context;
    private final CodeEditor editor;
    private final LinearLayout fileTabsLayout;
    private final Listener listener;
    private final ArrayList<File> openFiles = new ArrayList<>();
    private final Map<String, DocumentState> documentCache = new HashMap<>();

    private File projectRoot;
    private IdeProject activeProject;
    private File activeFile;
    private boolean loadingEditorContent;

    public EditorTabManager(Context context, CodeEditor editor, LinearLayout fileTabsLayout, Listener listener) {
        this.context = context;
        this.editor = editor;
        this.fileTabsLayout = fileTabsLayout;
        this.listener = listener;
    }

    public void setProject(File projectRoot, IdeProject activeProject) {
        this.projectRoot = projectRoot;
        this.activeProject = activeProject;
        this.openFiles.clear();
        this.documentCache.clear();
        this.activeFile = null;
    }

    public List<File> getOpenFiles() {
        return openFiles;
    }

    public File getActiveFile() {
        return activeFile;
    }

    public boolean isLoadingEditorContent() {
        return loadingEditorContent;
    }

    public boolean isActiveFileDirty() {
        if (activeFile == null) return false;
        DocumentState state = documentCache.get(activeFile.getAbsolutePath());
        return state != null && state.dirty;
    }

    public void onEditorContentChanged() {
        if (loadingEditorContent || activeFile == null) return;
        String key = activeFile.getAbsolutePath();
        DocumentState state = documentCache.get(key);
        if (state == null) {
            state = new DocumentState(editor.getText().toString(), true, 0, 0);
            documentCache.put(key, state);
        }
        else {
            state.dirty = true;
            state.content = editor.getText().toString();
        }
        updateFileTabs();
        listener.onSaveStateChanged(true, true);
    }

    public void loadInitialTabs(SharedPreferences prefs, String lastFileRelPath, String defaultSource)
        throws IOException {
        openFiles.clear();
        String projectKey = getProjectTabsPrefKey();
        String savedTabs = prefs.getString(projectKey, "");
        if (!savedTabs.isEmpty()) {
            for (String relPath : savedTabs.split("\n")) {
                String trimmed = relPath.trim();
                if (trimmed.isEmpty()) continue;
                File candidate = new File(projectRoot, trimmed);
                if (candidate.isFile() && listener.isEditableFile(candidate) && !openFiles.contains(candidate)) {
                    openFiles.add(candidate);
                }
            }
        }

        File initialFile = null;
        if (lastFileRelPath != null && !lastFileRelPath.isEmpty()) {
            File candidate = new File(projectRoot, lastFileRelPath);
            if (candidate.isFile() && listener.isEditableFile(candidate)) {
                initialFile = candidate;
                if (!openFiles.contains(candidate)) openFiles.add(candidate);
            }
        }

        if (initialFile == null && activeProject != null) {
            File entryPoint = activeProject.getEntryPointFile();
            if (entryPoint != null && entryPoint.isFile() && listener.isEditableFile(entryPoint)) {
                initialFile = entryPoint;
                if (!openFiles.contains(entryPoint)) openFiles.add(entryPoint);
            }
        }

        if (initialFile == null && !openFiles.isEmpty()) {
            initialFile = openFiles.get(0);
        }

        if (initialFile == null) {
            initialFile = activeProject != null ? activeProject.getEntryPointFile() : null;
            if (initialFile == null) initialFile = new File(projectRoot, "main.cpp");
            if (!initialFile.isFile()) writeText(initialFile, defaultSource);
            openFiles.add(initialFile);
            if (activeProject != null) {
                activeProject.setEntryPoint(activeProject.relativePathOf(initialFile));
                activeProject.save();
            }
        }
        setActiveFile(initialFile);
    }

    public void saveOpenTabsPreference(SharedPreferences prefs) {
        if (prefs == null || projectRoot == null) return;
        StringBuilder sb = new StringBuilder();
        for (File file : openFiles) {
            String rel = projectRoot.toURI().relativize(file.toURI()).getPath();
            if (sb.length() > 0) sb.append('\n');
            sb.append(rel);
        }
        prefs.edit().putString(getProjectTabsPrefKey(), sb.toString()).apply();
    }

    private String getProjectTabsPrefKey() {
        String path = projectRoot != null ? projectRoot.getAbsolutePath() : "default";
        return PREF_OPEN_TABS_PREFIX + Integer.toHexString(path.hashCode());
    }

    public void openFile(File file) {
        if (projectRoot == null || file == null || !listener.isEditableFile(file)) return;
        try {
            if (!file.getCanonicalPath().startsWith(projectRoot.getCanonicalPath() + File.separator)) {
                Toast.makeText(context, R.string.editor_file_read_failed, Toast.LENGTH_LONG).show();
                return;
            }
        }
        catch (IOException e) {
            Toast.makeText(context, context.getString(R.string.editor_file_read_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
            return;
        }
        if (!openFiles.contains(file)) openFiles.add(file);
        if (file.equals(activeFile)) return;
        snapshotActiveBuffer();
        setActiveFile(file);
    }

    public void setActiveFile(File file) {
        activeFile = file;
        loadingEditorContent = true;
        boolean dirty = false;
        try {
            if (file == null) {
                editor.setText("");
            }
            else {
                String key = file.getAbsolutePath();
                DocumentState cached = documentCache.get(key);
                String text;
                if (cached != null) {
                    text = cached.content;
                    dirty = cached.dirty;
                }
                else {
                    text = readText(file);
                    evictCacheIfNeeded();
                    cached = new DocumentState(text, false, 0, 0);
                    documentCache.put(key, cached);
                }
                editor.setText(text);
                restoreCursor(cached);
            }
        }
        catch (IOException e) {
            activeFile = null;
            editor.setText("");
            Toast.makeText(context, context.getString(R.string.editor_file_read_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
        finally {
            loadingEditorContent = false;
        }
        updateFileTabs();
        listener.onSaveStateChanged(activeFile != null, dirty);
        listener.onActiveFileChanged(activeFile);
    }

    private void snapshotActiveBuffer() {
        if (activeFile == null) return;
        String key = activeFile.getAbsolutePath();
        Cursor cursor = editor.getCursor();
        int line = cursor != null ? cursor.getLeftLine() : 0;
        int col = cursor != null ? cursor.getLeftColumn() : 0;
        DocumentState existing = documentCache.get(key);
        boolean dirty = existing != null && existing.dirty;
        evictCacheIfNeeded();
        documentCache.put(key, new DocumentState(editor.getText().toString(), dirty, line, col));
    }

    private void restoreCursor(DocumentState state) {
        if (state == null) return;
        try {
            int lineCount = editor.getText().getLineCount();
            int line = Math.max(0, Math.min(state.cursorLine, Math.max(0, lineCount - 1)));
            int lineLen = editor.getText().getColumnCount(line);
            int col = Math.max(0, Math.min(state.cursorColumn, lineLen));
            editor.setSelection(line, col, false, SelectionChangeEvent.CAUSE_TEXT_MODIFICATION);
        }
        catch (RuntimeException ignored) {}
    }

    private void evictCacheIfNeeded() {
        if (documentCache.size() < MAX_CACHED_DOCUMENTS) return;
        String toRemove = null;
        for (Map.Entry<String, DocumentState> entry : documentCache.entrySet()) {
            if (!entry.getValue().dirty &&
                (activeFile == null || !entry.getKey().equals(activeFile.getAbsolutePath()))) {
                toRemove = entry.getKey();
                break;
            }
        }
        if (toRemove != null) documentCache.remove(toRemove);
    }

    public boolean saveActiveFile(boolean showSuccess) {
        if (activeFile == null) {
            Toast.makeText(context, R.string.editor_no_file_open, Toast.LENGTH_SHORT).show();
            return false;
        }
        try {
            String content = editor.getText().toString();
            writeText(activeFile, content);
            DocumentState state = documentCache.get(activeFile.getAbsolutePath());
            if (state != null) {
                state.content = content;
                state.dirty = false;
            }
            updateFileTabs();
            listener.onSaveStateChanged(true, false);
            if (showSuccess) Toast.makeText(context, R.string.editor_saved, Toast.LENGTH_SHORT).show();
            return true;
        }
        catch (IOException e) {
            Toast.makeText(context, context.getString(R.string.editor_save_failed) + ": " + e.getMessage(),
                Toast.LENGTH_LONG).show();
            return false;
        }
    }

    public boolean saveAllDirtyFiles() {
        snapshotActiveBuffer();
        for (File file : openFiles) {
            DocumentState state = documentCache.get(file.getAbsolutePath());
            if (state != null && state.dirty) {
                try {
                    writeText(file, state.content);
                    state.dirty = false;
                }
                catch (IOException e) {
                    Toast.makeText(context, context.getString(R.string.editor_save_failed) + ": " + e.getMessage(),
                        Toast.LENGTH_LONG).show();
                    return false;
                }
            }
        }
        updateFileTabs();
        listener.onSaveStateChanged(activeFile != null, isActiveFileDirty());
        Toast.makeText(context, R.string.editor_saved, Toast.LENGTH_SHORT).show();
        return true;
    }

    public void closeFile(File file) {
        DocumentState state = documentCache.get(file.getAbsolutePath());
        boolean fileDirty = file.equals(activeFile) ? isActiveFileDirty() : (state != null && state.dirty);
        if (fileDirty) {
            new AlertDialog.Builder(context)
                .setMessage(R.string.editor_save_changes)
                .setPositiveButton(R.string.editor_save, (dialog, which) -> {
                    if (file.equals(activeFile)) {
                        if (saveActiveFile(false)) closeFileNow(file);
                    }
                    else if (state != null) {
                        try {
                            writeText(file, state.content);
                            state.dirty = false;
                            closeFileNow(file);
                        }
                        catch (IOException e) {
                            Toast.makeText(context, context.getString(R.string.editor_save_failed) + ": " + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton(R.string.editor_discard, (dialog, which) -> closeFileNow(file))
                .setNeutralButton(R.string.cancel, null)
                .show();
        }
        else {
            closeFileNow(file);
        }
    }

    private void closeFileNow(File file) {
        documentCache.remove(file.getAbsolutePath());
        openFiles.remove(file);
        if (file.equals(activeFile)) {
            setActiveFile(openFiles.isEmpty() ? null : openFiles.get(0));
        }
        else {
            updateFileTabs();
        }
    }

    public void closeOtherTabs(File keepFile) {
        ArrayList<File> toClose = new ArrayList<>();
        for (File file : openFiles) {
            if (!file.equals(keepFile)) toClose.add(file);
        }
        for (File file : toClose) {
            DocumentState state = documentCache.get(file.getAbsolutePath());
            if (state == null || !state.dirty) {
                documentCache.remove(file.getAbsolutePath());
                openFiles.remove(file);
            }
        }
        if (!keepFile.equals(activeFile) && openFiles.contains(keepFile)) {
            openFile(keepFile);
        }
        else {
            updateFileTabs();
        }
    }

    public void handleRenamedNode(File oldNode, File newNode) throws IOException {
        snapshotActiveBuffer();
        ArrayList<File> updatedOpen = new ArrayList<>();
        for (File f : openFiles) {
            if (isDescendantOrSame(oldNode, f)) {
                File replacement = replacePathPrefix(f, oldNode, newNode);
                DocumentState state = documentCache.remove(f.getAbsolutePath());
                if (state != null) documentCache.put(replacement.getAbsolutePath(), state);
                updatedOpen.add(replacement);
            }
            else {
                updatedOpen.add(f);
            }
        }
        openFiles.clear();
        openFiles.addAll(updatedOpen);
        if (activeFile != null && isDescendantOrSame(oldNode, activeFile)) {
            activeFile = replacePathPrefix(activeFile, oldNode, newNode);
        }
        updateFileTabs();
    }

    public void handleDeletedNode(File node) throws IOException {
        ArrayList<File> remaining = new ArrayList<>();
        for (File f : openFiles) {
            if (isDescendantOrSame(node, f)) {
                documentCache.remove(f.getAbsolutePath());
            }
            else {
                remaining.add(f);
            }
        }
        openFiles.clear();
        openFiles.addAll(remaining);
        if (activeFile != null && isDescendantOrSame(node, activeFile)) {
            setActiveFile(openFiles.isEmpty() ? null : openFiles.get(0));
        }
        else {
            updateFileTabs();
        }
    }

    public void replaceActiveFileReference(File oldFile, File newFile) {
        int idx = openFiles.indexOf(oldFile);
        if (idx >= 0) openFiles.set(idx, newFile);
        DocumentState state = documentCache.remove(oldFile.getAbsolutePath());
        if (state != null) documentCache.put(newFile.getAbsolutePath(), state);
        if (oldFile.equals(activeFile)) activeFile = newFile;
        updateFileTabs();
    }

    public void updateFileTabs() {
        fileTabsLayout.removeAllViews();
        if (projectRoot == null) return;
        for (File file : openFiles) {
            LinearLayout tab = new LinearLayout(context);
            tab.setGravity(Gravity.CENTER_VERTICAL);
            tab.setOrientation(LinearLayout.HORIZONTAL);
            tab.setSelected(file.equals(activeFile));
            tab.setBackgroundResource(R.drawable.ide_tab_background);
            LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
            tabParams.setMarginEnd(dp(4));
            fileTabsLayout.addView(tab, tabParams);

            DocumentState state = documentCache.get(file.getAbsolutePath());
            boolean fileDirty = state != null && state.dirty;

            TextView title = new TextView(context);
            String relativeName = projectRoot.toURI().relativize(file.toURI()).getPath();
            title.setText(relativeName + (fileDirty ? " ●" : ""));
            title.setTextColor(file.equals(activeFile)
                ? context.getColor(R.color.ide_accent_teal)
                : context.getColor(R.color.ide_text_primary));
            title.setTextSize(12);
            title.setGravity(Gravity.CENTER_VERTICAL);
            title.setCompoundDrawablesRelativeWithIntrinsicBounds(getFileTabIconRes(relativeName), 0, 0, 0);
            title.setCompoundDrawablePadding(dp(6));
            title.setPadding(dp(10), 0, dp(4), 0);
            tab.addView(title);
            title.setOnClickListener(view -> openFile(file));
            title.setOnLongClickListener(view -> {
                showTabMenu(file, view);
                return true;
            });

            TextView close = new TextView(context);
            close.setText("×");
            close.setTextColor(context.getColor(R.color.ide_text_secondary));
            close.setTextSize(13);
            close.setGravity(Gravity.CENTER);
            close.setPadding(dp(8), 0, dp(8), 0);
            tab.addView(close);
            close.setOnClickListener(view -> closeFile(file));
        }
    }

    private void showTabMenu(File file, View anchor) {
        PopupMenu menu = new PopupMenu(context, anchor);
        menu.getMenu().add(0, 1, 0, R.string.editor_close_tab);
        menu.getMenu().add(0, 2, 1, R.string.editor_close_other_tabs);
        menu.getMenu().add(0, 3, 2, R.string.editor_save_all);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                closeFile(file);
                return true;
            }
            if (item.getItemId() == 2) {
                closeOtherTabs(file);
                return true;
            }
            if (item.getItemId() == 3) {
                saveAllDirtyFiles();
                return true;
            }
            return false;
        });
        menu.show();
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

    private boolean isDescendantOrSame(File parent, File child) throws IOException {
        String parentPath = parent.getCanonicalPath();
        String childPath = child.getCanonicalPath();
        return childPath.equals(parentPath) || childPath.startsWith(parentPath + File.separator);
    }

    private File replacePathPrefix(File file, File oldRoot, File newRoot) throws IOException {
        String relative = oldRoot.getCanonicalFile().toURI().relativize(file.getCanonicalFile().toURI()).getPath();
        return new File(newRoot, relative);
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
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

    private static void writeText(File file, String text) throws IOException {
        try (OutputStreamWriter writer = new OutputStreamWriter(
            new FileOutputStream(file), StandardCharsets.UTF_8)) {
            writer.write(text);
        }
    }
}
