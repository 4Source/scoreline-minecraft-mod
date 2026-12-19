package io.github.foursource.scoreline.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatKind;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;

public class PackLanguageFilesTest {
    /** A pack in a folder that records how it is used. A mod's jar is a pack like it. */
    private static final class RecordingPack extends PathPackResources {
        /** Every client file looked for so far, in order. */
        final List<String> lookedFor = new ArrayList<>();
        /** Whether someone closed the pack. */
        boolean isClosed;

        /**
         * Creates the pack.
         *
         * @param folder the folder that holds {@code assets} and {@code data}
         */
        RecordingPack(Path folder) {
            super(new PackLocationInfo(folder.getFileName().toString(), Component.empty(), PackSource.BUILT_IN, Optional.empty()), folder);
        }

        @Override
        public @Nullable IoSupplier<InputStream> getResource(PackType type, Identifier location) {
            if (type == PackType.CLIENT_RESOURCES) {
                lookedFor.add(location.toString());
            }
            return super.getResource(type, location);
        }

        @Override
        public void close() {
            isClosed = true;
            super.close();
        }
    }

    @TempDir
    Path dir;

    private final RecordedWarnings warnings = new RecordedWarnings();

    /** Fills vanilla's registries, which definitions and packs rely on. */
    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /**
     * Makes a pack in {@link #dir} with one client file.
     *
     * @param name the pack's name
     * @param file the file's path below {@code assets}
     * @param content what it holds
     * @return the pack
     * @throws IOException if the file cannot be written
     */
    private RecordingPack pack(String name, String file, String content) throws IOException {
        Path path = dir.resolve(name).resolve("assets").resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
        return new RecordingPack(dir.resolve(name));
    }

    /**
     * Makes the resource manager a server has over some packs: it reads their data, not their client files.
     *
     * @param packs the packs; a later one wins
     * @return the manager
     */
    private static ResourceManager serverResources(PackResources... packs) {
        return new MultiPackResourceManager(PackType.SERVER_DATA, List.of(packs));
    }

    /**
     * Bug: the packs read in the wrong order, so a pack that changes a mod's text has no effect; the packs closed, which the running server still reads
     */
    @Test
    void t693_laterPackWinsAndPacksStayOpen() throws IOException {
        RecordingPack first = pack("first", "questmod/lang/de_de.json", "{\"stat.done\": \"Fertig\"}");
        RecordingPack second = pack("second", "questmod/lang/de_de.json", "{\"stat.done\": \"Geschäfte für Händler\"}");
        ResourceManager resources = serverResources(first, second);

        assertEquals("Geschäfte für Händler", new PackLanguageFiles(() -> resources, warnings).read("questmod", "de_de").get("stat.done"));
        assertEquals(List.of(false, false), List.of(first.isClosed, second.isClosed), "closed");
        assertEquals(List.of(), warnings.all);
    }

    /**
     * Bug: a mod's typo stopping the server
     */
    @ParameterizedTest
    @ValueSource(strings = { "{\"stat.done\": ", "", "[\"stat.done\"]" })
    void t693_brokenFileIsAWarning(String content) throws IOException {
        ResourceManager resources = serverResources(pack("mod", "questmod/lang/de_de.json", content));

        assertEquals(Map.of(), new PackLanguageFiles(() -> resources, warnings).read("questmod", "de_de"));
        warnings.assertOneNaming("questmod", "de_de");
    }

    /**
     * Bug: one broken pack taking the good texts of the others with it, or leaving those of its own that stand before the error
     */
    @Test
    void t693_brokenFileLeavesTheOtherPacksTexts() throws IOException {
        // Minecraft's reader passes the first text on before it stops at the second, which is none
        String broken = "{\"stat.done\": \"Halb\", \"stat.gold\": {}}";
        ResourceManager resources = serverResources(pack("first", "questmod/lang/de_de.json", "{\"stat.done\": \"Fertig\", \"stat.gold\": \"Geld\"}"),
                pack("broken", "questmod/lang/de_de.json", broken), pack("last", "questmod/lang/de_de.json", "{\"stat.gold\": \"Gold\"}"));

        assertEquals(Map.of("stat.done", "Fertig", "stat.gold", "Gold"), new PackLanguageFiles(() -> resources, warnings).read("questmod", "de_de"));
        warnings.assertOneNaming("questmod", "de_de", "broken");
    }

