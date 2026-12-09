package com.winlator.ide;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java code completion catalog, project symbol scanner, and context-aware suggestion ranker.
 */
public final class IdeAutoCompleteCatalog {
    public enum Kind {
        KEYWORD,
        FUNCTION,
        TYPE,
        CONSTANT,
        SNIPPET,
        HEADER,
        PROJECT_SYMBOL
    }

    public static final class Suggestion {
        public final String label;
        public final String detail;
        public final String commitText;
        public final Kind kind;

        public Suggestion(String label, String detail, String commitText, Kind kind) {
            this.label = label;
            this.detail = detail;
            this.commitText = commitText;
            this.kind = kind;
        }
    }

    public static final class ProjectIndex {
        public final List<String> headers;
        public final List<Suggestion> symbols;

        public ProjectIndex(List<String> headers, List<Suggestion> symbols) {
            this.headers = Collections.unmodifiableList(headers);
            this.symbols = Collections.unmodifiableList(symbols);
        }

        public static ProjectIndex empty() {
            return new ProjectIndex(Collections.emptyList(), Collections.emptyList());
        }
    }

    public static final String SCOPE_C = "source.c";
    public static final String SCOPE_CPP = "source.cpp";
    public static final String SCOPE_BAT = "source.batchfile";
    public static final String SCOPE_JSON = "source.json";
    public static final String SCOPE_MARKDOWN = "text.html.markdown";

    private static final int MAX_INDEXED_FILES = 60;
    private static final long MAX_INDEXED_FILE_BYTES = 256L * 1024L;
    private static final int MAX_SUGGESTIONS = 40;

    private static final Pattern INCLUDE_PATTERN =
        Pattern.compile("^\\s*#\\s*include\\s*([<\"])([^>\"]*)$");
    private static final Pattern TYPE_DECL_PATTERN =
        Pattern.compile("\\b(?:class|struct|enum(?:\\s+class)?)\\s+([A-Za-z_][A-Za-z0-9_]*)");
    private static final Pattern DEFINE_PATTERN =
        Pattern.compile("(?m)^\\s*#\\s*define\\s+([A-Za-z_][A-Za-z0-9_]*)");
    private static final Pattern FUNC_DECL_PATTERN =
        Pattern.compile("(?m)^[A-Za-z_][A-Za-z0-9_:\\s*&<>]*\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*\\([^;{}]*\\)\\s*(?:const)?\\s*(?:\\{|;)");

    private static final List<String> STD_HEADERS = Arrays.asList(
        "iostream", "vector", "string", "algorithm", "memory", "cmath", "cstdio",
        "cstdlib", "cstring", "cstdint", "fstream", "sstream", "array", "map",
        "unordered_map", "set", "thread", "chrono", "stdio.h", "stdlib.h",
        "string.h", "math.h", "stdint.h", "stdbool.h", "windows.h", "raylib.h"
    );

    private static final List<Suggestion> C_BASE_SUGGESTIONS = buildCBaseSuggestions();
    private static final List<Suggestion> CPP_EXTRA_SUGGESTIONS = buildCppExtraSuggestions();
    private static final List<Suggestion> RAYLIB_SUGGESTIONS = buildRaylibSuggestions();
    private static final List<Suggestion> WIN32_SUGGESTIONS = buildWin32Suggestions();
    private static final List<Suggestion> BAT_SUGGESTIONS = buildBatchSuggestions();
    private static final List<Suggestion> JSON_SUGGESTIONS = buildJsonSuggestions();
    private static final List<Suggestion> MARKDOWN_SUGGESTIONS = buildMarkdownSuggestions();

    private static final Map<String, ProjectIndex> PROJECT_INDEX_CACHE = new ConcurrentHashMap<>();

    private IdeAutoCompleteCatalog() {}

