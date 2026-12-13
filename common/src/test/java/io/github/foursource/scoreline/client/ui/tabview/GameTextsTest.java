package io.github.foursource.scoreline.client.ui.tabview;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public class GameTextsTest {
    /** Minecraft's own keys, as the language of a test run knows only Minecraft's texts: "Number of Deaths", "%shp" and "%s: %s". */
    private static final String DEATHS_KEY = "stat.minecraft.deaths";
    private static final String HEALTH_KEY = "multiplayer.player.list.hp";
    private static final String PAIR_KEY = "options.generic_value";

    /** The font's pixels per character; a test changes it to change the font. */
    private int charWidth = 2;
    private final GameTexts texts = new GameTexts(text -> string(text).length() * charWidth);

    /** The characters of a text in their visual order. */
    private static String string(FormattedCharSequence text) {
        StringBuilder builder = new StringBuilder();
        text.accept((position, style, codepoint) -> {
            builder.appendCodePoint(codepoint);
            return true;
        });
        return builder.toString();
    }

    /** Checks a text's characters and its width. */
    private void assertText(String expected, MeasuredText<FormattedCharSequence> actual) {
        assertAll(() -> assertEquals(expected, string(actual.text())), () -> assertEquals(expected.length() * charWidth, actual.width(), "width of " + expected));
    }

    /**
     * Bug: a text not measured, or measured without the font
     */
    @Test
    void t596_textsAreMeasured() {
        assertText("1,234", texts.literal("1,234"));
        assertText("alex", texts.measure(Component.literal("al").append("ex")));
        assertText("a line", texts.measure(FormattedCharSequence.forward("a line", net.minecraft.network.chat.Style.EMPTY)));
    }

    /**
     * Bug: a header made again each frame, kept after the language or the font changed, or a health kept although its number changed
     */
    @Test
    void t597_headersAreKeptUntilForgotten() {
        MeasuredText<FormattedCharSequence> deaths = texts.translatable(DEATHS_KEY);
        MeasuredText<FormattedCharSequence> pair = texts.translatableOfKeys(PAIR_KEY, DEATHS_KEY, "stat.minecraft.jump");
        assertText("Number of Deaths", deaths);
        assertText("Number of Deaths: Jumps", pair);
        assertText("5hp", texts.translatable(HEALTH_KEY, 5));
        assertText("6hp", texts.translatable(HEALTH_KEY, 6));
        // Each key counts
        assertText("Jumps", texts.translatable("stat.minecraft.jump"));
        assertText("Jumps: Jumps", texts.translatableOfKeys(PAIR_KEY, "stat.minecraft.jump", "stat.minecraft.jump"));
        assertText("Number of Deaths: Number of Deaths", texts.translatableOfKeys(PAIR_KEY, DEATHS_KEY, DEATHS_KEY));

        charWidth = 3;
        assertSame(deaths, texts.translatable(DEATHS_KEY), "kept");
        assertSame(pair, texts.translatableOfKeys(PAIR_KEY, DEATHS_KEY, "stat.minecraft.jump"), "kept");

        texts.forget();
        assertNotSame(deaths, texts.translatable(DEATHS_KEY), "forgotten");
        assertText("Number of Deaths", texts.translatable(DEATHS_KEY));
        assertText("Number of Deaths: Jumps", texts.translatableOfKeys(PAIR_KEY, DEATHS_KEY, "stat.minecraft.jump"));
    }
}
