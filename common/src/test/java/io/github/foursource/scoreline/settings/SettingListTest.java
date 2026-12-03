package io.github.foursource.scoreline.settings;

import static io.github.foursource.scoreline.settings.SettingFixtures.B;
import static io.github.foursource.scoreline.settings.SettingFixtures.E;
import static io.github.foursource.scoreline.settings.SettingFixtures.I;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.settings.Setting.BooleanSetting;

public class SettingListTest {
    /**
     * Bug: the list sorted by key or reversed, so the file, the screen and the docs change order
     */
    @Test
    void t408_keepsDefinitionOrder() {
        SettingList.Builder builder = SettingList.builder();

        // Added in neither key order (flag, interval, mode) nor its reverse
        assertSame(E, builder.add(E));
        assertSame(B, builder.add(B));
        assertSame(I, builder.add(I));

        assertEquals(List.of(E, B, I), builder.build().settings());
    }

    /**
     * Bug: a duplicate key silently shadowing a setting
     */
    @Test
    void t409_duplicateKeyThrows() {
        SettingList.Builder builder = SettingList.builder();
        builder.add(B);

        // Another definition with the same key
        assertThrows(IllegalArgumentException.class, () -> builder.add(new BooleanSetting("flag", false, "v0.4")));
    }

    /**
     * Bug: a setting declared below {@code ALL} left out of the file and the screen without a sign
     */
    @Test
    void t410_closedAfterBuild() {
        SettingList.Builder builder = SettingList.builder();
        builder.add(B);
        SettingList list = builder.build();

        assertThrows(IllegalStateException.class, () -> builder.add(I));
        assertThrows(IllegalStateException.class, builder::build);

        assertEquals(List.of(B), list.settings());
    }

    /**
     * Bug: the list changed through its getter, so the store and the screen disagree
     */
    @Test
    void t411_settingsUnmodifiable() {
        SettingList.Builder builder = SettingList.builder();
        builder.add(B);
        SettingList list = builder.build();

        assertThrows(UnsupportedOperationException.class, () -> list.settings().add(I));
    }
}
