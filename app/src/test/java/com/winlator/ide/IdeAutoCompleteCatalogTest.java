package com.winlator.ide;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import static org.junit.Assert.*;

public class IdeAutoCompleteCatalogTest {
    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void testResolveScopeForFile() {
        assertEquals("source.cpp", IdeAutoCompleteCatalog.resolveScopeForFile(new File("main.cpp")));
        assertEquals("source.c", IdeAutoCompleteCatalog.resolveScopeForFile(new File("main.c")));
        assertEquals("source.cpp", IdeAutoCompleteCatalog.resolveScopeForFile(new File("player.hpp")));
        assertEquals("source.batchfile", IdeAutoCompleteCatalog.resolveScopeForFile(new File("build.bat")));
        assertEquals("source.json", IdeAutoCompleteCatalog.resolveScopeForFile(new File("config.json")));
        assertEquals("text.html.markdown", IdeAutoCompleteCatalog.resolveScopeForFile(new File("README.md")));
    }

    @Test
    public void testQueryAndIncludeSuggestions() throws Exception {
        File projectDir = tempFolder.newFolder("SampleProj");
        File srcDir = new File(projectDir, "src");
        assertTrue(srcDir.mkdirs());
        File headerFile = new File(srcDir, "player.h");
        Files.write(headerFile.toPath(),
                "struct PlayerStats { int hp; };\nvoid movePlayer(int dx);\n".getBytes(StandardCharsets.UTF_8));

        IdeAutoCompleteCatalog.ProjectIndex index = IdeAutoCompleteCatalog.scanProject(projectDir);

        List<IdeAutoCompleteCatalog.Suggestion> cppHits =
            IdeAutoCompleteCatalog.query(IdeAutoCompleteCatalog.SCOPE_CPP, "console", "movePl", "movePl", index);
        assertFalse(cppHits.isEmpty());
        assertEquals("movePlayer", cppHits.get(0).label);

        List<IdeAutoCompleteCatalog.Suggestion> includeHits =
            IdeAutoCompleteCatalog.query(IdeAutoCompleteCatalog.SCOPE_CPP, "console", "#include \"play", "play", index);
        assertFalse(includeHits.isEmpty());
        assertTrue(includeHits.get(0).commitText.contains("player.h"));

        List<IdeAutoCompleteCatalog.Suggestion> batHits =
            IdeAutoCompleteCatalog.query(IdeAutoCompleteCatalog.SCOPE_BAT, "console", "echo", "echo", null);
        assertFalse(batHits.isEmpty());
    }
}
