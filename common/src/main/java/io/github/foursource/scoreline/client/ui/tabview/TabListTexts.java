package io.github.foursource.scoreline.client.ui.tabview;

import io.github.foursource.scoreline.net.wire.StatText;

/**
 * Makes the texts Scoreline adds to the list, in the game's language, and measures them with the game's font: the two ways Minecraft makes a text.
 * <p>
 * Texts the game already holds (names, scores, the server's header and footer) come measured from the reader instead. The game's implementation needs a running client; tests use a fake that returns
 * the text itself.
 *
 * @param <T> the type of the texts the game draws
 */
public interface TabListTexts<T> {

    /**
     * A text shown as it is, like {@code Component.literal}: stat values, "–" and numbers.
     *
     * @param text the text to show
     * @return the text, measured
     */
    MeasuredText<T> literal(String text);

    /**
     * A text in the player's language, like {@code Component.translatable}: the health.
     *
     * @param key the translation key
     * @param args the values the translation puts in its placeholders
     * @return the translated text, measured
     */
    MeasuredText<T> translatable(String key, Object... args);

    /**
     * The name or type of a stat in the player's language: the translation of its key, or its fallback.
     *
     * @param text the key with its fallback
     * @return the text, measured
     */
    MeasuredText<T> translatable(StatText text);

    /**
     * A translated text whose two arguments are a stat's name and type, such as a header "Diamond Ore: Times Mined". Takes exactly two, so a call makes no array.
     *
     * @param key the translation key of the text around the arguments
     * @param name the first argument
     * @param type the second argument
     * @return the translated text, measured
     */
    MeasuredText<T> translatableOfTexts(String key, StatText name, StatText type);
}
