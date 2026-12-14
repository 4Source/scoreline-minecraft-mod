package io.github.foursource.scoreline.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.api.StatProvider;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;

public class StatProvidersTest {
    private static StatDefinition alphaOne;
    private static StatDefinition alphaTwo;
    private static StatDefinition beta;

    private final RecordedWarnings warnings = new RecordedWarnings();

    /** A good provider, the first by class name. Its stats are not in the order of their IDs, so sorting them would show. */
    private static class AlphaProvider implements StatProvider {
        @Override
        public List<StatDefinition> statDefinitions() {
            return List.of(alphaTwo, alphaOne);
        }
    }

    /** A good provider, the second by class name. */
    private static class BetaProvider implements StatProvider {
        @Override
        public List<StatDefinition> statDefinitions() {
            return List.of(beta);
        }
    }

    /** A provider with a bug. */
    private static class ThrowingProvider implements StatProvider {
        /** What it throws. */
        private final RuntimeException error = new IllegalStateException("the mod's own bug");

        @Override
        public List<StatDefinition> statDefinitions() {
            throw error;
        }
    }

    /** A provider built for another version of something. */
    private static class OutdatedProvider implements StatProvider {
        /** What it throws. */
        private final Error error = new NoClassDefFoundError("a class of another version");

        @Override
        public List<StatDefinition> statDefinitions() {
            throw error;
        }
    }

    /** A provider that gives no list at all. */
    private static class NullProvider implements StatProvider {
        @Override
        public List<StatDefinition> statDefinitions() {
            return null;
        }
    }

    /** A provider with a good stat and a null in its list. */
    private static class NullItemProvider implements StatProvider {
        @Override
        public List<StatDefinition> statDefinitions() {
            return Arrays.asList(beta, null);
        }
    }

    /** A provider during which the server runs out of memory. */
    private static class OutOfMemoryProvider implements StatProvider {
        @Override
        public List<StatDefinition> statDefinitions() {
            throw new OutOfMemoryError("thrown by the test");
        }
    }

