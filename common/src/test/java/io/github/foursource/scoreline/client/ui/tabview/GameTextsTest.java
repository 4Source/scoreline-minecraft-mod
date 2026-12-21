package io.github.foursource.scoreline.client.ui.tabview;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.net.wire.StatText;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public class GameTextsTest {
    /** Minecraft's own keys, without fallbacks, as the language of a test run knows only Minecraft's texts: "Number of Deaths", "Jumps", "%shp" and "%s: %s". */
    private static final StatText DEATHS = new StatText("stat.minecraft.deaths", null);
    private static final StatText JUMPS = new StatText("stat.minecraft.jump", null);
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
        MeasuredText<FormattedCharSequence> deaths = texts.translatable(DEATHS);
        MeasuredText<FormattedCharSequence> pair = texts.translatableOfTexts(PAIR_KEY, DEATHS, JUMPS);
        assertText("Number of Deaths", deaths);
        assertText("Number of Deaths: Jumps", pair);
        MeasuredText<FormattedCharSequence> fiveHp = texts.translatable(HEALTH_KEY, 5);
        assertText("5hp", fiveHp);
        assertText("6hp", texts.translatable(HEALTH_KEY, 6));
        assertNotSame(fiveHp, texts.translatable(HEALTH_KEY, 5), "the health is not kept");
        // Each text counts
        assertText("Jumps", texts.translatable(JUMPS));
        assertText("Jumps: Jumps", texts.translatableOfTexts(PAIR_KEY, JUMPS, JUMPS));
        assertText("Number of Deaths: Number of Deaths", texts.translatableOfTexts(PAIR_KEY, DEATHS, DEATHS));

        charWidth = 3;
        assertSame(deaths, texts.translatable(DEATHS), "kept");
        assertSame(pair, texts.translatableOfTexts(PAIR_KEY, DEATHS, JUMPS), "kept");

        texts.forget();
        assertNotSame(deaths, texts.translatable(DEATHS), "forgotten");
        assertText("Number of Deaths", texts.translatable(DEATHS));
        assertText("Number of Deaths: Jumps", texts.translatableOfTexts(PAIR_KEY, DEATHS, JUMPS));
    }

    /**
     * Bug: one server's text shown on the next, because the texts are kept by their key alone; a header made in every frame
     */
    @Test
    void t712_oneKeyWithTwoFallbacksGivesTwoTexts() {
        // A key the test's language has no translation for, as a client without the mod
        StatText english = new StatText("stat.examplemod.balance", "Balance");
        StatText german = new StatText("stat.examplemod.balance", "Kontostand");
        StatText type = new StatText("stat_type.examplemod.money", "Money");

        MeasuredText<FormattedCharSequence> englishAlone = texts.translatable(english);
        MeasuredText<FormattedCharSequence> germanAlone = texts.translatable(german);
        MeasuredText<FormattedCharSequence> englishJoined = texts.translatableOfTexts(PAIR_KEY, english, type);
        MeasuredText<FormattedCharSequence> germanJoined = texts.translatableOfTexts(PAIR_KEY, german, type);
        // The type's fallback counts as well as the name's
        MeasuredText<FormattedCharSequence> otherType = texts.translatableOfTexts(PAIR_KEY, english, new StatText(type.key(), "Geld"));

        assertAll(() -> assertText("Balance", englishAlone), () -> assertText("Kontostand", germanAlone), () -> assertText("Balance: Money", englishJoined),
                () -> assertText("Kontostand: Money", germanJoined), () -> assertText("Balance: Geld", otherType),
                // Equal texts, not the same objects, as each hello brings new ones
                () -> assertSame(englishAlone, texts.translatable(new StatText(english.key(), english.fallback())), "alone, again"),
                () -> assertSame(germanJoined, texts.translatableOfTexts(PAIR_KEY, new StatText(german.key(), german.fallback()), new StatText(type.key(), type.fallback())), "joined, again"));

        texts.forget();
        assertAll(() -> assertNotSame(englishAlone, texts.translatable(english), "alone, forgotten"),
                () -> assertNotSame(germanJoined, texts.translatableOfTexts(PAIR_KEY, german, type), "joined, forgotten"));
    }
}
