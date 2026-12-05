package io.github.foursource.scoreline.client.ui.settings;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.Setting;

/**
 * The {@link HostedServer} of a running integrated server: reads the settings directly and hands each change to the server thread, then waits for it.
 * <p>
 * The client thread waits, the server thread never waits for the client thread, so this cannot deadlock. The integrated server runs queued tasks also while the game is paused.
 */
public final class WaitingHostedServer implements HostedServer {
    /** The server's settings; read directly, changed only inside a task handed to {@link #submit}. */
    private final ServerSettings settings;

    /** Puts a task in the server thread's queue and returns its future. */
    private final Function<Runnable, ? extends Future<?>> submit;

    /** How long a change waits for the server thread. */
    private final long timeoutMillis;

    /** Receives a warning when the server did not run a change in time. */
    private final Consumer<String> warn;

    /** Receives a message and the exception when a change threw. */
    private final BiConsumer<String, Throwable> error;

    /**
     * Wraps a running integrated server for the settings screen. The loader passes the server's {@code submit} and its logger, so this class reaches neither the server nor the log itself.
     *
     * @param settings the server's settings
     * @param submit puts a task in the server thread's queue and returns its future, normally the server's {@code submit}
     * @param timeoutMillis how long to wait for the server thread before giving up
     * @param warn receives a warning when the server did not run the task in time
     * @param error receives a message and the task's exception when the task threw
     */
    public WaitingHostedServer(ServerSettings settings, Function<Runnable, ? extends Future<?>> submit, long timeoutMillis, Consumer<String> warn, BiConsumer<String, Throwable> error) {
        this.settings = settings;
        this.submit = submit;
        this.timeoutMillis = timeoutMillis;
        this.warn = warn;
        this.error = error;
    }

    /**
     * {@inheritDoc}
     * <p>
     * Reads the server's settings directly; their values may be read from any thread.
     */
    @Override
    public <T> T get(Setting<T> setting) {
        return settings.get(setting);
    }

    /**
     * {@inheritDoc}
     * <p>
     * An interrupt while waiting returns at once and sets the thread's interrupt flag again, so the caller still sees it.
     */
    @Override
    public <T> void set(Setting<T> setting, T value) {
        runOnServerThread(() -> settings.set(setting, value));
    }

    /**
     * Hands a task to the server thread and waits until it has run, at most {@link #timeoutMillis}. Never throws: logs when the server does not get to it or when the task throws, and returns quietly
     * when the wait is interrupted.
     *
     * @param task what to run on the server thread
     */
    private void runOnServerThread(Runnable task) {
        try {
            submit.apply(task).get(timeoutMillis, TimeUnit.MILLISECONDS);
        }
        catch (TimeoutException e) {
            warn.accept("The server did not run the settings change within " + timeoutMillis + " ms; it may be stopping");
        }
        catch (InterruptedException e) {
            // get() clears the flag when it throws; set it again for the code that owns the thread
            Thread.currentThread().interrupt();
        }
        catch (ExecutionException e) {
            error.accept("A settings change failed on the server thread", e.getCause());
        }
        catch (RuntimeException e) {
            // A stopped server runs the task at once on this thread, so its exception arrives here, not wrapped
            error.accept("A settings change failed", e);
        }
    }
}
