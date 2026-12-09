package com.winlator.ide;

import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * Global single-operation coordinator for Winlator IDE build and execution flows.
 *
 * <p>Enforces the state machine:
 * {@code IDLE -> PREPARING -> BUILDING -> RUNNING -> FINISHED / FAILED / CANCEL_REQUESTED / UNKNOWN},
 * guarantees at most one active operation globally, monitors legacy marker files via a watchdog
 * timeout so the IDE never hangs indefinitely on {@code run_finished.txt}, and allows safe lock
 * recovery without restarting the app or killing PRoot/XServer.
 */
public final class BuildExecutionCoordinator {
    public enum State {
        IDLE,
        PREPARING,
        BUILDING,
        RUNNING,
        FINISHED,
        FAILED,
        CANCEL_REQUESTED,
        UNKNOWN;

        public boolean isActive() {
            return this == PREPARING || this == BUILDING || this == RUNNING || this == CANCEL_REQUESTED;
        }

        public boolean isTerminal() {
            return this == FINISHED || this == FAILED || this == UNKNOWN;
        }
    }

    public static final class WatchdogConfig {
        private final long buildTimeoutMs;
        private final long runFinishedCliTimeoutMs;
        private final long runFinishedGuiAbsoluteTimeoutMs;
        private final long postResumeGraceMs;
        private final long cancelGraceTimeoutMs;
        private final long pollIntervalMs;

        public WatchdogConfig(long buildTimeoutMs, long runFinishedCliTimeoutMs,
                              long runFinishedGuiAbsoluteTimeoutMs, long postResumeGraceMs,
                              long cancelGraceTimeoutMs, long pollIntervalMs) {
            this.buildTimeoutMs = buildTimeoutMs;
            this.runFinishedCliTimeoutMs = runFinishedCliTimeoutMs;
            this.runFinishedGuiAbsoluteTimeoutMs = runFinishedGuiAbsoluteTimeoutMs;
            this.postResumeGraceMs = postResumeGraceMs;
            this.cancelGraceTimeoutMs = cancelGraceTimeoutMs;
            this.pollIntervalMs = pollIntervalMs;
        }

        public static WatchdogConfig defaults() {
            return new WatchdogConfig(
                180_000L, // 180s compile watchdog
                45_000L,  // 45s CLI run_finished.txt watchdog
                300_000L, // 300s GUI absolute safety ceiling
                5_000L,   // 5s grace after returning from XServerDisplayActivity
                5_000L,   // 5s grace after CANCEL_REQUESTED
                500L      // 500ms marker polling interval
            );
        }

        public long getBuildTimeoutMs() {
            return buildTimeoutMs;
        }

        public long getRunFinishedCliTimeoutMs() {
            return runFinishedCliTimeoutMs;
        }

        public long getRunFinishedGuiAbsoluteTimeoutMs() {
            return runFinishedGuiAbsoluteTimeoutMs;
        }

        public long getPostResumeGraceMs() {
            return postResumeGraceMs;
        }

        public long getCancelGraceTimeoutMs() {
            return cancelGraceTimeoutMs;
        }

        public long getPollIntervalMs() {
            return pollIntervalMs;
        }
    }

    public interface CallbackDispatcher {
        void dispatch(Runnable task);
    }

    public interface Listener {
        void onExecutionStateChanged(ExecutionSnapshot snapshot);
    }

    public static final class ExecutionSnapshot {
        private final State state;
        private final String sessionId;
        private final String statusMessage;
        private final ProcessExecutionHandle handle;
        private final boolean buildOnly;
        private final boolean nativeBuild;
        private final String runMode;

        public ExecutionSnapshot(State state, String sessionId, String statusMessage,
                                 ProcessExecutionHandle handle, boolean buildOnly,
                                 boolean nativeBuild, String runMode) {
            this.state = state;
            this.sessionId = sessionId;
            this.statusMessage = statusMessage;
            this.handle = handle;
            this.buildOnly = buildOnly;
            this.nativeBuild = nativeBuild;
            this.runMode = runMode;
        }

        public State getState() {
            return state;
        }

        public String getSessionId() {
            return sessionId;
        }

        public String getStatusMessage() {
            return statusMessage;
        }

        public ProcessExecutionHandle getHandle() {
            return handle;
        }

        public boolean isBuildOnly() {
            return buildOnly;
        }

        public boolean isNativeBuild() {
            return nativeBuild;
        }

