package io.github.foursource.scoreline.client.ui.tabview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.foursource.scoreline.client.ui.text.StatValueKind;

public class StatColumnTest {
    private static final String DEATHS = "minecraft.custom:minecraft.deaths";
    private static final String PLAY_TIME = "minecraft.custom:minecraft.play_time";

    /**
     * Bug: colon or dots replaced wrongly
     */
    @Test
    void t230_translationKeyFromId() {
        assertEquals("stat.minecraft.deaths", StatColumn.custom(DEATHS, StatValueKind.COUNT).translationKey());
    }

    /**
     * Bug: malformed ID gives a key like {@code stat.} that shows as raw text; an ID without the stat type ({@code minecraft.deaths}) accepted
     */
    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = { "deaths", "", "minecraft.custom:", "a:b", "minecraft.deaths" })
    void t231_malformedIdThrows(String statId) {
        assertThrows(IllegalArgumentException.class, () -> StatColumn.custom(statId, StatValueKind.COUNT));
    }

    /**
     * Bug: columns swapped or formatted with the wrong format
     */
    @Test
    void t232_fixedColumns() {
        assertEquals(List.of(new StatColumn(PLAY_TIME, "stat.minecraft.play_time", StatValueKind.TIME), new StatColumn(DEATHS, "stat.minecraft.deaths", StatValueKind.COUNT)), StatColumn.FIXED);
    }
}
