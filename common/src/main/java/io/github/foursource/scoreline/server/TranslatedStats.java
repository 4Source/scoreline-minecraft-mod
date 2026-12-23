package io.github.foursource.scoreline.server;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CodingErrorAction;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.api.StatAbout;
import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.api.StatFormat;
import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.wire.ModName;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.github.foursource.scoreline.net.wire.StatTarget;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.UnitText;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

/**
 * The stats other mods define through the API, in any language: the mods and a description of each definition, for the hello.
 * <p>
 * A mod may be installed on the server only, so its texts travel in the hello: each key with the text of the mod's own language file in the player's language, else of its English one. A key neither
 * file has travels without a text; the client then shows its own translation, which every client has for Minecraft's keys, or the key. A unit's text that {@link UnitText} refuses or that is too long
 * counts as missing, with a warning.
 * <p>
 * Nothing is read before a player needs it. Each language is then built once and kept until the server restarts, also after a {@code /reload}: a mod's texts are in its jar, which cannot change while
 * the server runs. A language without any file gets the English list and is not kept, so languages a client makes up cannot fill the memory.
 */
public class TranslatedStats {
    /** The language every mod is expected to have a file for, and the one a language without any file gets. */
    private static final String ENGLISH = "en_us";

    /** The sign at the end of a cut text. */
    private static final String CUT_SIGN = "…";

    /** The UTF-8 bytes of {@link #CUT_SIGN}. */
    private static final int CUT_SIGN_BYTES = CUT_SIGN.getBytes(UTF_8).length;

    /** The definitions, in the order the hello lists them. */
    private final List<StatDefinition> definitions;

    /** Where the mods' texts come from. */
    private final LanguageFiles files;

    /** The namespaces of the definitions, each once, in the order they first appear. */
    private final Set<String> namespaces;

    /** One entry per namespace, with the mod's display name. */
    private final List<ModName> mods;

    /** Takes the warnings about keys without English text and about unit texts that cannot be used. */
    private final Consumer<String> warn;

    /** The descriptions of each language built so far, by language. */
    private final Map<String, List<StatDescription>> descriptionsByLanguage = new HashMap<>();

    /** Each namespace's English texts by key; null until a player's language is English, has no file, or lacks a text. */
    private @Nullable Map<String, Map<String, String>> englishTexts;

    /**
     * Builds the mod list; no language file is read yet.
     *
     * @param definitions the API stat definitions the server answers for, in the order the hello lists them
     * @param files where the mods' texts come from
     * @param installedModName the display name of an installed mod by its ID; empty where there is none, for example for a data pack's namespace
     * @param warn takes one warning per key without English text that Minecraft does not know either, when the English texts are first needed; and one per unit text that cannot be used, when its
     * language is first needed
     */
    public TranslatedStats(List<StatDefinition> definitions, LanguageFiles files, Function<String, Optional<String>> installedModName, Consumer<String> warn) {
        this.definitions = List.copyOf(definitions);
        this.files = files;
        this.warn = warn;
        this.namespaces = new LinkedHashSet<>();
        for (StatDefinition definition : this.definitions) {
            namespaces.add(definition.id().getNamespace());
        }

        List<ModName> modNames = new ArrayList<>(namespaces.size());
        for (String namespace : namespaces) {
            modNames.add(new ModName(namespace, cut(installedModName.apply(namespace).orElse(namespace), Protocol.MAX_MOD_NAME_BYTES)));
        }
        this.mods = List.copyOf(modNames);
    }

    /**
     * Gives the mods that define the stats, each once.
     *
     * @return one entry per namespace of the definitions, in the order they first appear, with the installed mod's display name, else the namespace
     */
    public List<ModName> mods() {
        return mods;
    }

