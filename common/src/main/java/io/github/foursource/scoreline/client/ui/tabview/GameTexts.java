package io.github.foursource.scoreline.client.ui.tabview;

import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The game's texts: components in their visual order, measured with the game's font. Apart from the {@link TabListReader}, which needs a running client, so the tests and the benchmarks run the same
 * code as the game, with a font of their own.
 * <p>
 * Used on the render thread only. Translated texts without arguments and those made from keys alone are kept until {@link #forget()}, as they change only with the language or the font.
 */
public final class GameTexts implements TabListTexts<FormattedCharSequence> {
    /** Gives a text's width in the game's font. */
    private final ToIntFunction<FormattedCharSequence> font;
    /** The translated texts made without arguments, such as the stat headers, by their key. */
    private final Map<String, MeasuredText<FormattedCharSequence>> translatables = new HashMap<>();
    /** The texts of {@link #translatableOfKeys}, by key, name key and type key: nested, so finding one builds no joined key. */
    private final Map<String, Map<String, Map<String, MeasuredText<FormattedCharSequence>>>> translatablesOfKeys = new HashMap<>();

    /**
     * Creates the texts; nothing is made until one is asked for.
     *
     * @param font gives a text's width in pixels
     */
    public GameTexts(ToIntFunction<FormattedCharSequence> font) {
        this.font = font;
    }

    /**
     * Puts a component into its visual order and measures it.
     *
     * @param component the text, with its styles
     * @return the measured text, made anew on each call
     */
    public MeasuredText<FormattedCharSequence> measure(Component component) {
        return measure(component.getVisualOrderText());
    }

    /**
     * Measures a text that is in its visual order already, such as a wrapped line.
     *
     * @param text the text
     * @return the text with its width
     */
    public MeasuredText<FormattedCharSequence> measure(FormattedCharSequence text) {
        return new MeasuredText<>(text, font.applyAsInt(text));
    }

    /** Makes a literal text. Made anew on each call; {@link StatCellTexts} keeps those of the stat cells. */
    @Override
    public MeasuredText<FormattedCharSequence> literal(String text) {
        return measure(Component.literal(text));
    }

    /**
     * Makes a text in the player's language. One without arguments is kept by its key until {@link #forget()}, so a stat header is made once per language; one with arguments, such as the health, is
     * made anew on each call.
     */
    @Override
    public MeasuredText<FormattedCharSequence> translatable(String key, Object... args) {
        if (args.length == 0) {
            return translatables.computeIfAbsent(key, k -> measure(Component.translatable(k)));
        }
        return measure(Component.translatable(key, args));
    }

    /** Makes a text from three translation keys. Kept until {@link #forget()}, so each stat header is made once per language. */
    @Override
    public MeasuredText<FormattedCharSequence> translatableOfKeys(String key, String nameKey, String typeKey) {
        return translatablesOfKeys.computeIfAbsent(key, k -> new HashMap<>()).computeIfAbsent(nameKey, k -> new HashMap<>()).computeIfAbsent(typeKey,
                k -> measure(Component.translatable(key, Component.translatable(nameKey), Component.translatable(typeKey))));
    }

    /** Forgets the kept texts, because the language or the font changed; each is made and measured again when it is next asked for. */
    public void forget() {
        translatables.clear();
        translatablesOfKeys.clear();
    }
}
