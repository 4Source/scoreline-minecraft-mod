package io.github.foursource.scoreline.client.ui.tabview;

import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

import io.github.foursource.scoreline.net.wire.StatText;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The game's texts: components in their visual order, measured with the game's font. Apart from the {@link TabListReader}, which needs a running client, so the tests and the benchmarks run the same
 * code as the game, with a font of their own.
 * <p>
 * Used on the render thread only. The names and types of stats, alone and joined, are kept until {@link #forget()}, as they change only with the language or the font.
 */
public final class GameTexts implements TabListTexts<FormattedCharSequence> {
    /** Gives a text's width in the game's font. */
    private final ToIntFunction<FormattedCharSequence> font;
    /** The names and types of stats, by their key and fallback. */
    private final Map<StatText, MeasuredText<FormattedCharSequence>> translatables = new HashMap<>();
    /** The texts of {@link #translatableOfTexts(String, StatText, StatText)}, by key, name and type: nested, so finding one builds no joined key. */
    private final Map<String, Map<StatText, Map<StatText, MeasuredText<FormattedCharSequence>>>> translatableOfTexts = new HashMap<>();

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

    /** Makes a text in the player's language, such as the health. Made anew on each call. */
    @Override
    public MeasuredText<FormattedCharSequence> translatable(String key, Object... args) {
        return measure(Component.translatable(key, args));
    }

    /** Makes a stat's name or type in the player's language. Kept until {@link #forget()}, so it is made once per language. */
    @Override
    public MeasuredText<FormattedCharSequence> translatable(StatText text) {
        MeasuredText<FormattedCharSequence> kept = translatables.get(text);
        if (kept == null) {
            kept = measure(text.component());
            translatables.put(text, kept);
        }

        return kept;
    }

    /** Makes a text that joins a stat's name and type. Kept until {@link #forget()}, so each stat header is made once per language. */
    @Override
    public MeasuredText<FormattedCharSequence> translatableOfTexts(String key, StatText name, StatText type) {
        Map<StatText, MeasuredText<FormattedCharSequence>> byType = translatableOfTexts.computeIfAbsent(key, k -> new HashMap<>()).computeIfAbsent(name, n -> new HashMap<>());
        MeasuredText<FormattedCharSequence> kept = byType.get(type);
        if (kept == null) {
            kept = measure(Component.translatable(key, name.component(), type.component()));
            byType.put(type, kept);
        }
        return kept;
    }

    /** Forgets the kept texts, because the language or the font changed; each is made and measured again when it is next asked for. */
    public void forget() {
        translatables.clear();
        translatableOfTexts.clear();
    }
}
