package io.github.foursource.scoreline.client.ui.tabview;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Texts as plain strings, 1 px per character unless a test sets a text's width.
 * <p>
 * A translation key the test registered is formatted with its arguments; any other key comes back bare, so a text made from the wrong key shows in what is drawn or decided.
 */
public final class FakeTexts implements TabListTexts<String> {
    /** The format of each registered key, as {@link String#format} takes it. */
    private final Map<String, String> formats = new HashMap<>();
    /** Widths set by the test, by the made text. */
    private final Map<String, Integer> widths = new HashMap<>();

    /**
     * Registers a translation for a key.
     *
     * @param key the translation key
     * @param format the text the key becomes, with {@code %s} for its arguments
     * @return this fake, so a test chains the calls
     */
    public FakeTexts withFormat(String key, String format) {
        formats.put(key, format);
        return this;
    }

    /**
     * Sets the width of a made text, instead of 1 px per character.
     *
     * @param text the text as it is made: for an unregistered key, the key itself
     * @param width its width in pixels
     * @return this fake, so a test chains the calls
     */
    public FakeTexts withWidth(String text, int width) {
        widths.put(text, width);
        return this;
    }

    @Override
    public MeasuredText<String> literal(String text) {
        return measure(text);
    }

    @Override
    public MeasuredText<String> translatable(String key, Object... args) {
        String format = formats.get(key);
        return measure(format == null ? key : String.format(Locale.ROOT, format, args));
    }

    @Override
    public MeasuredText<String> translatableOfKeys(String key, String nameKey, String typeKey) {
        return translatable(key, translate(nameKey), translate(typeKey));
    }

    /**
     * The text a key becomes on its own: its registered format, or the bare key.
     *
     * @param key the translation key
     * @return the translated text, unmeasured
     */
    private String translate(String key) {
        return formats.getOrDefault(key, key);
    }

    /** The text with its width: the one the test set, or its length. */
    private MeasuredText<String> measure(String text) {
        return new MeasuredText<>(text, widths.getOrDefault(text, text.length()));
    }
}
