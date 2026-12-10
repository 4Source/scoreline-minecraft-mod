package io.github.foursource.scoreline.client.ui.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.function.Function;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.foursource.scoreline.server.ServerSettings;

public class WaitingHostedServerTest {
    @TempDir
    Path dir;

    /** Every warning, in order. */
    private final List<String> warnings = new ArrayList<>();

    /** The throwable of every error, in order. */
    private final List<Throwable> errors = new ArrayList<>();

    /** How often the hosted server called its submit function. */
    private int submits;

    private ServerSettings settings;

    @BeforeEach
    void loadSettings() {
        settings = ServerSettings.load(dir, dir.resolve("defaultconfigs"), warnings::add);
    }

    @AfterEach
    void clearInterrupt() {
        // A test that leaves the flag set would interrupt the next test's waits
        Thread.interrupted();
    }

    /** A hosted server with the given submit function and timeout, counting the submits and logging into this test's lists. */
    private WaitingHostedServer hosted(Function<Runnable, ? extends Future<?>> submit, long timeoutMillis) {
        Function<Runnable, ? extends Future<?>> counted = task -> {
            submits++;
            return submit.apply(task);
        };
        return new WaitingHostedServer(settings, counted, timeoutMillis, warnings::add, (message, throwable) -> errors.add(throwable));
    }

    /** A submit function that runs the task at once on the calling thread, as Minecraft's does for a server that has stopped. */
    private static CompletableFuture<Void> runAtOnce(Runnable task) {
        task.run();
        return CompletableFuture.completedFuture(null);
    }

    /**
     * Bug: a change submitted twice or not at all, get reading another setting, or a warning for a change that worked
     */
    @Test
    void t430_changeThatRunsGivesNoLog() {
        WaitingHostedServer hosted = hosted(WaitingHostedServerTest::runAtOnce, 5000);

        hosted.set(Map.of(ServerSettings.REFRESH_INTERVAL, 2000));

        assertEquals(1, submits, "submits");
        assertEquals(2000, hosted.get(ServerSettings.REFRESH_INTERVAL));
        assertEquals(List.of(), warnings);
        assertEquals(List.of(), errors);
    }

    /**
     * Bug: a timeout that throws into the screen's Save, passes silently, waits a fixed time instead of timeoutMillis, or a change made on the caller's thread instead of handed to submit
     */
    @Test
    void t431_timeoutWarnsOnce() {
        WaitingHostedServer hosted = hosted(task -> new CompletableFuture<Void>(), 0);

        // A fixed wait of seconds instead of timeoutMillis fails here instead of only making the test slow
        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> hosted.set(Map.of(ServerSettings.REFRESH_INTERVAL, 2000)));

        assertEquals(1000, hosted.get(ServerSettings.REFRESH_INTERVAL), "the change was only handed to submit, which never runs it");
        assertEquals(1, warnings.size(), "expected one warning, got " + warnings);
        assertEquals(List.of(), errors);
    }

    /**
     * Bug: the task's exception lost, so the log has no stack trace
     */
    @Test
    void t432_failedTaskLogsItsException() {
        IllegalStateException failure = new IllegalStateException("task failed");

        hosted(task -> CompletableFuture.failedFuture(failure), 5000).set(Map.of(ServerSettings.REFRESH_INTERVAL, 2000));

        assertEquals(1, errors.size(), "expected one error, got " + errors);
        assertSame(failure, errors.get(0));
        assertEquals(List.of(), warnings);
    }

    /**
     * Bug: an interrupt swallowed, so the client thread forgets it was asked to stop
     */
    @Test
    void t433_interruptIsKept() {
        Thread.currentThread().interrupt();

        hosted(task -> new CompletableFuture<Void>(), 5000).set(Map.of(ServerSettings.REFRESH_INTERVAL, 2000));

        assertTrue(Thread.currentThread().isInterrupted(), "interrupt flag");
        assertEquals(List.of(), errors);
    }

    /**
     * Bug: a change that a stopped server runs on the caller's thread throws into the screen's Save
     */
    @Test
    void t445_changeRunOnCallerThreadThatThrowsIsLogged() {
        IllegalStateException failure = new IllegalStateException("listener failed");
        settings.addListener(() -> {
            throw failure;
        }, ServerSettings.REFRESH_INTERVAL);

        hosted(WaitingHostedServerTest::runAtOnce, 5000).set(Map.of(ServerSettings.REFRESH_INTERVAL, 2000));

        assertEquals(1, errors.size(), "expected one error, got " + errors);
        assertSame(failure, errors.get(0));
        assertEquals(List.of(), warnings);
    }
}