        public String getRunMode() {
            return runMode;
        }
    }

    public static final class AcquisitionResult {
        public enum Status {
            ACQUIRED,
            REJECTED_BUSY,
            REJECTED_UNKNOWN_LOCK
        }

        private final Status status;
        private final ExecutionSnapshot snapshot;

        private AcquisitionResult(Status status, ExecutionSnapshot snapshot) {
            this.status = status;
            this.snapshot = snapshot;
        }

        public Status getStatus() {
            return status;
        }

        public boolean isAcquired() {
            return status == Status.ACQUIRED;
        }

        public ExecutionSnapshot getSnapshot() {
            return snapshot;
        }
    }

    private static final class ActiveSession {
        final String sessionId;
        final int containerId;
        final boolean buildOnly;
        final boolean nativeBuild;
        final String runMode;
        final long buildTimeoutMs;
        ProjectBuildManager.BuildPreparationResult preparation;
        ProcessExecutionHandle handle;
        long phaseEnteredAtMs;
        long lastBuildActivityAtMs;
        long lastCompileLogLength = -1L;
        long lastCompileLogModifiedMs = 0L;
        long hostReturnedAtMs;
        boolean containerLaunched;
        boolean hostReturned;

        ActiveSession(String sessionId, int containerId, boolean buildOnly,
                      boolean nativeBuild, String runMode, long buildTimeoutMs) {
            this.sessionId = sessionId;
            this.containerId = containerId;
            this.buildOnly = buildOnly;
            this.nativeBuild = nativeBuild;
            this.runMode = runMode;
            this.buildTimeoutMs = buildTimeoutMs;
            long now = System.currentTimeMillis();
            this.phaseEnteredAtMs = now;
            this.lastBuildActivityAtMs = now;
        }
    }

    private static volatile BuildExecutionCoordinator instance;

    private final Object stateLock = new Object();
    private final WatchdogConfig config;
    private final CallbackDispatcher dispatcher;
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final ScheduledExecutorService watchdogExecutor;

    private State state = State.IDLE;
    private String lastStatusMessage = "";
    private ActiveSession activeSession;
    private ScheduledFuture<?> watchdogTask;

