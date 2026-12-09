package com.winlator.ide;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

import static org.junit.Assert.*;

public class IdeProjectTest {
    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void testLoadOrCreateAndSave() throws Exception {
        File projectDir = tempFolder.newFolder("MyGame");
        IdeProject project = IdeProject.loadOrCreate(projectDir, "MyGame");
        assertNotNull(project);
        assertEquals("MyGame", project.getName());
        assertEquals("console", project.getProjectType());
        assertEquals(180, project.getBuildTimeoutSeconds());

        project.setProjectType("raylib");
        project.setCompilerFlags("-O2 -Wall");
        project.setBuildTimeoutSeconds(600);
        project.save();

        IdeProject reloaded = IdeProject.loadOrCreate(projectDir, "MyGame");
        assertEquals("raylib", reloaded.getProjectType());
        assertEquals("-O2 -Wall", reloaded.getCompilerFlags());
        assertEquals(600, reloaded.getBuildTimeoutSeconds());
        assertEquals(600_000L, reloaded.getBuildTimeoutMs());

        reloaded.setBuildTimeoutSeconds(0);
        assertEquals(0L, reloaded.getBuildTimeoutMs());
    }
}
