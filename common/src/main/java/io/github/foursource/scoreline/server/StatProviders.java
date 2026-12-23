package io.github.foursource.scoreline.server;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.function.BiConsumer;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatProvider;

/**
 * Collects the stat definitions of all mods when a server starts. This runs the mods' own code, so one broken mod must not cost the others their stats.
 */
public final class StatProviders {
    private StatProviders() {}

    /**
     * Asks each provider for its definitions and joins them, ordered by the providers' class names. A provider that cannot be created, throws, or gives {@code null} or a list with a {@code null}
     * loses all its stats, with one warning; the others keep theirs.
     *
     * @param providers the providers, as {@link java.util.ServiceLoader} iterates them
     * @param warn receives each warning, with the error that caused it
     * @return the definitions, each provider's in its own order; empty without a provider
     */
    public static List<StatDefinition> definitionsOf(Iterator<StatProvider> providers, BiConsumer<String, @Nullable Throwable> warn) {
        List<StatProvider> statProviders = new ArrayList<>();
        while (true) {
            try {
                // Not the loop's condition: ServiceLoader loads the next provider's class in hasNext(), which throws a LinkageError when a class it needs is missing
                if (!providers.hasNext()) {
                    break;
                }
                // Creates the provider, which throws a ServiceConfigurationError when that fails
                statProviders.add(providers.next());
            }
            catch (ServiceConfigurationError | LinkageError e) {
                warn.accept("A mod's stat provider could not be created, its stats are left out", e);
            }
        }
        // The loader's order follows the mods' files. Of two stats with the same ID the first one stays, so without a fixed order a renamed file could change which
        statProviders.sort(Comparator.comparing(p -> p.getClass().getName()));
        List<StatDefinition> statDefinitions = new ArrayList<>();
        for (StatProvider provider : statProviders) {
            // The errors caught are those a mod can cause, as for its value functions; running out of memory is the server's own trouble and passes through
            try {
                // copyOf throws for a null list and for a null in it, before anything is added, so a broken provider never keeps half its stats
                statDefinitions.addAll(List.copyOf(provider.statDefinitions()));
            }
            catch (Exception | LinkageError | AssertionError | StackOverflowError e) {
                warn.accept("The stat provider " + provider.getClass().getName() + " failed, its stats are left out", e);
            }
        }
        return statDefinitions;
    }
}
