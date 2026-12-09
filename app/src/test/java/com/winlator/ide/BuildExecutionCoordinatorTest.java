package com.winlator.ide;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.*;

public class BuildExecutionCoordinatorTest {
    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void testExclusiveLockAndCancel() throws Exception {
        BuildExecutionCoordinator.WatchdogConfig config = BuildExecutionCoordinator.WatchdogConfig.defaults();
        BuildExecutionCoordinator coordinator = BuildExecutionCoordinator.createForTesting(config, Runnable::run);

        BuildExecutionCoordinator.AcquisitionResult first = coordinator.beginPreparing(1, true, true, "cli");
        assertTrue(first.isAcquired());

        BuildExecutionCoordinator.AcquisitionResult second = coordinator.beginPreparing(2, true, true, "cli");
        assertFalse(second.isAcquired());
        assertEquals(BuildExecutionCoordinator.AcquisitionResult.Status.REJECTED_BUSY, second.getStatus());

        coordinator.requestCancel();
        assertEquals(BuildExecutionCoordinator.State.CANCEL_REQUESTED, coordinator.getState());

        coordinator.releaseLockSafely("Testing reset");
        assertEquals(BuildExecutionCoordinator.State.IDLE, coordinator.getState());

        BuildExecutionCoordinator.AcquisitionResult third = coordinator.beginPreparing(3, true, true, "cli");
        assertTrue(third.isAcquired());
        coordinator.releaseLockSafely("Clean up");
        coordinator.shutdownForTests();
    }

    @Test
    public void testUnlimitedTimeoutAndActivityAwareWatchdog() throws Exception {
        File editorDir = tempFolder.newFolder("WinlatorIDE");
        IdeExecutionArtifacts artifacts = new IdeExecutionArtifacts(editorDir);
        ProjectBuildManager.BuildPreparationResult prep = new ProjectBuildManager.BuildPreparationResult(
            new File(editorDir, "app.exe"), true, "build-only",
            ProcessExecutionHandle.GuestRole.COMPILER_CPP, "g++.exe", "app.exe", artifacts);

        BuildExecutionCoordinator.WatchdogConfig fastConfig = new BuildExecutionCoordinator.WatchdogConfig(
            50L, 50L, 50L, 50L, 50L, 10_000L);
        BuildExecutionCoordinator coordinator = BuildExecutionCoordinator.createForTesting(fastConfig, Runnable::run);

        // Unlimited build timeout (0L) should NOT time out
        BuildExecutionCoordinator.AcquisitionResult unlimited =
            coordinator.beginPreparing(1, true, true, "build-only", 0L);
        assertTrue(unlimited.isAcquired());
        coordinator.markContainerLaunching(unlimited.getSnapshot().getSessionId(), prep);
        Thread.sleep(70L);
        coordinator.pollNow();
        assertEquals(BuildExecutionCoordinator.State.BUILDING, coordinator.getState());
        coordinator.releaseLockSafely("Done");

        // Custom timeout (80ms) resets when compile_log.txt grows, and times out when idle
        BuildExecutionCoordinator.AcquisitionResult custom =
            coordinator.beginPreparing(2, true, true, "build-only", 80L);
        assertTrue(custom.isAcquired());
        coordinator.markContainerLaunching(custom.getSnapshot().getSessionId(), prep);
        Thread.sleep(50L);
        Files.write(artifacts.getCompileLogFile().toPath(), "compiling unit 1\n".getBytes(StandardCharsets.UTF_8));
        coordinator.pollNow();
        assertEquals(BuildExecutionCoordinator.State.BUILDING, coordinator.getState());

        Thread.sleep(100L);
        coordinator.pollNow();
        assertEquals(BuildExecutionCoordinator.State.UNKNOWN, coordinator.getState());
        coordinator.releaseLockSafely("Clean up");
        coordinator.shutdownForTests();
    }
}
