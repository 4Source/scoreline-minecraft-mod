package io.github.foursource.scoreline.server;

import java.util.Map;

/** Gives a mod's texts in a language, as its language file {@code assets/<namespace>/lang/<language>.json} holds them. */
public interface LanguageFiles {
    /**
     * Reads a mod's texts in a language.
     *
     * @param namespace the mod's namespace, for example {@code questmod}
     * @param language the language, for example {@code de_de}; any text, as it may come from a client
     * @return the texts by key; empty when there is no such file or it cannot be read
     */
    Map<String, String> read(String namespace, String language);
}
