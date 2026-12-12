package io.github.foursource.scoreline.client.ui.text;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.CountFormat;
import io.github.foursource.scoreline.client.DistanceFormat;
import io.github.foursource.scoreline.client.TimeFormat;

public class StatFormattersTest {
    @TempDir
    Path dir;

    /**
     * Bug: a count column formatted as time, a distance or tenths column formatted as a count, or the time format read once when StatFormatters was built, so a change in the screen never shows
     */
    @Test
    void t399_formatterPerKindFollowsTheSetting() {
        ClientSettings settings = ClientSettings.load(dir, dir.resolve("defaultconfigs"), warning -> {
            throw new AssertionError("unexpected settings warning: " + warning);
        });
        StatFormatters formatters = new StatFormatters(settings);

        assertSame(CountFormat.GROUPED, formatters.formatterFor(StatValueKind.COUNT));
        assertSame(TimeFormat.LABELED, formatters.formatterFor(StatValueKind.TIME));
        assertSame(DistanceFormat.METRIC, formatters.formatterFor(StatValueKind.DISTANCE));
        assertSame(CountFormat.TENTHS, formatters.formatterFor(StatValueKind.TENTHS));
        // Changed after construction, as the screen does
        for (TimeFormat timeFormat : new TimeFormat[] { TimeFormat.DECIMAL, TimeFormat.DIGITAL }) {
            settings.set(ClientSettings.TIME_FORMAT, timeFormat);
            assertSame(timeFormat, formatters.formatterFor(StatValueKind.TIME), "after set(" + timeFormat + ")");
        }
    }
}
