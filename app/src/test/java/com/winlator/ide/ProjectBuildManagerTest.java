package com.winlator.ide;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.*;

public class ProjectBuildManagerTest {
    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void testSanitizeCCompilerFlags() {
        String sanitized = ProjectBuildManager.sanitizeCCompilerFlags("-O2 -std=c++17 -Wall -fno-rtti");
        assertTrue(sanitized.contains("-O2"));
        assertTrue(sanitized.contains("-Wall"));
        assertFalse(sanitized.contains("-std=c++17"));
        assertFalse(sanitized.contains("-fno-rtti"));
    }

    @Test
    public void testIncrementalBuildAndCleanBuild() throws Exception {
        File editorDir = tempFolder.newFolder("WinlatorIDE");
        File projectDir = new File(editorDir, "IncProj");
        assertTrue(projectDir.mkdirs());

        File srcDir = new File(projectDir, "src");
        assertTrue(srcDir.mkdirs());
        File mainCpp = new File(srcDir, "main.cpp");
        Files.write(mainCpp.toPath(), "#include <iostream>\nint main() { return 0; }\n".getBytes(StandardCharsets.UTF_8));

        IdeProject project = IdeProject.loadOrCreate(projectDir, "IncProj");
        project.setEntryPoint("src/main.cpp");
        project.save();

        ProjectBuildManager manager = new ProjectBuildManager(editorDir, "D:\\WinlatorIDE");

        ProjectBuildManager.BuildPreparationResult first = manager.prepareExecution(project, mainCpp, "cli");
        assertEquals(1, first.getCompiledUnitCount());
        assertEquals(0, first.getSkippedUnitCount());

        // Simulate object compilation output
        File objFile = new File(projectDir, "build/.winlator/objects/src/main.cpp.o");
        assertTrue(objFile.getParentFile().mkdirs() || objFile.getParentFile().isDirectory());
        Files.write(objFile.toPath(), "obj".getBytes(StandardCharsets.UTF_8));
        // ensure object timestamp is newer than source
        objFile.setLastModified(System.currentTimeMillis() + 2000L);

        File outExe = new File(projectDir, "build/app.exe");
        Files.write(outExe.toPath(), "exe".getBytes(StandardCharsets.UTF_8));

        ProjectBuildManager.BuildPreparationResult second = manager.prepareExecution(project, mainCpp, "cli");
        assertEquals(0, second.getCompiledUnitCount());
        assertEquals(1, second.getSkippedUnitCount());

        manager.cleanBuild(project);
        assertFalse(outExe.exists());
        assertFalse(objFile.exists());
    }

    @Test
    public void testDepFileParsingAndOutdatedExecutableDetection() throws Exception {
        File editorDir = tempFolder.newFolder("WinlatorIDE_deps");
        File projectDir = new File(editorDir, "DepProj");
        assertTrue(projectDir.mkdirs());

        File srcDir = new File(projectDir, "src");
        assertTrue(srcDir.mkdirs());
        File header = new File(srcDir, "common.h");
        Files.write(header.toPath(), "#pragma once\n".getBytes(StandardCharsets.UTF_8));
        File mainCpp = new File(srcDir, "main.cpp");
        Files.write(mainCpp.toPath(), "#include \"common.h\"\nint main() { return 0; }\n".getBytes(StandardCharsets.UTF_8));

        IdeProject project = IdeProject.loadOrCreate(projectDir, "DepProj");
        project.setEntryPoint("src/main.cpp");
        project.save();

        ProjectBuildManager manager = new ProjectBuildManager(editorDir, "D:\\WinlatorIDE");
        manager.prepareExecution(project, mainCpp, "build-only");

        File objFile = new File(projectDir, "build/.winlator/objects/src/main.cpp.o");
        assertTrue(objFile.getParentFile().mkdirs() || objFile.getParentFile().isDirectory());
        Files.write(objFile.toPath(), "obj".getBytes(StandardCharsets.UTF_8));
        long now = System.currentTimeMillis();
        objFile.setLastModified(now + 1000L);

        File depFile = new File(projectDir, "build/.winlator/deps/src/main.cpp.d");
        assertTrue(depFile.getParentFile().mkdirs() || depFile.getParentFile().isDirectory());
        Files.write(depFile.toPath(),
            ("build/.winlator/objects/src/main.cpp.o: src/main.cpp \\\n src/common.h\n").getBytes(StandardCharsets.UTF_8));

        assertEquals(2, ProjectBuildManager.parseDepFileDependencies(projectDir, depFile).size());

        // Touch header newer than objFile -> should trigger recompile
        header.setLastModified(now + 5000L);
        ProjectBuildManager.BuildPreparationResult afterHeaderEdit =
            manager.prepareExecution(project, mainCpp, "build-only");
        assertEquals(1, afterHeaderEdit.getCompiledUnitCount());

        // Create app.exe older than header -> RUN should flag executableOutdated = true
        File outExe = new File(projectDir, "build/app.exe");
        Files.write(outExe.toPath(), "exe".getBytes(StandardCharsets.UTF_8));
        outExe.setLastModified(now);
        ProjectBuildManager.BuildPreparationResult runResult =
            manager.prepareExecution(project, mainCpp, "cli");
        assertTrue(runResult.isRunningExistingBuild());
        assertTrue(runResult.isExecutableOutdated());
    }
}
