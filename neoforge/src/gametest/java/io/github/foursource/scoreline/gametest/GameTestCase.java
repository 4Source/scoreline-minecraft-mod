package io.github.foursource.scoreline.gametest;

import java.util.function.Consumer;

import net.minecraft.gametest.framework.GameTestHelper;

/**
 * One game test, as a test group hands it to {@link GameTestRegistration}.
 *
 * @param path the test's ID without the namespace, starting with its plan test ID (for example {@code t121_hello_sent_at_login}); lowercase letters, digits and {@code _ - . /} only, as Minecraft IDs
 * require
 * @param function the test itself; it fails by throwing, for example through a failed assert, and passes by calling {@link GameTestHelper#succeed()}
 * @param maxTicks the ticks after which the test fails if it has not passed (20 ticks are one second)
 * @param environment the path of the test environment the test runs in (see {@link GameTestRegistration}); tests of one environment run in one batch, so a test that changes what every player receives
 * gets an environment of its own
 */
public record GameTestCase(String path, Consumer<GameTestHelper> function, int maxTicks, String environment) {
    /** The environment of every test that does not need one of its own. */
    public static final String DEFAULT_ENVIRONMENT = "default";

    /**
     * Creates a test in the default environment.
     *
     * @param path the test's ID without the namespace
     * @param function the test itself
     * @param maxTicks the ticks after which the test fails if it has not passed
     */
    public GameTestCase(String path, Consumer<GameTestHelper> function, int maxTicks) {
        this(path, function, maxTicks, DEFAULT_ENVIRONMENT);
    }

    /**
     * Creates a test that must pass within one second, enough for every test that does not wait for the game.
     *
     * @param path the test's ID without the namespace
     * @param function the test itself
     */
    public GameTestCase(String path, Consumer<GameTestHelper> function) {
        this(path, function, 20);
    }
}
