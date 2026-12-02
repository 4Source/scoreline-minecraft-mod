package io.github.foursource.scoreline.client.ui.tabview;

import static io.github.foursource.scoreline.net.Protocol.DEATHS;
import static io.github.foursource.scoreline.net.Protocol.PLAY_TIME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.foursource.scoreline.client.ui.text.StatValueFormat;

public class StatColumnTest {
    /**
     * Bug: colon or dots replaced wrongly
     */
    @Test
    void t230_translationKeyFromId() {
        assertEquals("stat.minecraft.deaths", StatColumn.custom(DEATHS, StatValueFormat.COUNT).translationKey());
    }

    /**
     * Bug: malformed ID gives a key like {@code stat.} that shows as raw text; an ID without the stat type ({@code minecraft.deaths}) accepted
     */
    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = { "deaths", "", "minecraft.custom:", "a:b", "minecraft.deaths" })
    void t231_malformedIdThrows(String statId) {
        assertThrows(IllegalArgumentException.class, () -> StatColumn.custom(statId, StatValueFormat.COUNT));
    }

    /**
     * Bug: columns swapped or formatted with the wrong format
     */
    @Test
    void t232_fixedColumns() {
        assertEquals(List.of(new StatColumn(PLAY_TIME, "stat.minecraft.play_time", StatValueFormat.TIME), new StatColumn(DEATHS, "stat.minecraft.deaths", StatValueFormat.COUNT)), StatColumn.FIXED);
    }
}
