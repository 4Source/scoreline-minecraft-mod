package io.github.foursource.scoreline.client;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The client settings the client benchmarks share: all six columns set, each to another stat, so every column counts and nothing is left out as a duplicate.
 */
final class BenchmarkClientSettings {
    /** The six columns' stat IDs, in column order. */
    static final List<String> SIX_STAT_IDS = List.of("minecraft.custom:minecraft.play_time", "minecraft.custom:minecraft.deaths", "minecraft.custom:minecraft.jump",
            "minecraft.mined:minecraft.diamond_ore", "minecraft.killed:minecraft.zombie", "minecraft.used:minecraft.diamond_pickaxe");

    /** Not instantiated: a holder of static helpers. */
    private BenchmarkClientSettings() {}

    /**
     * Client settings with {@link #SIX_STAT_IDS} as the six columns. The settings are loaded from a new temporary folder, so a benchmark never reads or writes a real config file. Any warning fails
     * the setup: with no file and valid IDs there is nothing to warn about.
     *
     * @return the settings, their column list already built
     * @throws IllegalStateException if the settings warn, or {@link ClientSettings#statColumnIds()} does not list the six IDs
     */
    static ClientSettings sixColumns() {
        ClientSettings settings;
        try {
            Path dir = Files.createTempDirectory("scoreline-benchmark");
            // Deleted in the reverse order of registration: the file first, then its folder
            dir.toFile().deleteOnExit();
            dir.resolve(ClientSettings.FILE_NAME).toFile().deleteOnExit();
            settings = ClientSettings.load(dir, dir.resolve("defaultconfigs"), warning -> {
                throw new IllegalStateException("unexpected settings warning: " + warning);
            });
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        settings.set(ClientSettings.STAT_COLUMNS, SIX_STAT_IDS);

        if (!settings.statColumnIds().equals(SIX_STAT_IDS)) {
            throw new IllegalStateException("the six columns should be chosen: " + settings.statColumnIds());
        }
        return settings;
    }
}
