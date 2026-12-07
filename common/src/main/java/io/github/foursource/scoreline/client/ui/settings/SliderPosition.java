package io.github.foursource.scoreline.client.ui.settings;

import io.github.foursource.scoreline.settings.Setting.IntegerSetting;

/**
 * The mapping between a whole-number setting and a slider's position, from 0 at {@code min} to 1 at {@code max}.
 * <p>
 * A setting's range may be wider than {@code int} ({@code min} -2³¹, {@code max} 2³¹ - 1), so sums are computed in {@code long} or {@code double} and clamped to the range before they become an
 * {@code int}; an {@code int} sum would wrap around to the other end.
 */
public final class SliderPosition {
    /** Static methods only. */
    private SliderPosition() {}

    /**
     * The slider position of a value.
     *
     * @param setting the setting, for its range
     * @param value a value in the range
     * @return {@code (value - min) / (max - min)}: 0 at {@code min}, 1 at {@code max}
     */
    public static double fractionOf(IntegerSetting setting, int value) {
        int min = setting.min();
        return ((double) value - min) / ((double) setting.max() - min);
    }

    /**
     * The value at a slider position.
     *
     * @param setting the setting, for its range and steps
     * @param fraction the position; below 0 or above 1 counts as the nearer end
     * @return the allowed value nearest to {@code min + fraction × (max − min)}
     */
    public static int valueAt(IntegerSetting setting, double fraction) {
        int min = setting.min();
        int max = setting.max();
        long target = min + Math.round(fraction * ((long) max - min));
        return setting.normalize(Math.clamp(target, min, max));
    }

    /**
     * The position of the step nearest to a position, so a dragged handle rests on the value its text shows.
     *
     * @param setting the setting, for its range and steps
     * @param fraction the dragged position
     * @return the position of {@link #valueAt}
     */
    public static double snapped(IntegerSetting setting, double fraction) {
        return fractionOf(setting, valueAt(setting, fraction));
    }

    /**
     * The value some steps away, for the arrow keys.
     *
     * @param setting the setting, for its range and steps
     * @param value the current value
     * @param steps how many steps to move; negative moves down
     * @return the allowed value nearest to {@code value + steps × step}; at either end it stays there
     */
    public static int stepped(IntegerSetting setting, int value, int steps) {
        long target = value + (long) steps * setting.step();
        return setting.normalize(Math.clamp(target, setting.min(), setting.max()));
    }
}