    /**
     * Bug: the same warning with its stack trace at every join of a player with that language; a second broken file not named
     */
    @Test
    void t693_brokenFileIsNamedOnce() throws IOException {
        ResourceManager resources = serverResources(pack("first", "questmod/lang/de_de.json", "{"), pack("second", "questmod/lang/de_de.json", "{"));
        PackLanguageFiles files = new PackLanguageFiles(() -> resources, warnings);

        files.read("questmod", "de_de");
        files.read("questmod", "de_de");

        assertEquals(2, warnings.all.size(), () -> "one for each pack: " + warnings.all);
        assertTrue(warnings.all.get(0).message().contains("first"), () -> warnings.all.get(0).message());
        assertTrue(warnings.all.get(1).message().contains("second"), () -> warnings.all.get(1).message());
    }

    /**
     * Bug: a warning for each language a mod is not translated into
     */
    @Test
    void t693_missingFileIsNoWarning() throws IOException {
        ResourceManager resources = serverResources(pack("mod", "questmod/lang/en_us.json", "{\"stat.done\": \"Quests Done\"}"));
        PackLanguageFiles files = new PackLanguageFiles(() -> resources, warnings);

        assertEquals(Map.of(), files.read("questmod", "de_de"), "another language");
        assertEquals(Map.of(), files.read("shopmod", "en_us"), "another mod");
        assertEquals(List.of(), warnings.all);
    }

    /**
     * Bug: texts gone after {@code /reload}, which closes the resource manager the server started with
     */
    @Test
    void t693_asksForTheManagerEachTime() throws IOException {
        List<ResourceManager> current = new ArrayList<>(List.of(serverResources(pack("old", "questmod/lang/en_us.json", "{\"stat.done\": \"Old\"}"))));
        PackLanguageFiles files = new PackLanguageFiles(current::getFirst, warnings);
        assertEquals(Map.of("stat.done", "Old"), files.read("questmod", "en_us"));

        current.set(0, serverResources(pack("new", "questmod/lang/en_us.json", "{\"stat.done\": \"New\"}")));

        assertEquals(Map.of("stat.done", "New"), files.read("questmod", "en_us"));
    }

    /**
     * Bug: a path from the network: a client that names a file of its choice as its language, or one whose path Minecraft refuses with an exception
     */
    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = { "../../a", "DE_DE", "" })
    void t691_neverLooksForAMadeUpPath(String language) throws IOException {
        RecordingPack pack = pack("mod", "questmod/lang/en_us.json", "{\"stat.done\": \"Quests Done\"}");
        ResourceManager resources = serverResources(pack);
        PackLanguageFiles files = new PackLanguageFiles(() -> resources, warnings);
        TranslatedStats stats = new TranslatedStats(List.of(StatDefinition.general(Identifier.parse("questmod:done"), "stat.done", StatKind.COUNTER, player -> 0).build()), files,
                modId -> Optional.empty(), warning -> warnings.accept(warning, null));
        stats.descriptionsIn("en_us");
        // Checked here, so the empty list below cannot come from a pack that records nothing
        assertTrue(pack.lookedFor.contains("questmod:lang/en_us.json"), pack.lookedFor::toString);
        pack.lookedFor.clear();

        assertEquals(Map.of(), files.read("questmod", language));
        assertSame(stats.descriptionsIn("en_us"), stats.descriptionsIn(language));

        assertEquals(List.of(), pack.lookedFor);
        assertEquals(List.of(), warnings.all);
    }
}