    public static ProjectIndex getOrScanProject(File projectRoot) {
        if (projectRoot == null || !projectRoot.isDirectory()) return ProjectIndex.empty();
        String key = projectRoot.getAbsolutePath();
        ProjectIndex cached = PROJECT_INDEX_CACHE.get(key);
        if (cached != null) return cached;
        ProjectIndex scanned = scanProject(projectRoot);
        PROJECT_INDEX_CACHE.put(key, scanned);
        return scanned;
    }

    public static void invalidateProjectCache(File projectRoot) {
        if (projectRoot == null) return;
        PROJECT_INDEX_CACHE.remove(projectRoot.getAbsolutePath());
    }

    public static String resolveScopeForFile(File file) {
        if (file == null) return null;
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".c")) return SCOPE_C;
        if (name.endsWith(".cpp") || name.endsWith(".cc") || name.endsWith(".cxx") ||
            name.endsWith(".h") || name.endsWith(".hpp") || name.endsWith(".hh") ||
            name.endsWith(".hxx")) {
            return SCOPE_CPP;
        }
        if (name.endsWith(".bat") || name.endsWith(".cmd")) return SCOPE_BAT;
        if (name.endsWith(".json")) return SCOPE_JSON;
        if (name.endsWith(".md")) return SCOPE_MARKDOWN;
        return null;
    }

    public static String[] getKeywordArrayForScope(String scope, String projectType) {
        Set<String> keywords = new LinkedHashSet<>();
        for (Suggestion s : getBaseCatalog(scope, projectType)) {
            if (!s.label.contains(" ") && !s.label.contains("#")) {
                keywords.add(s.label);
            }
        }
        return keywords.toArray(new String[0]);
    }

    public static ProjectIndex scanProject(File projectRoot) {
        if (projectRoot == null || !projectRoot.isDirectory()) return ProjectIndex.empty();
        List<File> files = new ArrayList<>();
        collectIndexableFiles(projectRoot, files);
        files.sort(Comparator.comparing(File::getAbsolutePath, String.CASE_INSENSITIVE_ORDER));

        List<String> headers = new ArrayList<>();
        Map<String, Suggestion> symbolMap = new LinkedHashMap<>();
        int count = 0;
        for (File file : files) {
            if (count >= MAX_INDEXED_FILES) break;
            String relative = projectRoot.toURI().relativize(file.toURI()).getPath();
            if (isHeaderFileName(file.getName())) {
                headers.add(relative);
            }
            if (file.length() > MAX_INDEXED_FILE_BYTES) continue;
            count++;
            try {
                String content = readText(file);
                extractSymbols(content, relative, symbolMap);
            }
            catch (IOException ignored) {}
        }
        ProjectIndex scanned = new ProjectIndex(headers, new ArrayList<>(symbolMap.values()));
        PROJECT_INDEX_CACHE.put(projectRoot.getAbsolutePath(), scanned);
        return scanned;
    }

    public static List<Suggestion> query(String scope, String projectType,
                                         String linePrefix, String tokenPrefix,
                                         ProjectIndex projectIndex) {
        if (scope == null) return Collections.emptyList();
        ProjectIndex index = projectIndex != null ? projectIndex : ProjectIndex.empty();

        if ((SCOPE_C.equals(scope) || SCOPE_CPP.equals(scope)) && linePrefix != null) {
            Matcher includeMatcher = INCLUDE_PATTERN.matcher(linePrefix);
            if (includeMatcher.find()) {
                String delimiter = includeMatcher.group(1);
                String typedHeader = includeMatcher.group(2) != null ? includeMatcher.group(2) : "";
                return queryHeaders(delimiter, typedHeader, index.headers);
            }
        }

        String prefix = tokenPrefix == null ? "" : tokenPrefix.trim();
        if (prefix.isEmpty()) return Collections.emptyList();

        List<Suggestion> candidates = new ArrayList<>(getBaseCatalog(scope, projectType));
        if (SCOPE_C.equals(scope) || SCOPE_CPP.equals(scope)) {
            candidates.addAll(index.symbols);
        }
        return rankMatches(candidates, prefix);
    }

    private static List<Suggestion> queryHeaders(String delimiter, String typedHeader,
                                                 List<String> projectHeaders) {
        List<Suggestion> candidates = new ArrayList<>();
        String closing = "<".equals(delimiter) ? ">" : "\"";
        if ("\"".equals(delimiter)) {
            for (String header : projectHeaders) {
                candidates.add(new Suggestion(header, "Project header", header + closing, Kind.HEADER));
            }
        }
        for (String stdHeader : STD_HEADERS) {
            candidates.add(new Suggestion(stdHeader, "Standard / SDK header", stdHeader + closing, Kind.HEADER));
        }
        if ("<".equals(delimiter)) {
            for (String header : projectHeaders) {
                candidates.add(new Suggestion(header, "Project header", header + closing, Kind.HEADER));
            }
        }
        if (typedHeader.isEmpty()) {
            return candidates.subList(0, Math.min(MAX_SUGGESTIONS, candidates.size()));
        }
        return rankMatches(candidates, typedHeader);
    }

    private static List<Suggestion> rankMatches(List<Suggestion> candidates, String prefix) {
        String lowerPrefix = prefix.toLowerCase(Locale.ROOT);
        List<Suggestion> exactPrefix = new ArrayList<>();
        List<Suggestion> caseInsensitivePrefix = new ArrayList<>();
        List<Suggestion> substringMatches = new ArrayList<>();
        Set<String> seenLabels = new LinkedHashSet<>();

        for (Suggestion item : candidates) {
            if (!seenLabels.add(item.label)) continue;
            if (item.label.startsWith(prefix)) {
                exactPrefix.add(item);
            }
            else if (item.label.toLowerCase(Locale.ROOT).startsWith(lowerPrefix)) {
                caseInsensitivePrefix.add(item);
            }
            else if (prefix.length() >= 2 &&
                item.label.toLowerCase(Locale.ROOT).contains(lowerPrefix)) {
                substringMatches.add(item);
            }
        }

        List<Suggestion> result = new ArrayList<>(MAX_SUGGESTIONS);
        appendUpTo(result, exactPrefix);
        appendUpTo(result, caseInsensitivePrefix);
        appendUpTo(result, substringMatches);
        return result;
    }

    private static void appendUpTo(List<Suggestion> target, List<Suggestion> source) {
        for (Suggestion item : source) {
            if (target.size() >= MAX_SUGGESTIONS) return;
            target.add(item);
        }
    }

    private static List<Suggestion> getBaseCatalog(String scope, String projectType) {
        if (SCOPE_BAT.equals(scope)) return BAT_SUGGESTIONS;
        if (SCOPE_JSON.equals(scope)) return JSON_SUGGESTIONS;
        if (SCOPE_MARKDOWN.equals(scope)) return MARKDOWN_SUGGESTIONS;

        List<Suggestion> list = new ArrayList<>();
        if (IdeProject.TYPE_RAYLIB.equals(projectType)) {
            list.addAll(RAYLIB_SUGGESTIONS);
        }
        else if (IdeProject.TYPE_WIN32.equals(projectType)) {
            list.addAll(WIN32_SUGGESTIONS);
        }
        if (SCOPE_CPP.equals(scope)) {
            list.addAll(CPP_EXTRA_SUGGESTIONS);
        }
        list.addAll(C_BASE_SUGGESTIONS);
        if (!IdeProject.TYPE_RAYLIB.equals(projectType)) {
            list.addAll(RAYLIB_SUGGESTIONS);
        }
        if (!IdeProject.TYPE_WIN32.equals(projectType)) {
            list.addAll(WIN32_SUGGESTIONS);
        }
        return list;
    }

    private static void collectIndexableFiles(File directory, List<File> files) {
        File[] children = directory.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.isDirectory()) {
                if (!isIgnoredDirectory(child.getName())) collectIndexableFiles(child, files);
            }
            else if (isHeaderFileName(child.getName()) || isSourceFileName(child.getName())) {
                files.add(child);
            }
        }
    }

    private static void extractSymbols(String content, String relativePath,
                                       Map<String, Suggestion> symbolMap) {
        Matcher typeMatcher = TYPE_DECL_PATTERN.matcher(content);
        while (typeMatcher.find()) {
            String name = typeMatcher.group(1);
            symbolMap.putIfAbsent(name,
                new Suggestion(name, "Type in " + relativePath, name, Kind.PROJECT_SYMBOL));
        }

        Matcher defineMatcher = DEFINE_PATTERN.matcher(content);
        while (defineMatcher.find()) {
            String name = defineMatcher.group(1);
            symbolMap.putIfAbsent(name,
                new Suggestion(name, "Macro in " + relativePath, name, Kind.CONSTANT));
        }

        Matcher funcMatcher = FUNC_DECL_PATTERN.matcher(content);
        while (funcMatcher.find()) {
            String name = funcMatcher.group(1);
            if ("if".equals(name) || "for".equals(name) || "while".equals(name) ||
                "switch".equals(name) || "catch".equals(name) || "return".equals(name)) {
                continue;
            }
            symbolMap.putIfAbsent(name,
                new Suggestion(name, "Function in " + relativePath, name + "()", Kind.FUNCTION));
        }
    }

    private static boolean isHeaderFileName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".h") || lower.endsWith(".hpp") ||
            lower.endsWith(".hh") || lower.endsWith(".hxx");
    }

    private static boolean isSourceFileName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".c") || lower.endsWith(".cpp") ||
            lower.endsWith(".cc") || lower.endsWith(".cxx");
    }

    private static boolean isIgnoredDirectory(String name) {
        String lowerName = name.toLowerCase(Locale.ROOT);
        return lowerName.equals(".git") || lowerName.equals(".vs") ||
            lowerName.equals(".idea") || lowerName.equals("build") ||
            lowerName.equals("compiler") || lowerName.equals("projects") ||
            lowerName.startsWith(".import-") || lowerName.startsWith("cmake-build-");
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

    private static List<Suggestion> buildCBaseSuggestions() {
        List<Suggestion> items = new ArrayList<>();
        for (String kw : new String[]{
            "if", "else", "for", "while", "do", "switch", "case", "default",
            "break", "continue", "return", "struct", "enum", "union", "typedef",
            "const", "static", "extern", "volatile", "inline", "sizeof",
            "void", "int", "char", "short", "long", "float", "double", "signed", "unsigned",
            "size_t", "uint8_t", "uint16_t", "uint32_t", "uint64_t", "int32_t", "int64_t", "bool"
        }) {
            items.add(new Suggestion(kw, "C/C++ keyword", kw, Kind.KEYWORD));
        }
        items.add(new Suggestion("NULL", "Null pointer macro", "NULL", Kind.CONSTANT));
        items.add(new Suggestion("true", "Boolean true", "true", Kind.CONSTANT));
        items.add(new Suggestion("false", "Boolean false", "false", Kind.CONSTANT));
        items.add(new Suggestion("printf", "stdio formatted output", "printf(\"\")", Kind.FUNCTION));
        items.add(new Suggestion("snprintf", "stdio bounded format", "snprintf()", Kind.FUNCTION));
        items.add(new Suggestion("malloc", "Allocate memory", "malloc()", Kind.FUNCTION));
        items.add(new Suggestion("calloc", "Allocate zeroed memory", "calloc()", Kind.FUNCTION));
        items.add(new Suggestion("free", "Free allocated memory", "free()", Kind.FUNCTION));
        items.add(new Suggestion("memcpy", "Copy memory block", "memcpy()", Kind.FUNCTION));
        items.add(new Suggestion("memset", "Fill memory block", "memset()", Kind.FUNCTION));
        items.add(new Suggestion("strlen", "String length", "strlen()", Kind.FUNCTION));
        items.add(new Suggestion("main", "Program entry point snippet",
            "int main() {\n    \n    return 0;\n}", Kind.SNIPPET));
        items.add(new Suggestion("fori", "Indexed for-loop snippet",
            "for (int i = 0; i < n; i++) {\n    \n}", Kind.SNIPPET));
        items.add(new Suggestion("guard", "Header include guard", "#pragma once", Kind.SNIPPET));
        items.add(new Suggestion("#include", "Include header directive", "#include ", Kind.SNIPPET));
        items.add(new Suggestion("#define", "Preprocessor macro", "#define ", Kind.SNIPPET));
        return Collections.unmodifiableList(items);
    }

    private static List<Suggestion> buildCppExtraSuggestions() {
        List<Suggestion> items = new ArrayList<>();
        for (String kw : new String[]{
            "class", "namespace", "using", "public", "private", "protected",
            "virtual", "override", "final", "template", "typename", "auto",
            "constexpr", "nullptr", "new", "delete", "try", "catch", "throw",
            "static_cast", "dynamic_cast", "reinterpret_cast", "const_cast"
        }) {
            items.add(new Suggestion(kw, "C++ keyword", kw, Kind.KEYWORD));
        }
        items.add(new Suggestion("std::cout", "Standard output stream", "std::cout << ", Kind.FUNCTION));
        items.add(new Suggestion("std::cerr", "Standard error stream", "std::cerr << ", Kind.FUNCTION));
        items.add(new Suggestion("std::cin", "Standard input stream", "std::cin >> ", Kind.FUNCTION));
        items.add(new Suggestion("std::endl", "Newline and flush", "std::endl", Kind.CONSTANT));
        items.add(new Suggestion("std::string", "C++ string type", "std::string", Kind.TYPE));
        items.add(new Suggestion("std::vector", "Dynamic array container", "std::vector<>", Kind.TYPE));
        items.add(new Suggestion("std::unique_ptr", "Unique smart pointer", "std::unique_ptr<>", Kind.TYPE));
        items.add(new Suggestion("std::shared_ptr", "Shared smart pointer", "std::shared_ptr<>", Kind.TYPE));
        items.add(new Suggestion("std::make_unique", "Create unique_ptr", "std::make_unique<>()", Kind.FUNCTION));
        items.add(new Suggestion("std::sort", "Sort range", "std::sort()", Kind.FUNCTION));
        items.add(new Suggestion("classdef", "Class declaration snippet",
            "class ClassName {\npublic:\n    ClassName() = default;\nprivate:\n};\n", Kind.SNIPPET));
        return Collections.unmodifiableList(items);
    }

    private static List<Suggestion> buildRaylibSuggestions() {
        List<Suggestion> items = new ArrayList<>();
        for (String fn : new String[]{
            "InitWindow", "CloseWindow", "WindowShouldClose", "SetTargetFPS",
            "GetFrameTime", "GetTime", "GetScreenWidth", "GetScreenHeight",
            "BeginDrawing", "EndDrawing", "ClearBackground", "DrawText", "DrawFPS",
            "DrawRectangle", "DrawRectangleRec", "DrawCircle", "DrawLine",
            "LoadTexture", "UnloadTexture", "DrawTexture", "DrawTextureEx",
            "InitAudioDevice", "CloseAudioDevice", "LoadSound", "PlaySound",
            "IsKeyDown", "IsKeyPressed", "IsKeyReleased", "IsMouseButtonPressed",
            "GetMousePosition", "BeginMode2D", "EndMode2D", "CheckCollisionRecs"
        }) {
            items.add(new Suggestion(fn, "Raylib function", fn + "()", Kind.FUNCTION));
        }
        for (String type : new String[]{
            "Vector2", "Vector3", "Rectangle", "Color", "Texture2D", "Camera2D", "Sound", "Font", "Image"
        }) {
            items.add(new Suggestion(type, "Raylib struct", type, Kind.TYPE));
        }
        for (String color : new String[]{
            "RAYWHITE", "WHITE", "BLACK", "DARKGRAY", "LIGHTGRAY", "GRAY",
            "RED", "GREEN", "BLUE", "YELLOW", "ORANGE", "PURPLE", "SKYBLUE"
        }) {
            items.add(new Suggestion(color, "Raylib color", color, Kind.CONSTANT));
        }
        return Collections.unmodifiableList(items);
    }

    private static List<Suggestion> buildWin32Suggestions() {
        List<Suggestion> items = new ArrayList<>();
        for (String fn : new String[]{
            "WinMain", "RegisterClassW", "CreateWindowExW", "ShowWindow", "UpdateWindow",
            "GetMessageW", "PeekMessageW", "TranslateMessage", "DispatchMessageW",
            "DefWindowProcW", "PostQuitMessage", "MessageBoxW", "BeginPaint", "EndPaint",
            "InvalidateRect", "SetWindowTextW", "GetClientRect"
        }) {
            items.add(new Suggestion(fn, "Win32 API", fn + "()", Kind.FUNCTION));
        }
        for (String type : new String[]{
            "HWND", "HINSTANCE", "HDC", "MSG", "WNDCLASSW", "WNDCLASSEXW",
            "PAINTSTRUCT", "RECT", "LRESULT", "WPARAM", "LPARAM", "CALLBACK", "WINAPI"
        }) {
            items.add(new Suggestion(type, "Win32 type", type, Kind.TYPE));
        }
        for (String constant : new String[]{
            "WS_OVERLAPPEDWINDOW", "CW_USEDEFAULT", "WM_CREATE", "WM_PAINT",
            "WM_DESTROY", "WM_KEYDOWN", "WM_COMMAND", "MB_OK", "SW_SHOWDEFAULT"
        }) {
            items.add(new Suggestion(constant, "Win32 constant", constant, Kind.CONSTANT));
        }
        return Collections.unmodifiableList(items);
    }

    private static List<Suggestion> buildBatchSuggestions() {
        List<Suggestion> items = new ArrayList<>();
        for (String kw : new String[]{
            "@echo off", "echo", "set", "if", "if exist", "if errorlevel 1",
            "else", "for", "goto", "call", "exit /b", "cd /d", "pushd", "popd",
            "mkdir", "del /q", "copy /y", "rem", "pause", "title", "setlocal"
        }) {
            items.add(new Suggestion(kw, "Batch command", kw, Kind.KEYWORD));
        }
        return Collections.unmodifiableList(items);
    }

    private static List<Suggestion> buildJsonSuggestions() {
        List<Suggestion> items = new ArrayList<>();
        items.add(new Suggestion("true", "JSON boolean", "true", Kind.CONSTANT));
        items.add(new Suggestion("false", "JSON boolean", "false", Kind.CONSTANT));
        items.add(new Suggestion("null", "JSON null", "null", Kind.CONSTANT));
        for (String key : new String[]{
            "\"name\": \"\"", "\"entryPoint\": \"src/main.cpp\"", "\"compileAllCpp\": true",
            "\"includeDirs\": [\"include\"]", "\"compilerFlags\": \"-std=c++17 -O2\"",
            "\"linkerFlags\": \"\"", "\"projectType\": \"console\"", "\"runMode\": \"cli\""
        }) {
            items.add(new Suggestion(key, "JSON property", key, Kind.SNIPPET));
        }
        return Collections.unmodifiableList(items);
    }

    private static List<Suggestion> buildMarkdownSuggestions() {
        List<Suggestion> items = new ArrayList<>();
        items.add(new Suggestion("# ", "Heading 1", "# ", Kind.SNIPPET));
        items.add(new Suggestion("## ", "Heading 2", "## ", Kind.SNIPPET));
        items.add(new Suggestion("### ", "Heading 3", "### ", Kind.SNIPPET));
        items.add(new Suggestion("codeblock", "Fenced C++ block", "```cpp\n\n```", Kind.SNIPPET));
        items.add(new Suggestion("task", "Checklist item", "- [ ] ", Kind.SNIPPET));
        items.add(new Suggestion("table", "Markdown table",
            "| Column 1 | Column 2 |\n|---|---|\n| Value | Value |\n", Kind.SNIPPET));
        return Collections.unmodifiableList(items);
    }
}
