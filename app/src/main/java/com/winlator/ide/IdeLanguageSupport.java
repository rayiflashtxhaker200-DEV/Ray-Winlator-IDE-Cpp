package com.winlator.ide;

import android.content.Context;
import android.os.Bundle;

import androidx.annotation.NonNull;

import org.eclipse.tm4e.core.grammar.IGrammar;
import org.eclipse.tm4e.core.registry.IThemeSource;
import org.eclipse.tm4e.languageconfiguration.internal.model.LanguageConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.lang.Language;
import io.github.rosemoe.sora.lang.completion.CompletionHelper;
import io.github.rosemoe.sora.lang.completion.CompletionItemKind;
import io.github.rosemoe.sora.lang.completion.CompletionPublisher;
import io.github.rosemoe.sora.lang.completion.SimpleCompletionItem;
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel;
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver;
import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.ContentReference;

/**
 * Manages TextMate grammars, themes, and project-aware code completion for Sora Editor.
 */
public final class IdeLanguageSupport {
    private static boolean initialized;

    private volatile IdeAutoCompleteCatalog.ProjectIndex projectIndex =
        IdeAutoCompleteCatalog.ProjectIndex.empty();
    private TextMateColorScheme colorScheme;

    public TextMateColorScheme ensureInitialized(Context context) throws Exception {
        if (!initialized) {
            FileProviderRegistry.getInstance().addFileProvider(
                new AssetsFileResolver(context.getAssets()));
            String themePath = "ide/textmate/theme.json";
            IThemeSource themeSource = IThemeSource.fromInputStream(
                FileProviderRegistry.getInstance().tryGetInputStream(themePath), themePath, null);
            if (themeSource == null) throw new IOException("Unable to load the editor color theme");
            ThemeRegistry themeRegistry = ThemeRegistry.getInstance();
            themeRegistry.loadTheme(new ThemeModel(themeSource, "Winlator IDE Dark"));
            GrammarRegistry.getInstance().loadGrammars("ide/textmate/languages.json");
            initialized = true;
        }
        if (colorScheme == null) {
            colorScheme = TextMateColorScheme.create(ThemeRegistry.getInstance());
        }
        return colorScheme;
    }

    public TextMateColorScheme getColorScheme() {
        return colorScheme;
    }

    public void refreshProjectIndexAsync(File projectRoot) {
        if (projectRoot == null || !projectRoot.isDirectory()) {
            projectIndex = IdeAutoCompleteCatalog.ProjectIndex.empty();
            return;
        }
        new Thread(() -> projectIndex = IdeAutoCompleteCatalog.scanProject(projectRoot),
            "WinlatorIDE-SymbolScan").start();
    }

    public Language createLanguageForFile(File file, String projectType) {
        if (file == null || colorScheme == null) return new EmptyLanguage();
        String scope = IdeAutoCompleteCatalog.resolveScopeForFile(file);
        if (scope == null) return new EmptyLanguage();

        GrammarRegistry grammarRegistry = GrammarRegistry.getInstance();
        ThemeRegistry themeRegistry = ThemeRegistry.getInstance();
        IGrammar grammar = grammarRegistry.findGrammar(scope);
        if (grammar == null) return new EmptyLanguage();

        LanguageConfiguration config = grammarRegistry.findLanguageConfiguration(scope);
        IdeTextMateLanguage language = new IdeTextMateLanguage(
            grammar, config, grammarRegistry, themeRegistry, scope, projectType);
        language.setCompleterKeywords(
            IdeAutoCompleteCatalog.getKeywordArrayForScope(scope, projectType));
        return language;
    }

    private final class IdeTextMateLanguage extends TextMateLanguage {
        private final String scope;
        private final String projectType;

        IdeTextMateLanguage(IGrammar grammar, LanguageConfiguration languageConfiguration,
                            GrammarRegistry grammarRegistry, ThemeRegistry themeRegistry,
                            String scope, String projectType) {
            super(grammar, languageConfiguration, grammarRegistry, themeRegistry, true);
            this.scope = scope;
            this.projectType = projectType;
        }

        @Override
        public void requireAutoComplete(@NonNull ContentReference content,
                                        @NonNull CharPosition position,
                                        @NonNull CompletionPublisher publisher,
                                        @NonNull Bundle extraArguments) {
            if (!isAutoCompleteEnabled()) return;

            String linePrefix = "";
            try {
                String line = content.getLine(position.line).toString();
                int end = Math.min(position.column, line.length());
                linePrefix = line.substring(0, end);
            }
            catch (RuntimeException ignored) {}

            String tokenPrefix = CompletionHelper.computePrefix(content, position, ch ->
                Character.isLetterOrDigit(ch) || ch == '_' || ch == '#' || ch == ':');

            List<IdeAutoCompleteCatalog.Suggestion> catalogItems =
                IdeAutoCompleteCatalog.query(scope, projectType, linePrefix, tokenPrefix, projectIndex);

            Set<String> emittedLabels = new LinkedHashSet<>();
            int replaceLength = extractCurrentWordLength(linePrefix, tokenPrefix);
            boolean includeContext = linePrefix.contains("#include");
            for (IdeAutoCompleteCatalog.Suggestion item : catalogItems) {
                emittedLabels.add(item.label);
                SimpleCompletionItem completion = new SimpleCompletionItem(
                    item.label, item.detail, replaceLength, item.commitText);
                completion.kind(mapKind(item.kind));
                publisher.addItem(completion);
            }

            if (includeContext) {
                if (!emittedLabels.isEmpty()) publisher.updateList();
                return;
            }

            if (emittedLabels.isEmpty()) {
                super.requireAutoComplete(content, position, publisher, extraArguments);
            }
            else {
                CompletionPublisher bufferCollector = new CompletionPublisher(
                    new android.os.Handler(android.os.Looper.getMainLooper()),
                    () -> {},
                    Integer.MAX_VALUE
                );
                super.requireAutoComplete(content, position, bufferCollector, extraArguments);
                for (io.github.rosemoe.sora.lang.completion.CompletionItem item : bufferCollector.getItems()) {
                    String label = item.label != null ? item.label.toString() : "";
                    if (!label.isEmpty() && emittedLabels.add(label)) {
                        publisher.addItem(item);
                    }
                }
                publisher.updateList();
            }
        }

        private int extractCurrentWordLength(String linePrefix, String tokenPrefix) {
            if (linePrefix != null) {
                int lt = linePrefix.lastIndexOf('<');
                int quote = linePrefix.lastIndexOf('"');
                int includeIdx = linePrefix.indexOf("#include");
                if (includeIdx >= 0 && (lt > includeIdx || quote > includeIdx)) {
                    int sep = Math.max(lt, quote);
                    return Math.max(0, linePrefix.length() - sep - 1);
                }
            }
            return tokenPrefix != null ? tokenPrefix.length() : 0;
        }

        private CompletionItemKind mapKind(IdeAutoCompleteCatalog.Kind kind) {
            switch (kind) {
                case KEYWORD:
                    return CompletionItemKind.Keyword;
                case FUNCTION:
                    return CompletionItemKind.Function;
                case TYPE:
                case PROJECT_SYMBOL:
                    return CompletionItemKind.Class;
                case CONSTANT:
                    return CompletionItemKind.Constant;
                case HEADER:
                    return CompletionItemKind.File;
                case SNIPPET:
                default:
                    return CompletionItemKind.Snippet;
            }
        }
    }
}
