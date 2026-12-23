package io.github.foursource.scoreline.server;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Reads the mods' language files from the server's packs.
 * <p>
 * A dedicated server loads only the English texts into its {@link Language}, but each mod's jar is one of its packs, which also hold the client files. Each pack is asked directly rather than through
 * a second resource manager, which would have to stay open, as closing it would close the packs the server still uses.
 */
public class PackLanguageFiles implements LanguageFiles {
    /** What a language may consist of; it comes from the client and becomes part of a path, so nothing else is ever looked for. */
    private static final Pattern LANGUAGE = Pattern.compile("[a-z0-9_]+");

    /** The server's current resource manager; asked on every read, because {@code /reload} replaces it. */
    private final Supplier<ResourceManager> serverResources;

    /** Takes a warning and its cause. */
    private final BiConsumer<String, @Nullable Throwable> warn;

    /** Every warning given so far; a file is read again for each player whose language has no other file, and is named only once. */
    private final Set<String> warned = new HashSet<>();

    /**
     * Creates the reader.
     *
     * @param serverResources gives the server's current resource manager
     * @param warn takes a warning about a file that cannot be read, with its cause
     */
    public PackLanguageFiles(Supplier<ResourceManager> serverResources, BiConsumer<String, @Nullable Throwable> warn) {
        this.serverResources = serverResources;
        this.warn = warn;
    }

    /**
     * Reads a mod's texts in a language from every pack that has the file; a later pack's text wins, as in the game's own resource loading. A file that cannot be read is left out as a whole, with one
     * warning however often it is asked for; the other packs' texts still count.
     *
     * @param namespace the mod's namespace
     * @param language the language; one not made of {@code a-z0-9_} is never looked for
     * @return the texts by key; empty without a readable file, and for a language of other characters
     */
    @Override
    public Map<String, String> read(String namespace, String language) {
        if (!LANGUAGE.matcher(language).matches()) {
            return Map.of();
        }

        Identifier file = Identifier.fromNamespaceAndPath(namespace, "lang/" + language + ".json");
        Map<String, String> texts = new HashMap<>();
        for (PackResources pack : serverResources.get().listPacks().toList()) {
            IoSupplier<InputStream> resource = pack.getResource(PackType.CLIENT_RESOURCES, file);
            if (resource == null) {
                continue;
            }
            // A map of its own, so a file that breaks off halfway leaves nothing behind
            Map<String, String> ofPack = new HashMap<>();
            try (InputStream in = resource.get()) {
                Language.loadFromJson(in, ofPack::put);
                texts.putAll(ofPack);
            }
            catch (IOException | RuntimeException e) {
                // Broken JSON is a RuntimeException of Gson; one broken file must not stop the server
                String warning = "Cannot read " + file + " in the pack " + pack.packId() + ", so the names of API stats are sent without its texts";
                if (warned.add(warning)) {
                    warn.accept(warning, e);
                }
            }
        }
        return texts;
    }
}
