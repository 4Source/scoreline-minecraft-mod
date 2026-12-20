package io.github.foursource.scoreline.client.ui.text;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.CountFormat;
import io.github.foursource.scoreline.client.DecimalsFormat;
import io.github.foursource.scoreline.client.DistanceFormat;
import io.github.foursource.scoreline.client.TimeFormat;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;

public class StatFormattersTest {
    @TempDir
    Path dir;

    private ClientSettings settings;
    private StatFormatters formatters;

    /** Default settings, and units in the language of the server, as for a player without the mod. */
    @BeforeEach
    void setUp() {
        settings = ClientSettings.load(dir, dir.resolve("defaultconfigs"), warning -> {
            throw new AssertionError("unexpected settings warning: " + warning);
        });
        formatters = new StatFormatters(settings, StatText::fallback);
    }

    /**
     * Makes a unit of its own on every call, as each hello brings new objects.
     *
     * @param name the last part of the key
     * @param text the unit's text
     * @return the unit
     */
    private static StatText unit(String name, String text) {
        return new StatText("examplemod.unit." + name, text);
    }

    /**
     * Bug: a column written in another form, such as a count as a time; the decimal places or the unit lost
     */
    @Test
    void t709_eachFormHasItsFormatter() {
        assertAll(() -> assertSame(CountFormat.GROUPED, formatters.formatterFor(ValueFormat.of(Form.NUMBER)), "NUMBER"),
                () -> assertSame(TimeFormat.LABELED, formatters.formatterFor(ValueFormat.of(Form.TIME)), "TIME"),
                () -> assertSame(DistanceFormat.METRIC, formatters.formatterFor(ValueFormat.of(Form.DISTANCE)), "DISTANCE"),
                () -> assertEquals(new DecimalsFormat(2), formatters.formatterFor(new ValueFormat(Form.DECIMALS, 2, null)), "DECIMALS"),
                () -> assertEquals("1,250 coins", formatters.formatterFor(new ValueFormat(Form.NUMBER, 0, unit("coins", "%s coins"))).format(1250), "NUMBER with a unit"),
                () -> assertEquals("12.50 coins", formatters.formatterFor(new ValueFormat(Form.DECIMALS, 2, unit("coins", "%s coins"))).format(1250), "DECIMALS with a unit"));
    }

    /**
     * Bug: every cell's text made again in every frame, because the formatter is another object each time
     */
    @Test
    void t709_equalFormatsGiveTheSameObject() {
        assertAll(() -> assertSame(formatters.formatterFor(new ValueFormat(Form.DECIMALS, 2, null)), formatters.formatterFor(new ValueFormat(Form.DECIMALS, 2, null)), "DECIMALS"),
                () -> assertSame(formatters.formatterFor(new ValueFormat(Form.NUMBER, 0, unit("coins", "%s coins"))),
                        formatters.formatterFor(new ValueFormat(Form.NUMBER, 0, unit("coins", "%s coins"))), "NUMBER with a unit"),
                () -> assertSame(formatters.formatterFor(new ValueFormat(Form.DECIMALS, 2, unit("coins", "%s coins"))),
                        formatters.formatterFor(new ValueFormat(Form.DECIMALS, 2, unit("coins", "%s coins"))), "DECIMALS with a unit"));
    }

    /**
     * Bug: two currencies mixed up, because the objects are kept by form and places only
     */
    @Test
    void t709_anotherUnitGivesAnotherObject() {
        ValueFormat coins = new ValueFormat(Form.DECIMALS, 2, unit("coins", "%s coins"));
        ValueFormat gems = new ValueFormat(Form.DECIMALS, 2, unit("gems", "%s gems"));

        assertNotSame(formatters.formatterFor(coins), formatters.formatterFor(gems));
        assertEquals("12.50 gems", formatters.formatterFor(gems).format(1250));
    }

    /**
     * Bug: the time format read once when StatFormatters was built or first asked, so a change in the screen never shows
     */
    @Test
    void t709_timeFollowsTheSetting() {
        ValueFormat time = ValueFormat.of(Form.TIME);
        assertSame(TimeFormat.LABELED, formatters.formatterFor(time), "the default");

        for (TimeFormat timeFormat : new TimeFormat[] { TimeFormat.DECIMAL, TimeFormat.DIGITAL }) {
            settings.set(ClientSettings.TIME_FORMAT, timeFormat);
            assertSame(timeFormat, formatters.formatterFor(time), "after set(" + timeFormat + ")");
        }
    }

    /**
     * Bug: a modified server's unit written after a time's own units
     */
    @Test
    void t709_timeAndDistanceIgnoreAUnit() {
        StatText unit = unit("coins", "%s coins");

        assertAll(() -> assertSame(TimeFormat.LABELED, formatters.formatterFor(new ValueFormat(Form.TIME, 0, unit)), "TIME"),
                () -> assertSame(DistanceFormat.METRIC, formatters.formatterFor(new ValueFormat(Form.DISTANCE, 0, unit)), "DISTANCE"));
    }
}
