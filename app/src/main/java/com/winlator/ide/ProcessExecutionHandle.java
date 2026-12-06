package com.winlator.ide;

import java.io.File;

/**
 * Separates the Android/Linux host process identity (e.g., PRoot/XServer container runtime or an
 * auxiliary host tool) from the Windows guest process identity running under Wine (gcc.exe,
 * g++.exe, app.exe, cmd.exe, powershell.exe).
 *
 * <p>Cancellation never invokes generic {@code taskkill} and never terminates protected
 * PRoot/XServer host processes.
 */
public final class ProcessExecutionHandle {
    public enum HostRole {
        CONTAINER_RUNTIME,
        AUXILIARY_TOOL
    }

    public enum GuestRole {
        COMPILER_C,
        COMPILER_CPP,
        LINKER,
        TARGET_EXECUTABLE,
        BATCH_SCRIPT,
        POWERSHELL_SCRIPT
    }

    public enum CancelOutcome {
        ALREADY_CLOSED,
        COOPERATIVE_ONLY_PROTECTED_RUNTIME,
        COOPERATIVE_ONLY_NO_HOST_PROCESS,
        AUXILIARY_HOST_DESTROY_REQUESTED
    }

    public static final class HostProcessInfo {
        private final int hostPid;
        private final Process hostProcess;
        private final HostRole role;
        private final boolean protectedRuntime;
        private final int containerId;
        private final long startedAtMs;

        public HostProcessInfo(int hostPid, Process hostProcess, HostRole role,
                               boolean protectedRuntime, int containerId, long startedAtMs) {
            this.hostPid = hostPid;
            this.hostProcess = hostProcess;
            this.role = role != null ? role : HostRole.CONTAINER_RUNTIME;
            // Container runtimes (PRoot/XServer/Wine) are always protected from host-side kills.
            this.protectedRuntime = this.role == HostRole.CONTAINER_RUNTIME || protectedRuntime;
            this.containerId = containerId;
            this.startedAtMs = startedAtMs;
        }

        public int getHostPid() {
            return hostPid;
        }

        public Process getHostProcess() {
            return hostProcess;
        }

        public HostRole getRole() {
            return role;
        }

        public boolean isProtectedRuntime() {
            return protectedRuntime;
        }

        public int getContainerId() {
            return containerId;
        }

        public long getStartedAtMs() {
            return startedAtMs;
        }

        public boolean isAlive() {
            if (hostProcess != null) return hostProcess.isAlive();
            if (hostPid > 0) return new File("/proc/" + hostPid).exists();
            return false;
        }
    }

    public static final class GuestProcessInfo {
        private volatile GuestRole role;
        private volatile String executableName;
        private volatile int guestPid;
        private final String runMode;
        private final File workspaceDirectory;
        private final File targetExecutableFile;

        public GuestProcessInfo(GuestRole role, String executableName, int guestPid,
                                String runMode, File workspaceDirectory, File targetExecutableFile) {
            this.role = role;
            this.executableName = executableName;
            this.guestPid = guestPid;
            this.runMode = runMode;
            this.workspaceDirectory = workspaceDirectory;
            this.targetExecutableFile = targetExecutableFile;
        }

        public GuestRole getRole() {
            return role;
        }

        public String getExecutableName() {
            return executableName;
        }

        public int getGuestPid() {
            return guestPid;
        }

        public String getRunMode() {
            return runMode;
        }

        public File getWorkspaceDirectory() {
            return workspaceDirectory;
        }

        public File getTargetExecutableFile() {
            return targetExecutableFile;
        }
    }

    private final String sessionId;
    private final HostProcessInfo host;
    private final GuestProcessInfo guest;
    private final long createdAtMs;
    private volatile long phaseStartedAtMs;
    private volatile boolean cancelRequested;
    private volatile long cancelRequestedAtMs;
    private volatile boolean closed;

    private ProcessExecutionHandle(String sessionId, HostProcessInfo host, GuestProcessInfo guest,
                                   long createdAtMs) {
        this.sessionId = sessionId;
        this.host = host;
        this.guest = guest;
        this.createdAtMs = createdAtMs;
        this.phaseStartedAtMs = createdAtMs;
    }

    public static ProcessExecutionHandle forContainerSession(
        String sessionId,
        int containerId,
        GuestRole initialGuestRole,
        String initialGuestExecutable,
        String runMode,
        File workspaceDirectory,
        File targetExecutableFile
    ) {
        long now = System.currentTimeMillis();
        HostProcessInfo hostInfo = new HostProcessInfo(
            -1, null, HostRole.CONTAINER_RUNTIME, true, containerId, now);
        GuestProcessInfo guestInfo = new GuestProcessInfo(
            initialGuestRole, initialGuestExecutable, -1, runMode, workspaceDirectory,
            targetExecutableFile);
        return new ProcessExecutionHandle(sessionId, hostInfo, guestInfo, now);
    }

    public static ProcessExecutionHandle forAuxiliaryHostProcess(
        String sessionId,
        int hostPid,
        Process hostProcess,
        GuestRole guestRole,
        String guestExecutable,
        String runMode,
        File workspaceDirectory,
        File targetExecutableFile
    ) {
        long now = System.currentTimeMillis();
        HostProcessInfo hostInfo = new HostProcessInfo(
            hostPid, hostProcess, HostRole.AUXILIARY_TOOL, false, -1, now);
        GuestProcessInfo guestInfo = new GuestProcessInfo(
            guestRole, guestExecutable, -1, runMode, workspaceDirectory, targetExecutableFile);
        return new ProcessExecutionHandle(sessionId, hostInfo, guestInfo, now);
    }

    public String getSessionId() {
        return sessionId;
    }

    public HostProcessInfo getHost() {
        return host;
    }

    public GuestProcessInfo getGuest() {
        return guest;
    }

    public long getCreatedAtMs() {
        return createdAtMs;
    }

    public long getPhaseStartedAtMs() {
        return phaseStartedAtMs;
    }

    public boolean isCancelRequested() {
        return cancelRequested;
    }

    public long getCancelRequestedAtMs() {
        return cancelRequestedAtMs;
    }

    public boolean isClosed() {
        return closed;
    }

    public synchronized void transitionGuestPhase(GuestRole role, String executableName) {
        if (closed) return;
        guest.role = role;
        guest.executableName = executableName;
        phaseStartedAtMs = System.currentTimeMillis();
    }

    public void updateGuestPid(int guestPid) {
        if (!closed && guestPid > 0) {
            guest.guestPid = guestPid;
        }
    }

    /**
     * Marks cancellation on this handle. Never invokes generic {@code taskkill} and never kills
     * PRoot/XServer host runtimes.
     */
    public synchronized CancelOutcome requestCancellation() {
        if (closed) return CancelOutcome.ALREADY_CLOSED;
        if (!cancelRequested) {
            cancelRequested = true;
            cancelRequestedAtMs = System.currentTimeMillis();
        }
        if (host.isProtectedRuntime()) {
            return CancelOutcome.COOPERATIVE_ONLY_PROTECTED_RUNTIME;
        }
        Process process = host.getHostProcess();
        if (process != null && process.isAlive()) {
            process.destroy();
            return CancelOutcome.AUXILIARY_HOST_DESTROY_REQUESTED;
        }
        return CancelOutcome.COOPERATIVE_ONLY_NO_HOST_PROCESS;
    }

    public synchronized void markClosed() {
        closed = true;
    }
}