    private BuildExecutionCoordinator(WatchdogConfig config, CallbackDispatcher dispatcher) {
        this.config = config != null ? config : WatchdogConfig.defaults();
        this.dispatcher = dispatcher != null ? dispatcher : Runnable::run;
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "WinlatorIDE-ExecutionWatchdog");
            thread.setDaemon(true);
            return thread;
        };
        this.watchdogExecutor = Executors.newSingleThreadScheduledExecutor(factory);
    }

    public static BuildExecutionCoordinator getInstance() {
        BuildExecutionCoordinator current = instance;
        if (current == null) {
            synchronized (BuildExecutionCoordinator.class) {
                current = instance;
                if (current == null) {
                    current = new BuildExecutionCoordinator(
                        WatchdogConfig.defaults(), createMainThreadDispatcher());
                    instance = current;
                }
            }
        }
        return current;
    }

    public static BuildExecutionCoordinator createForTesting(WatchdogConfig config,
                                                           CallbackDispatcher dispatcher) {
        return new BuildExecutionCoordinator(config, dispatcher);
    }

    private static CallbackDispatcher createMainThreadDispatcher() {
        return task -> {
            try {
                Looper mainLooper = Looper.getMainLooper();
                if (mainLooper != null && Looper.myLooper() != mainLooper) {
                    new Handler(mainLooper).post(task);
                    return;
                }
            }
            catch (RuntimeException ignored) {}
            task.run();
        };
    }

    public void addListener(Listener listener) {
        if (listener != null) listeners.addIfAbsent(listener);
    }

    public void removeListener(Listener listener) {
        if (listener != null) listeners.remove(listener);
    }

    public State getState() {
        synchronized (stateLock) {
            return state;
        }
    }

    public ExecutionSnapshot getSnapshot() {
        synchronized (stateLock) {
            return buildSnapshotLocked();
        }
    }

    public boolean isOperationActive() {
        synchronized (stateLock) {
            return state.isActive();
        }
    }

    public boolean isUnknownLockActive() {
        synchronized (stateLock) {
            return state == State.UNKNOWN;
        }
    }

    /**
     * Attempts to acquire the global execution lock and enter {@link State#PREPARING}.
     * Rejects concurrent requests while another operation is active, and requires explicit
     * release when a prior session ended in {@link State#UNKNOWN}.
     */
    public AcquisitionResult beginPreparing(int containerId, boolean buildOnly,
                                            boolean nativeBuild, String runMode) {
        return beginPreparing(containerId, buildOnly, nativeBuild, runMode, config.getBuildTimeoutMs());
    }

    public AcquisitionResult beginPreparing(int containerId, boolean buildOnly,
                                            boolean nativeBuild, String runMode,
                                            long buildTimeoutMs) {
        long resolvedBuildTimeoutMs = buildTimeoutMs < 0 ? config.getBuildTimeoutMs() : buildTimeoutMs;
        ExecutionSnapshot snapshotToNotify = null;
        AcquisitionResult result;
        synchronized (stateLock) {
            if (state == State.UNKNOWN) {
                return new AcquisitionResult(
                    AcquisitionResult.Status.REJECTED_UNKNOWN_LOCK, buildSnapshotLocked());
            }
            if (state.isActive()) {
                return new AcquisitionResult(
                    AcquisitionResult.Status.REJECTED_BUSY, buildSnapshotLocked());
            }
            if (state == State.FINISHED || state == State.FAILED) {
                resetToIdleLocked("Ready");
            }
            String sessionId = UUID.randomUUID().toString();
            activeSession = new ActiveSession(sessionId, containerId, buildOnly, nativeBuild, runMode, resolvedBuildTimeoutMs);
            transitionLocked(State.PREPARING, "Preparing project build");
            snapshotToNotify = buildSnapshotLocked();
            result = new AcquisitionResult(AcquisitionResult.Status.ACQUIRED, snapshotToNotify);
        }
        notifyListeners(snapshotToNotify);
        return result;
    }

    /**
     * Completes preparation for {@code sessionId}, attaches the separated host/guest
     * {@link ProcessExecutionHandle}, transitions to {@link State#BUILDING} (or {@link State#RUNNING}
     * for non-native scripts), and arms the watchdog.
     */
    public ProcessExecutionHandle markContainerLaunching(
        String sessionId,
        ProjectBuildManager.BuildPreparationResult preparation
    ) {
        if (sessionId == null || preparation == null) return null;
        ExecutionSnapshot snapshotToNotify = null;
        ProcessExecutionHandle handle;
        synchronized (stateLock) {
            if (activeSession == null || !sessionId.equals(activeSession.sessionId) ||
                state != State.PREPARING) {
                return null;
            }
            activeSession.preparation = preparation;
            handle = ProcessExecutionHandle.forContainerSession(
                sessionId,
                activeSession.containerId,
                preparation.getInitialGuestRole(),
                preparation.getInitialGuestExecutable(),
                preparation.getRunMode(),
                preparation.getArtifacts().getEditorDirectory(),
                preparation.getOutputBinary());
            activeSession.handle = handle;
            activeSession.containerLaunched = true;

            State nextState = activeSession.nativeBuild ? State.BUILDING : State.RUNNING;
            String message = activeSession.nativeBuild
                ? "Building with " + preparation.getInitialGuestExecutable()
                : "Running " + preparation.getInitialGuestExecutable();
            transitionLocked(nextState, message);
            startWatchdogLocked();
            snapshotToNotify = buildSnapshotLocked();
        }
        notifyListeners(snapshotToNotify);
        return handle;
    }

    public void markPreparationFailed(String sessionId, String reason) {
        ExecutionSnapshot snapshotToNotify = null;
        synchronized (stateLock) {
            if (activeSession == null || !sessionId.equals(activeSession.sessionId)) return;
            if (state == State.PREPARING || state == State.BUILDING || state == State.RUNNING) {
                if (activeSession.handle != null) activeSession.handle.markClosed();
                cancelWatchdogLocked();
                transitionLocked(State.FAILED, reason != null ? reason : "Preparation failed");
                snapshotToNotify = buildSnapshotLocked();
            }
        }
        if (snapshotToNotify != null) notifyListeners(snapshotToNotify);
    }

    /**
     * Requests cooperative cancellation without using generic {@code taskkill} and without
     * terminating PRoot or XServer. Starts the cancellation grace window.
     */
    public ProcessExecutionHandle.CancelOutcome requestCancel() {
        ExecutionSnapshot snapshotToNotify = null;
        ProcessExecutionHandle.CancelOutcome outcome =
            ProcessExecutionHandle.CancelOutcome.ALREADY_CLOSED;
        synchronized (stateLock) {
            if (!state.isActive() || activeSession == null) {
                return outcome;
            }
            if (activeSession != null && activeSession.preparation != null) {
                activeSession.preparation.getArtifacts().writeCancelFlag();
            }
            if (activeSession.handle != null) {
                outcome = activeSession.handle.requestCancellation();
            }
            else {
                outcome = ProcessExecutionHandle.CancelOutcome.COOPERATIVE_ONLY_NO_HOST_PROCESS;
            }
            if (state != State.CANCEL_REQUESTED) {
                transitionLocked(State.CANCEL_REQUESTED,
                    "Cancellation requested; waiting safely for guest completion");
                startWatchdogLocked();
                snapshotToNotify = buildSnapshotLocked();
            }
        }
        if (snapshotToNotify != null) notifyListeners(snapshotToNotify);
        return outcome;
    }

    /**
     * Notifies the coordinator that the user returned to {@code EditorActivity} from
     * {@code XServerDisplayActivity} and immediately reconciles disk markers.
     */
    public ExecutionSnapshot onHostActivityResumed() {
        ExecutionSnapshot snapshotToNotify = null;
        ExecutionSnapshot currentSnapshot;
        synchronized (stateLock) {
            if (activeSession != null && activeSession.containerLaunched && !activeSession.hostReturned) {
                activeSession.hostReturned = true;
                activeSession.hostReturnedAtMs = System.currentTimeMillis();
            }
            if (activeSession != null && (state == State.BUILDING || state == State.RUNNING ||
                state == State.CANCEL_REQUESTED)) {
                snapshotToNotify = reconcileLocked(System.currentTimeMillis());
            }
            currentSnapshot = buildSnapshotLocked();
        }
        if (snapshotToNotify != null) notifyListeners(snapshotToNotify);
        return currentSnapshot;
    }

    /**
     * Triggers an immediate watchdog evaluation (useful in tests or synchronous checks).
     */
    public ExecutionSnapshot pollNow() {
        ExecutionSnapshot snapshotToNotify;
        ExecutionSnapshot currentSnapshot;
        synchronized (stateLock) {
            snapshotToNotify = reconcileLocked(System.currentTimeMillis());
            currentSnapshot = buildSnapshotLocked();
        }
        if (snapshotToNotify != null) notifyListeners(snapshotToNotify);
        return currentSnapshot;
    }

    /**
     * Safely releases any active or stale/UNKNOWN lock without restarting the app or killing
     * PRoot/XServer, returning the coordinator to {@link State#IDLE}.
     */
    public ExecutionSnapshot releaseLockSafely(String reason) {
        ExecutionSnapshot snapshotToNotify;
        synchronized (stateLock) {
            cancelWatchdogLocked();
            if (activeSession != null && activeSession.handle != null) {
                activeSession.handle.markClosed();
            }
            activeSession = null;
            resetToIdleLocked(reason != null && !reason.isEmpty() ? reason : "Lock released safely");
            snapshotToNotify = buildSnapshotLocked();
        }
        notifyListeners(snapshotToNotify);
        return snapshotToNotify;
    }

    public void shutdownForTests() {
        synchronized (stateLock) {
            cancelWatchdogLocked();
            if (activeSession != null && activeSession.handle != null) {
                activeSession.handle.markClosed();
            }
            activeSession = null;
            state = State.IDLE;
        }
        watchdogExecutor.shutdownNow();
    }

    private void startWatchdogLocked() {
        cancelWatchdogLocked();
        long interval = Math.max(20L, config.getPollIntervalMs());
        watchdogTask = watchdogExecutor.scheduleAtFixedRate(
            this::runWatchdogTick, interval, interval, TimeUnit.MILLISECONDS);
    }

    private void cancelWatchdogLocked() {
        if (watchdogTask != null) {
            watchdogTask.cancel(false);
            watchdogTask = null;
        }
    }

    private void runWatchdogTick() {
        ExecutionSnapshot snapshotToNotify;
        synchronized (stateLock) {
            snapshotToNotify = reconcileLocked(System.currentTimeMillis());
        }
        if (snapshotToNotify != null) notifyListeners(snapshotToNotify);
    }

    private ExecutionSnapshot reconcileLocked(long nowMs) {
        if (activeSession == null || activeSession.preparation == null) return null;
        if (state != State.BUILDING && state != State.RUNNING && state != State.CANCEL_REQUESTED) {
            return null;
        }

        IdeExecutionArtifacts.ExecutionMarkers markers;
        try {
            markers = activeSession.preparation.getArtifacts().readMarkers();
        }
        catch (IOException e) {
            return finishSessionLocked(State.UNKNOWN,
                "Unable to read build/run markers: " + e.getMessage());
        }

        if (state == State.BUILDING) {
            return reconcileBuildingLocked(markers, nowMs);
        }
        if (state == State.RUNNING) {
            return reconcileRunningLocked(markers, nowMs);
        }
        return reconcileCancelRequestedLocked(markers, nowMs);
    }

    private ExecutionSnapshot reconcileBuildingLocked(IdeExecutionArtifacts.ExecutionMarkers markers,
                                                      long nowMs) {
        if (markers.isCompileCancelled()) {
            return finishSessionLocked(State.FAILED, "Build cancelled safely");
        }
        if (markers.isCompileFailed()) {
            return finishSessionLocked(State.FAILED, "Build failed (see compile_log.txt)");
        }
        if (markers.isCompileSuccess()) {
            if (activeSession.buildOnly) {
                return finishSessionLocked(State.FINISHED, "Build succeeded");
            }
            if (activeSession.handle != null) {
                activeSession.handle.transitionGuestPhase(
                    ProcessExecutionHandle.GuestRole.TARGET_EXECUTABLE,
                    activeSession.preparation.getTargetGuestExecutable());
            }
            transitionLocked(State.RUNNING,
                "Running " + activeSession.preparation.getTargetGuestExecutable());
            ExecutionSnapshot immediateRunResult = reconcileRunningLocked(markers, nowMs);
            return immediateRunResult != null ? immediateRunResult : buildSnapshotLocked();
        }

        java.io.File compileLog = activeSession.preparation.getArtifacts().getCompileLogFile();
        if (compileLog != null && compileLog.isFile()) {
            long len = compileLog.length();
            long mod = compileLog.lastModified();
            if (len != activeSession.lastCompileLogLength || mod > activeSession.lastCompileLogModifiedMs) {
                activeSession.lastCompileLogLength = len;
                activeSession.lastCompileLogModifiedMs = mod;
                activeSession.lastBuildActivityAtMs = nowMs;
            }
        }

        long effectiveTimeout = activeSession.buildTimeoutMs;
        long idleBuilding = nowMs - activeSession.lastBuildActivityAtMs;
        if (effectiveTimeout > 0 && idleBuilding >= effectiveTimeout) {
            return finishSessionLocked(State.UNKNOWN,
                "Build watchdog timed out waiting for compile_status.txt");
        }
        if (activeSession.hostReturned &&
            (nowMs - activeSession.hostReturnedAtMs) >= config.getPostResumeGraceMs()) {
            return finishSessionLocked(State.UNKNOWN,
                "Container returned before compilation finished (compile_status.txt: " +
                    (markers.getCompileStatus().isEmpty() ? "missing" : markers.getCompileStatus()) + ")");
        }
        return null;
    }

    private ExecutionSnapshot reconcileRunningLocked(IdeExecutionArtifacts.ExecutionMarkers markers,
                                                     long nowMs) {
        if (!activeSession.nativeBuild) {
            if (!markers.getRunExitCodeText().isEmpty()) {
                return markers.hasExecutionErrorDetected()
                    ? finishSessionLocked(State.FAILED,
                        "Script exited with code " + markers.getRunExitCodeText())
                    : finishSessionLocked(State.FINISHED, "Script finished");
            }
        }
        else if (markers.isRunFinished()) {
            if (markers.hasExecutionErrorDetected()) {
                String code = markers.getRunExitCodeText().isEmpty()
                    ? "error" : markers.getRunExitCodeText();
                return finishSessionLocked(State.FAILED,
                    "Program finished with errors (exit code: " + code + ")");
            }
            return finishSessionLocked(State.FINISHED, "Program finished");
        }

        if (activeSession.hostReturned &&
            (nowMs - activeSession.hostReturnedAtMs) >= config.getPostResumeGraceMs()) {
            return finishSessionLocked(State.UNKNOWN,
                "Container closed without writing run_finished.txt; release lock to continue");
        }

        long elapsedRunning = nowMs - activeSession.phaseEnteredAtMs;
        boolean isCli = "cli".equalsIgnoreCase(activeSession.runMode);
        long timeoutMs = isCli
            ? config.getRunFinishedCliTimeoutMs()
            : config.getRunFinishedGuiAbsoluteTimeoutMs();
        if (timeoutMs > 0 && elapsedRunning >= timeoutMs) {
            return finishSessionLocked(State.UNKNOWN,
                "Watchdog timed out waiting for run_finished.txt");
        }
        return null;
    }

    private ExecutionSnapshot reconcileCancelRequestedLocked(
        IdeExecutionArtifacts.ExecutionMarkers markers,
        long nowMs
    ) {
        if (markers.isCompileCancelled()) {
            return finishSessionLocked(State.FAILED, "Build/run cancelled safely");
        }
        if (activeSession.buildOnly) {
            if (markers.isCompileFailed()) {
                return finishSessionLocked(State.FAILED, "Build failed after cancellation request");
            }
            if (markers.isCompileSuccess()) {
                return finishSessionLocked(State.FINISHED, "Build completed before cancellation");
            }
        }
        else if (markers.isRunFinished()) {
            return markers.hasExecutionErrorDetected()
                ? finishSessionLocked(State.FAILED, "Program exited with error after cancel request")
                : finishSessionLocked(State.FINISHED, "Program finished after cancel request");
        }
        else if (!activeSession.nativeBuild && !markers.getRunExitCodeText().isEmpty()) {
            return markers.hasExecutionErrorDetected()
                ? finishSessionLocked(State.FAILED, "Script failed after cancel request")
                : finishSessionLocked(State.FINISHED, "Script finished after cancel request");
        }

        long cancelAt = activeSession.handle != null && activeSession.handle.getCancelRequestedAtMs() > 0
            ? activeSession.handle.getCancelRequestedAtMs()
            : activeSession.phaseEnteredAtMs;
        if ((nowMs - cancelAt) >= config.getCancelGraceTimeoutMs()) {
            return finishSessionLocked(State.UNKNOWN,
                "Cancellation grace period expired without closing PRoot/XServer; safe lock release available");
        }
        return null;
    }

    private ExecutionSnapshot finishSessionLocked(State terminalState, String message) {
        cancelWatchdogLocked();
        if (activeSession != null && activeSession.handle != null) {
            activeSession.handle.markClosed();
        }
        transitionLocked(terminalState, message);
        return buildSnapshotLocked();
    }

    private void resetToIdleLocked(String message) {
        state = State.IDLE;
        lastStatusMessage = message != null ? message : "";
    }

    private void transitionLocked(State nextState, String message) {
        if (!isValidTransition(state, nextState)) {
            throw new IllegalStateException(
                "Invalid BuildExecutionCoordinator transition: " + state + " -> " + nextState);
        }
        state = nextState;
        lastStatusMessage = message != null ? message : "";
        if (activeSession != null) {
            activeSession.phaseEnteredAtMs = System.currentTimeMillis();
        }
    }

    private static boolean isValidTransition(State from, State to) {
        if (from == to) return true;
        switch (from) {
            case IDLE:
                return to == State.PREPARING;
            case PREPARING:
                return to == State.BUILDING || to == State.RUNNING ||
                    to == State.FAILED || to == State.CANCEL_REQUESTED;
            case BUILDING:
                return to == State.RUNNING || to == State.FINISHED || to == State.FAILED ||
                    to == State.CANCEL_REQUESTED || to == State.UNKNOWN;
            case RUNNING:
                return to == State.FINISHED || to == State.FAILED ||
                    to == State.CANCEL_REQUESTED || to == State.UNKNOWN;
            case CANCEL_REQUESTED:
                return to == State.FINISHED || to == State.FAILED || to == State.UNKNOWN;
            case FINISHED:
            case FAILED:
            case UNKNOWN:
                return to == State.IDLE;
            default:
                return false;
        }
    }

    private ExecutionSnapshot buildSnapshotLocked() {
        return new ExecutionSnapshot(
            state,
            activeSession != null ? activeSession.sessionId : null,
            lastStatusMessage,
            activeSession != null ? activeSession.handle : null,
            activeSession != null && activeSession.buildOnly,
            activeSession != null && activeSession.nativeBuild,
            activeSession != null ? activeSession.runMode : null);
    }

    private void notifyListeners(ExecutionSnapshot snapshot) {
        if (snapshot == null || listeners.isEmpty()) return;
        dispatcher.dispatch(() -> {
            for (Listener listener : listeners) {
                listener.onExecutionStateChanged(snapshot);
            }
        });
    }
}