    /**
     * Gives the descriptions in a player's language.
     *
     * @param language the language the player's client reports, for example {@code de_de}; any text, as it comes from the client
     * @return one description per definition, in order; the same list for the same language, and the English list for a language no mod has a file for
     */
    public List<StatDescription> descriptionsIn(String language) {
        List<StatDescription> built = descriptionsByLanguage.get(language);
        if (built != null) {
            return built;
        }
        if (language.equals(ENGLISH)) {
            return describeAndKeep(ENGLISH, englishTexts());
        }

        // Not kept unless some mod has the language, so a made-up language costs nothing lasting
        Map<String, Map<String, String>> texts = read(language);
        if (texts.values().stream().allMatch(Map::isEmpty)) {
            return descriptionsIn(ENGLISH);
        }
        warnAboutUnusableUnits(language, texts);
        return describeAndKeep(language, texts);
    }

    /**
     * Gives the English texts; the first call reads them and warns about the missing and the unusable ones.
     *
     * @return each namespace's English texts by key
     */
    private Map<String, Map<String, String>> englishTexts() {
        if (englishTexts == null) {
            englishTexts = read(ENGLISH);
            warnAboutMissingTexts(englishTexts);
            warnAboutUnusableUnits(ENGLISH, englishTexts);
        }
        return englishTexts;
    }

    /**
     * Reads every mod's file of a language.
     *
     * @param language the language
     * @return each namespace's texts by key, empty where the mod has no such file
     */
    private Map<String, Map<String, String>> read(String language) {
        Map<String, Map<String, String>> texts = new HashMap<>();
        for (String namespace : namespaces) {
            texts.put(namespace, files.read(namespace, language));
        }
        return texts;
    }

    /**
     * Describes every definition in a language, and keeps the list for the next player with it.
     *
     * @param language the language
     * @param texts each namespace's texts by key in that language
     * @return one description per definition, in order
     */
    private List<StatDescription> describeAndKeep(String language, Map<String, Map<String, String>> texts) {
        List<StatDescription> descriptions = new ArrayList<>(definitions.size());
        for (StatDefinition definition : definitions) {
            String namespace = definition.id().getNamespace();
            Map<String, String> ofMod = texts.get(namespace);
            StatFormat format = definition.format();
            StatAbout<?> about = definition.about();
            Item icon = definition.icon();
            descriptions.add(new StatDescription(definition.id(), definition.kind(), text(definition.nameKey(), namespace, ofMod), text(definition.typeKey(), namespace, ofMod),
                    new ValueFormat(format.form(), format.decimalPlaces(), unit(definition.unitKey(), namespace, ofMod)), about == null ? null : StatTarget.of(about),
                    icon == null ? null : BuiltInRegistries.ITEM.getKey(icon)));
        }
        List<StatDescription> kept = List.copyOf(descriptions);
        descriptionsByLanguage.put(language, kept);
        return kept;
    }

    /**
     * Makes the text that travels for a name's or a type's key: the one in the player's language, else the English one. An empty text counts as missing, as translation tools write one for what is not
     * translated yet.
     *
     * @param key the translation key, or null where the definition has none
     * @param namespace the mod's namespace
     * @param ofMod the mod's texts by key in the player's language
     * @return null without a key; else the key with its text, cut to {@link Protocol#MAX_TEXT_BYTES}, or without a text where the mod has none
     */
    private @Nullable StatText text(@Nullable String key, String namespace, Map<String, String> ofMod) {
        if (key == null) {
            return null;
        }
        String text = ofMod.getOrDefault(key, "");
        if (text.isEmpty()) {
            text = englishTexts().get(namespace).getOrDefault(key, "");
        }
        return new StatText(key, text.isEmpty() ? null : cut(text, Protocol.MAX_TEXT_BYTES));
    }

    /**
     * Makes the text that travels for a unit's key: the one in the player's language, else the English one. One that cannot be used counts as missing. It is never cut, as that could cut the number's
     * place.
     *
     * @param key the translation key, or null where the definition has no unit
     * @param namespace the mod's namespace
     * @param ofMod the mod's texts by key in the player's language
     * @return null without a key; else the key with its text, or without one where the mod has none that can be used
     */
    private @Nullable StatText unit(@Nullable String key, String namespace, Map<String, String> ofMod) {
        if (key == null) {
            return null;
        }
        String text = ofMod.getOrDefault(key, "");
        if (!isUsableUnit(text)) {
            text = englishTexts().get(namespace).getOrDefault(key, "");
        }
        return new StatText(key, isUsableUnit(text) ? text : null);
    }

