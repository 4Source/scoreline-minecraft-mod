package io.github.foursource.scoreline.api;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

public class StatFormatTest {
    /** The namespace of the mod whose stat uses the format. */
    private static final String MOD = "testmod";

    /**
     * Bug: a format the client cannot write; the limits off by one
     */
    @Test
    void t665_decimalPlacesFromOneToNine() {
        assertAll(() -> assertEquals(StatFormat.Form.DECIMALS, StatFormat.decimals(1).form(), "form"), () -> assertEquals(1, StatFormat.decimals(1).decimalPlaces(), "1"),
                () -> assertEquals(9, StatFormat.decimals(9).decimalPlaces(), "9"), () -> assertThrows(IllegalArgumentException.class, () -> StatFormat.decimals(0), "0"),
                () -> assertThrows(IllegalArgumentException.class, () -> StatFormat.decimals(10), "10"));
    }

    /**
     * Bug: one form sent as another
     */
    @Test
    void t665_timeAndDistanceKnowTheirForm() {
        StatFormat time = StatFormat.time();
        assertAll(() -> assertEquals(StatFormat.Form.TIME, time.form(), "time: form"), () -> assertEquals(StatFormat.Form.DISTANCE, StatFormat.distance().form(), "distance: form"));
    }

    /**
     * Bug: a shared format changed by another stat; the first unit kept instead of the last
     */
    @Test
    void t666_laterUnitWinsAndLeavesTheEarlierFormatAlone() {
        StatFormat first = StatFormat.number().unitKey("a");
        StatFormat second = first.unitKey("b");
        assertAll(() -> assertEquals("b", second.unitKeyFor(MOD), "second"), () -> assertEquals("a", first.unitKeyFor(MOD), "first"));
    }

    /**
     * Bug: a path taken for a whole key, or the other way round, because the earlier unit was of the other sort
     */
    @Test
    void t666_laterUnitWinsAcrossPathAndWholeKey() {
        assertAll(() -> assertEquals("unit.testmod.coins", StatFormat.number().unitKey("whole").unit("coins").unitKeyFor(MOD), "path after whole key"),
                () -> assertEquals("whole", StatFormat.number().unit("coins").unitKey("whole").unitKeyFor(MOD), "whole key after path"));
    }

    /**
     * Bug: a second unit accepted on a format that writes its own
     */
    @Test
    void t666_timeAndDistanceTakeNoUnit() {
        StatFormat time = StatFormat.time();
        StatFormat distance = StatFormat.distance();
        assertAll(() -> assertThrows(IllegalStateException.class, () -> time.unit("a"), "time: unit"), () -> assertThrows(IllegalStateException.class, () -> time.unitKey("a"), "time: unitKey"),
                () -> assertThrows(IllegalStateException.class, () -> distance.unit("a"), "distance: unit"),
                () -> assertThrows(IllegalStateException.class, () -> distance.unitKey("a"), "distance: unitKey"));
    }

    /**
     * Bug: a unit refused on decimals; the decimal places lost when a unit is added
     */
    @Test
    void t666_decimalsKeepTheirPlacesWithAUnit() {
        StatFormat coins = StatFormat.decimals(2).unit("coins");
        assertAll(() -> assertEquals(StatFormat.Form.DECIMALS, coins.form(), "form"), () -> assertEquals(2, coins.decimalPlaces(), "decimalPlaces"),
                () -> assertEquals("unit.testmod.coins", coins.unitKeyFor(MOD), "unitKeyFor"));
    }
}
