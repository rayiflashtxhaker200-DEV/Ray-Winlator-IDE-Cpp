package com.winlator.ide;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.winlator.R;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Locale;

public final class ProjectTreeAdapter extends RecyclerView.Adapter<ProjectTreeAdapter.NodeViewHolder> {
    public interface Listener {
        void onFileSelected(File file);
        void onNodeOptions(File file, View anchor);
    }

    private static final class Node {
        final File file;
        final int depth;
        final boolean directory;

        Node(File file, int depth) {
            this.file = file;
            this.depth = depth;
            this.directory = file.isDirectory();
        }
    }

    private final Listener listener;
    private final ArrayList<Node> visibleNodes = new ArrayList<>();
    private final HashSet<String> expandedDirectories = new HashSet<>();
    private File projectRoot;
    private File activeFile;
    private String projectName = "";

    public ProjectTreeAdapter(Listener listener) {
        this.listener = listener;
    }

    public void setProject(File root, String name, File selectedFile) {
        boolean changedProject = projectRoot == null || !projectRoot.equals(root);
        projectRoot = root;
        projectName = name;
        activeFile = selectedFile;
        if (changedProject) {
            expandedDirectories.clear();
            expandedDirectories.add(root.getAbsolutePath());
            for (String commonDirectory : new String[]{"src", "include", "assets"}) {
                File directory = new File(root, commonDirectory);
                if (directory.isDirectory()) expandedDirectories.add(directory.getAbsolutePath());
            }
        }
        rebuild();
    }

    public void setActiveFile(File file) {
        activeFile = file;
        rebuild();
    }

    private void rebuild() {
        visibleNodes.clear();
        if (projectRoot != null && projectRoot.isDirectory()) {
            visibleNodes.add(new Node(projectRoot, 0));
            addChildren(projectRoot, 1);
        }
        notifyDataSetChanged();
    }

    private void addChildren(File directory, int depth) {
        if (!expandedDirectories.contains(directory.getAbsolutePath())) return;
        File[] children = directory.listFiles();
        if (children == null) return;
        Arrays.sort(children, Comparator
            .comparing(File::isFile)
            .thenComparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File child : children) {
            if (child.isDirectory() && isIgnoredDirectory(child.getName())) continue;
            if (child.isFile() && child.getName().equalsIgnoreCase("project.json")) continue;
            visibleNodes.add(new Node(child, depth));
            if (child.isDirectory()) addChildren(child, depth + 1);
        }
    }

    private boolean isIgnoredDirectory(String name) {
        String lowerName = name.toLowerCase(Locale.ROOT);
        return lowerName.equals(".git") || lowerName.equals(".vs") ||
            lowerName.equals(".idea") || lowerName.equals(".winlator") ||
            lowerName.equals("compiler") || lowerName.equals("projects") ||
            lowerName.startsWith(".import-") || lowerName.startsWith("cmake-build-");
    }

    @NonNull
    @Override
    public NodeViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        TextView textView = new TextView(parent.getContext());
        textView.setLayoutParams(new RecyclerView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(parent, 38)));
        textView.setGravity(Gravity.CENTER_VERTICAL);
        textView.setSingleLine(true);
        textView.setTextSize(13);
        textView.setPadding(dp(parent, 10), 0, dp(parent, 8), 0);
        textView.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        return new NodeViewHolder(textView);
    }

    @Override
    public void onBindViewHolder(@NonNull NodeViewHolder holder, int position) {
        Node node = visibleNodes.get(position);
        TextView view = (TextView) holder.itemView;
        boolean expanded = node.directory && expandedDirectories.contains(node.file.getAbsolutePath());
        String marker = node.directory ? (expanded ? "▾ " : "▸ ") : "";
        String name = node.file.equals(projectRoot) ? projectName : node.file.getName();
        boolean isActive = node.file.equals(activeFile);
        view.setText(marker + name);
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(resolveNodeIcon(node), 0, 0, 0);
        view.setCompoundDrawablePadding(dp(view, 8));
        view.setPadding(dp(view, 10 + node.depth * 14), 0, dp(view, 8), 0);
        view.setTypeface(node.directory ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        view.setTextColor(isActive ? Color.rgb(88, 210, 192) : Color.rgb(220, 226, 232));
        if (isActive) view.setBackgroundResource(R.drawable.ide_tree_item_active);
        else view.setBackgroundColor(Color.TRANSPARENT);
        view.setOnClickListener(clicked -> {
            if (node.directory) {
                String path = node.file.getAbsolutePath();
                if (expandedDirectories.contains(path)) expandedDirectories.remove(path);
                else expandedDirectories.add(path);
                rebuild();
            }
            else listener.onFileSelected(node.file);
        });
        view.setOnLongClickListener(clicked -> {
            listener.onNodeOptions(node.file, view);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return visibleNodes.size();
    }

    private int resolveNodeIcon(Node node) {
        if (node.directory) return R.drawable.ic_ide_folder;
        String lower = node.file.getName().toLowerCase(Locale.ROOT);
        if (lower.endsWith(".exe") || lower.endsWith(".bat") || lower.endsWith(".ps1")) {
            return R.drawable.ic_ide_terminal;
        }
        if (lower.endsWith(".a") || lower.endsWith(".lib") || lower.endsWith(".o")) {
            return R.drawable.ic_ide_library;
        }
        if (lower.endsWith(".dll") || lower.endsWith(".json") || lower.endsWith(".cmake") ||
            lower.endsWith(".ini")) {
            return R.drawable.ic_ide_dll;
        }
        return R.drawable.ic_ide_code;
    }

    private int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }

    static final class NodeViewHolder extends RecyclerView.ViewHolder {
        NodeViewHolder(@NonNull View itemView) {
            super(itemView);
        }
    }
}
