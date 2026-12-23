package io.github.foursource.scoreline.server;

import static io.github.foursource.scoreline.api.StatDefinition.NO_VALUE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatKind;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;

public class ApiStatTest {
    /** The mod that defines the stats. */
    private static final String MOD = "questmod";
    /** The stat that goes wrong. */
    private static final String BROKEN = MOD + ":broken";
    /** Another stat of the same mod. */
    private static final String DONE = MOD + ":done";
    /** The longest time one answer may take without a warning: 5 ms. */
    private static final long LIMIT_NANOS = 5_000_000;

    private final FakeGameServer game = new FakeGameServer();
    private final RecordedWarnings warnings = new RecordedWarnings();
    private final FakePlayer a = player(0xa);
    private final FakePlayer b = player(0xb);
    private final FakePlayer c = player(0xc);
    private final List<FakePlayer> players = List.of(a, b, c);
    /** The time the stats read; a value function moves it. Starts far above the limit, so that a time taken for a duration shows. */
    private long nowNanos = 1_000 * LIMIT_NANOS;

    /** Fills vanilla's registries, which a definition's classes read. */
    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /**
     * Makes a player without any value of Minecraft's stats.
     *
     * @param id the player's number, from which the UUID is made
     * @return the player
     */
    private static FakePlayer player(long id) {
        return new FakePlayer(new UUID(0, id), Set.of(), Map.of());
    }

    /**
     * Makes a general definition. Its own value function is never called: the values come from {@link #game}.
     *
     * @param id its ID
     * @return the definition
     */
    private static StatDefinition definition(String id) {
        return StatDefinition.general(Identifier.parse(id), "stat.name", StatKind.COUNTER, player -> 0).build();
    }

    /**
     * Makes the stat of a general definition.
     *
     * @param definition the definition
     * @return the stat, on {@link #game} and the test's clock
     */
    private ApiStat<FakePlayer> statOf(StatDefinition definition) {
        return new ApiStat<>(game, definition.id().toString(), new ProvidedDefinition(definition, warnings), null, () -> nowNanos);
    }

    /**
     * Asks a stat for the values of {@link #players}.
     *
     * @param stat the stat
     * @return one value per player, in their order
     */
    private List<Long> valuesOf(ServerStat<FakePlayer> stat) {
        Long[][] rows = new Long[players.size()][3];
        stat.fillColumn(players, 1, rows);
        List<Long> values = new ArrayList<>();
        for (Long[] row : rows) {
            assertNull(row[0], "the column before belongs to another stat");
            assertNull(row[2], "the column after belongs to another stat");
            values.add(row[1]);
        }
        return values;
    }

    /**
     * Throws an error from a value function.
     *
     * @param error the error
     * @return never
     */
    private static long fail(Error error) {
        throw error;
    }

    /**
     * Gives a value after some time on the test's clock.
     *
     * @param nanos how long it takes
     * @return the value, 3
     */
    private long answerAfter(long nanos) {
        nowNanos += nanos;
        return 3;
    }

    /**
     * Bug: a mod's bug crashing the server, spoiling the mod's other stats, or writing a log line per second
     */
    @Test
    void t673_throwingFunctionIsSwitchedOffWithOneWarning() {
        StatDefinition broken = definition(BROKEN);
        IllegalStateException error = new IllegalStateException("the mod's own bug");
        game.setApiValue(a, broken, () -> 5);
        game.setApiValue(b, broken, () -> {
            throw error;
        });
        game.setApiValue(c, broken, () -> 7);
        StatDefinition done = definition(DONE);
        players.forEach(player -> game.setApiValue(player, done, () -> 9));
        ApiStat<FakePlayer> brokenStat = statOf(broken);

        assertEquals(List.of(5L, NO_VALUE, NO_VALUE), valuesOf(brokenStat), "the answer in which it throws");
        List<FakeGameServer.ApiRead> readsBefore = List.copyOf(game.apiReads);
        assertEquals(List.of(new FakeGameServer.ApiRead(a, broken, null), new FakeGameServer.ApiRead(b, broken, null)), readsBefore, "not asked any more after it threw");

        assertEquals(List.of(NO_VALUE, NO_VALUE, NO_VALUE), valuesOf(brokenStat), "the next answer");
        assertEquals(readsBefore, game.apiReads, "not asked again in the next answer");
        assertSame(error, warnings.assertOneAboutStat(BROKEN, MOD).error());

        assertEquals(List.of(9L, 9L, 9L), valuesOf(statOf(done)), "another definition of the mod");
    }