    /**
     * Tells whether a unit's text can be sent.
     *
     * @param text the text
     * @return true if it holds the number's place, as {@link UnitText#parse} wants it, and has at most {@link Protocol#MAX_UNIT_BYTES}
     */
    private static boolean isUsableUnit(String text) {
        return text.getBytes(UTF_8).length <= Protocol.MAX_UNIT_BYTES && UnitText.parse(text).isPresent();
    }

    /**
     * Warns once for each unit text of a language that cannot be used, also when several stats share it. A missing or empty one is not meant, see {@link #warnAboutMissingTexts}.
     *
     * @param language the language
     * @param texts each namespace's texts by key in that language
     */
    private void warnAboutUnusableUnits(String language, Map<String, Map<String, String>> texts) {
        // A text is named by its file and key only, so stats that share one give the same warning
        Set<String> found = new LinkedHashSet<>();
        for (StatDefinition definition : definitions) {
            String namespace = definition.id().getNamespace();
            String key = definition.unitKey();
            String text = key == null ? "" : texts.get(namespace).getOrDefault(key, "");
            if (!text.isEmpty() && !isUsableUnit(text)) {
                found.add("The text for " + key + " in assets/" + namespace + "/lang/" + language
                        + ".json cannot be used: a unit needs exactly one %s for the number, %% for a percent sign, and at most " + Protocol.MAX_UNIT_BYTES + " bytes");
            }
        }
        found.forEach(warn);
    }

    /**
     * Warns once for each key that has no English text, unless Minecraft's English file has it: every client knows Minecraft's keys, so a mod may use them without a text of its own.
     *
     * @param texts each namespace's English texts by key
     */
    private void warnAboutMissingTexts(Map<String, Map<String, String>> texts) {
        // Each key with the first definition that lacks it, so a key shared by several definitions is named once
        Map<String, StatDefinition> missing = new LinkedHashMap<>();
        for (StatDefinition definition : definitions) {
            Map<String, String> ofMod = texts.get(definition.id().getNamespace());
            for (String key : new String[] { definition.nameKey(), definition.typeKey(), definition.unitKey() }) {
                if (key != null && ofMod.getOrDefault(key, "").isEmpty()) {
                    missing.putIfAbsent(key, definition);
                }
            }
        }

        // Minecraft's file holds thousands of texts, so it is not read for mods that lack none
        if (missing.isEmpty()) {
            return;
        }
        // Read only to leave out Minecraft's keys; its texts never travel
        missing.keySet().removeAll(files.read(Identifier.DEFAULT_NAMESPACE, ENGLISH).keySet());
        missing.forEach((key, definition) -> {
            String namespace = definition.id().getNamespace();
            warn.accept("The stat " + definition.id() + " has no text for " + key + " in assets/" + namespace + "/lang/" + ENGLISH + ".json, so players without " + namespace
                    + " see the key unless their own language has a text");
        });
    }

    /**
     * Cuts a text to a number of UTF-8 bytes, at a whole character, and marks the cut with {@link #CUT_SIGN}.
     *
     * @param text the text
     * @param maxBytes the most UTF-8 bytes the result may have; more than {@link #CUT_SIGN_BYTES}
     * @return the text itself if it fits; else its longest start that fits with the sign, followed by the sign
     */
    private static String cut(String text, int maxBytes) {
        byte[] bytes = text.getBytes(UTF_8);
        if (bytes.length <= maxBytes) {
            return text;
        }
        // A character the cut splits is malformed at the end of the bytes, and IGNORE drops it, so no replacement character remains
        CharBuffer start = CharBuffer.allocate(maxBytes);
        UTF_8.newDecoder().onMalformedInput(CodingErrorAction.IGNORE).decode(ByteBuffer.wrap(bytes, 0, maxBytes - CUT_SIGN_BYTES), start, true);
        return start.flip() + CUT_SIGN;
    }
}
