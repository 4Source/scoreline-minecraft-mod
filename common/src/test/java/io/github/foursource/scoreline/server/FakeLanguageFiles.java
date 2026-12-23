package io.github.foursource.scoreline.server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Language files for tests: holds texts in memory and records which files were asked for. */
class FakeLanguageFiles implements LanguageFiles {
    /** Every file asked for so far, in order, as {@code namespace/language}. */
    final List<String> reads = new ArrayList<>();

    /** The texts of each file, by {@code namespace/language}. */
    private final Map<String, Map<String, String>> files = new HashMap<>();

    /**
     * Adds a file, or replaces the one there is.
     *
     * @param namespace the mod's ID
     * @param language the language, for example {@code de_de}
     * @param texts the texts by key
     * @return these files, so a test can add several in a row
     */
    FakeLanguageFiles with(String namespace, String language, Map<String, String> texts) {
        files.put(namespace + "/" + language, texts);
        return this;
    }

    @Override
    public Map<String, String> read(String namespace, String language) {
        String file = namespace + "/" + language;
        reads.add(file);
        return files.getOrDefault(file, Map.of());
    }
}