    /**
     * Bug: a second warning that blames the mod for being slow, because the time to log its error counts too
     */
    @Test
    void t673_loggingTheErrorIsNotTheModsTime() {
        StatDefinition broken = definition(BROKEN);
        game.setApiValue(a, broken, () -> fail(new AssertionError("the mod's own check")));
        ProvidedDefinition provided = new ProvidedDefinition(broken, (message, error) -> {
            nowNanos += 2 * LIMIT_NANOS;
            warnings.accept(message, error);
        });

        assertEquals(List.of(NO_VALUE, NO_VALUE, NO_VALUE), valuesOf(new ApiStat<>(game, BROKEN, provided, null, () -> nowNanos)));

        assertTrue(provided.isSwitchedOff());
        warnings.assertOneAboutStat(BROKEN, MOD);
    }

    /**
     * Bug: a second warning when the definition is switched off again
     */
    @Test
    void t673_switchingOffTwiceWarnsOnce() {
        ProvidedDefinition provided = new ProvidedDefinition(definition(BROKEN), warnings);
        assertFalse(provided.isSwitchedOff(), "at the start");
        IllegalStateException first = new IllegalStateException("first");

        provided.switchOff(BROKEN, first);
        provided.switchOff(BROKEN, new IllegalStateException("second"));

        assertTrue(provided.isSwitchedOff());
        assertSame(first, warnings.assertOneAboutStat(BROKEN, MOD).error());
    }

    /**
     * The errors of T-674 that come from a mod.
     *
     * @return the errors
     */
    static Stream<Error> modErrors() {
        return Stream.of(new NoClassDefFoundError("a class of another version"), new AssertionError("the mod's own check"), new StackOverflowError());
    }

    /**
     * Bug: an outdated mod, or one that calls itself without end, taking the server down, because only exceptions are caught
     *
     * @param error what the value function throws
     */
    @ParameterizedTest
    @MethodSource("modErrors")
    void t674_errorOfTheModSwitchesOff(Error error) {
        StatDefinition broken = definition(BROKEN);
        players.forEach(player -> game.setApiValue(player, broken, () -> fail(error)));
        ApiStat<FakePlayer> stat = statOf(broken);

        assertEquals(List.of(NO_VALUE, NO_VALUE, NO_VALUE), valuesOf(stat));
        assertEquals(List.of(NO_VALUE, NO_VALUE, NO_VALUE), valuesOf(stat), "the next answer");

        assertEquals(1, game.apiReads.size(), "times the function was called");
        assertSame(error, warnings.assertOneAboutStat(BROKEN, MOD).error());
    }

    /**
     * Bug: the server's own failure swallowed and blamed on the mod
     */
    @Test
    void t674_errorOfTheServerPassesThrough() {
        StatDefinition definition = definition(DONE);
        OutOfMemoryError error = new OutOfMemoryError("thrown by the test");
        players.forEach(player -> game.setApiValue(player, definition, () -> fail(error)));
        ApiStat<FakePlayer> stat = statOf(definition);

        assertSame(error, assertThrows(OutOfMemoryError.class, () -> valuesOf(stat)));

        assertEquals(List.of(), warnings.all);
        players.forEach(player -> game.setApiValue(player, definition, () -> 1));
        assertEquals(List.of(1L, 1L, 1L), valuesOf(stat), "still switched on");
    }

    /**
     * Bug: a warning per request; the time measured per player, so many small ones are never noticed; the limit off by one
     */
    @Test
    void t675_slowStatWarnsOnce() {
        StatDefinition slow = definition(BROKEN);
        game.setApiValue(a, slow, () -> answerAfter(LIMIT_NANOS - 2));
        game.setApiValue(b, slow, () -> answerAfter(1));
        game.setApiValue(c, slow, () -> answerAfter(1));
        ApiStat<FakePlayer> stat = statOf(slow);

        assertEquals(List.of(3L, 3L, 3L), valuesOf(stat));
        assertEquals(List.of(), warnings.all, "5 ms for all players together");

        game.setApiValue(c, slow, () -> answerAfter(2));
        assertEquals(List.of(3L, 3L, 3L), valuesOf(stat));
        warnings.assertOneAboutStat(BROKEN, MOD);

        for (int i = 0; i < 10; i++) {
            assertEquals(List.of(3L, 3L, 3L), valuesOf(stat), "a slow stat still answers");
        }
        warnings.assertOneAboutStat(BROKEN, MOD);
    }
}