    /** Fills vanilla's registries and makes the definitions, whose classes read them. */
    @BeforeAll
    static void makeDefinitions() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        alphaOne = definition("alphamod:one");
        alphaTwo = definition("alphamod:two");
        beta = definition("betamod:one");
    }

    /**
     * Makes a general definition whose values do not matter.
     *
     * @param id its ID
     * @return the definition
     */
    private static StatDefinition definition(String id) {
        return StatDefinition.general(Identifier.parse(id), "stat.name", StatKind.COUNTER, player -> 0).build();
    }

    /**
     * Iterates as {@link java.util.ServiceLoader} does: {@code next()} creates each provider, and goes on with the one after it when creating one failed.
     *
     * @param providers creates each provider, or throws
     * @return the iterator
     */
    @SafeVarargs
    private static Iterator<StatProvider> iteratorOf(Supplier<StatProvider>... providers) {
        Iterator<Supplier<StatProvider>> suppliers = List.of(providers).iterator();
        return new Iterator<>() {
            @Override
            public boolean hasNext() {
                return suppliers.hasNext();
            }

            @Override
            public StatProvider next() {
                return suppliers.next().get();
            }
        };
    }

    /**
     * Iterates as {@link java.util.ServiceLoader} does when it cannot load a provider's class, because a class that one needs is missing: {@code hasNext()} throws, and the following call goes on with
     * the provider after it.
     *
     * @param entries the providers, and an error in place of each that cannot be loaded
     * @return the iterator
     */
    private static Iterator<StatProvider> loading(Object... entries) {
        Deque<Object> left = new ArrayDeque<>(List.of(entries));
        return new Iterator<>() {
            @Override
            public boolean hasNext() {
                if (left.peek() instanceof Error error) {
                    left.remove();
                    throw error;
                }
                return !left.isEmpty();
            }

            @Override
            public StatProvider next() {
                return (StatProvider) left.remove();
            }
        };
    }

    /**
     * Asserts that a broken provider between two good ones gives one warning and takes nothing from the good ones.
     *
     * @param className the class the warning must name
     * @param error the error the warning must carry, or null when the provider threw none
     * @param broken creates the provider, or throws
     */
    private void assertBroken(String className, @Nullable Throwable error, Supplier<StatProvider> broken) {
        warnings.all.clear();

        List<StatDefinition> definitions = StatProviders.definitionsOf(iteratorOf(AlphaProvider::new, broken, BetaProvider::new), warnings);

        assertEquals(List.of(alphaTwo, alphaOne, beta), definitions, className);
        RecordedWarnings.Warning warning = warnings.assertOneNaming();
        // Only the error knows the class of a provider that was never created, and the log prints the error's message too
        assertTrue((warning.message() + warning.error()).contains(className), () -> "the warning should name " + className + ": " + warning);
        if (error != null) {
            assertSame(error, warning.error());
        }
    }

    /**
     * Bug: the order of the mods' files deciding which of two equal stats stays
     */
    @Test
    void t679_orderDoesNotDependOnTheProviders() {
        List<StatDefinition> expected = List.of(alphaTwo, alphaOne, beta);

        assertEquals(expected, StatProviders.definitionsOf(iteratorOf(AlphaProvider::new, BetaProvider::new), warnings));
        assertEquals(expected, StatProviders.definitionsOf(iteratorOf(BetaProvider::new, AlphaProvider::new), warnings));
        assertEquals(List.of(), warnings.all);
    }

    /**
     * Bug: one broken mod removing every mod's stats, or half of a broken mod's stats kept
     */
    @Test
    void t679_brokenProviderLosesOnlyItsOwnStats() {
        ServiceConfigurationError notCreated = new ServiceConfigurationError("Provider testmod.Gone could not be instantiated");
        ThrowingProvider throwing = new ThrowingProvider();
        OutdatedProvider outdated = new OutdatedProvider();

        assertBroken("testmod.Gone", notCreated, () -> {
            throw notCreated;
        });
        assertBroken(ThrowingProvider.class.getName(), throwing.error, () -> throwing);
        assertBroken(OutdatedProvider.class.getName(), outdated.error, () -> outdated);
        assertBroken(NullProvider.class.getName(), null, NullProvider::new);
        assertBroken(NullItemProvider.class.getName(), null, NullItemProvider::new);
    }

    /**
     * Bug: a mod built for another version of something stopping the server's start, because its class fails while the loader looks for the next provider and not while it creates one
     */
    @Test
    void t679_providerWhoseClassCannotBeLoaded() {
        NoClassDefFoundError first = new NoClassDefFoundError("testmod/First");
        NoClassDefFoundError last = new NoClassDefFoundError("testmod/Last");

        assertEquals(List.of(alphaTwo, alphaOne, beta), StatProviders.definitionsOf(loading(first, new AlphaProvider(), new BetaProvider(), last), warnings));
        assertEquals(List.of(first, last), warnings.all.stream().map(RecordedWarnings.Warning::error).toList());
    }

    /**
     * Bug: several broken mods sharing one warning, so that an admin finds only the first
     */
    @Test
    void t679_eachBrokenProviderHasItsWarning() {
        List<StatDefinition> definitions = StatProviders.definitionsOf(iteratorOf(ThrowingProvider::new, NullProvider::new, AlphaProvider::new, NullItemProvider::new), warnings);

        assertEquals(List.of(alphaTwo, alphaOne), definitions);
        assertEquals(3, warnings.all.size(), () -> "warnings: " + warnings.all);
    }

    /**
     * Bug: the server's own failure swallowed and blamed on the mod
     */
    @Test
    void t679_errorOfTheServerPassesThrough() {
        assertThrows(OutOfMemoryError.class, () -> StatProviders.definitionsOf(iteratorOf(OutOfMemoryProvider::new), warnings));
        assertEquals(List.of(), warnings.all);
    }

    /**
     * Bug: a warning, or an exception, on every server without such a mod
     */
    @Test
    void t679_noProviderGivesNothing() {
        assertEquals(List.of(), StatProviders.definitionsOf(Collections.emptyIterator(), warnings));
        assertEquals(List.of(), warnings.all);
    }
}
