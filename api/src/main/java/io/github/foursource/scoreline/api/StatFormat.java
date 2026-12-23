package io.github.foursource.scoreline.api;

import org.jspecify.annotations.Nullable;

/** How a stat's values are written in the list. Immutable: {@link #unit(String)} and {@link #unitKey} return a new format, so one format can be shared by several stats. */
public final class StatFormat {
    /** The basic form. */
    private final Form form;
    /** The digits after the decimal mark; only used with {@link Form#DECIMALS}. */
    private final int decimalPlaces;
    /** The unit's whole translation key, or only the last part of it, see {@link #isUnitWholeKey}; null without a unit. */
    private final @Nullable String unit;
    /** Whether {@link #unit} is a whole key; otherwise the stat's namespace is still to be added. */
    private final boolean isUnitWholeKey;

    /**
     * Creates a format. Mods use the factory methods, so the API can gain settings without breaking them.
     *
     * @param form the basic form
     * @param decimalPlaces the digits after the decimal mark, 0 unless the form is {@link Form#DECIMALS}
     * @param unit the unit's whole translation key or the last part of it, or null without a unit
     * @param isUnitWholeKey whether {@code unit} is a whole key
     */
    private StatFormat(Form form, int decimalPlaces, @Nullable String unit, boolean isUnitWholeKey) {
        this.form = form;
        this.decimalPlaces = decimalPlaces;
        this.unit = unit;
        this.isUnitWholeKey = isUnitWholeKey;
    }

    /**
     * Writes whole numbers. A stat that sets no format uses this one.
     *
     * @return the format
     */
    public static StatFormat number() {
        return new StatFormat(Form.NUMBER, 0, null, false);
    }

    /**
     * Writes numbers with a fixed number of decimal places. The value counts the smallest place: with two places, 1234 is written as {@code 12.34}.
     *
     * @param places the digits after the decimal mark, from 1 to 9
     * @return the format
     * @throws IllegalArgumentException when {@code places} is below 1 or above 9
     */
    public static StatFormat decimals(int places) {
        if (places < 1 || places > 9) {
            throw new IllegalArgumentException("decimal places must be from 1 to 9, was " + places);
        }
        return new StatFormat(Form.DECIMALS, places, null, false);
    }

    /**
     * Writes a duration in the time format the player chose. The value counts game ticks, 20 in a second, as Minecraft's own time stats do.
     *
     * @return the format
     */
    public static StatFormat time() {
        return new StatFormat(Form.TIME, 0, null, false);
    }

    /**
     * Writes a distance in centimeters, meters or kilometers, whichever fits its size. The value counts centimeters, as Minecraft's own distance stats do.
     *
     * @return the format
     */
    public static StatFormat distance() {
        return new StatFormat(Form.DISTANCE, 0, null, false);
    }

    /**
     * Adds a unit, named by the last part of its translation key: {@code coins} stands for {@code unit.<namespace>.coins}, with the namespace of the stat that uses the format. It replaces a unit set
     * earlier.
     * <p>
     * The text holds the number's place, exactly one {@code %s}, as in {@code $%s} or {@code %s coins}; a percent sign is written {@code %%}. Without a usable text, the number stands alone.
     *
     * @param path the last part of the key; {@link StatDefinition.Builder#format(StatFormat)} checks the whole key's length and characters
     * @return a new format with the unit
     * @throws IllegalStateException when this is a time or distance format, which write their own units
     */
    public StatFormat unit(String path) {
        return withUnit(path, false);
    }

    /**
     * Adds a unit, named by its whole translation key, for a key of another pattern than {@link #unit(String)} builds. It replaces a unit set earlier. The text follows the same rules as there.
     *
     * @param key the translation key; {@link StatDefinition.Builder#format(StatFormat)} checks its length and characters
     * @return a new format with the unit
     * @throws IllegalStateException when this is a time or distance format, which write their own units
     */
    public StatFormat unitKey(String key) {
        return withUnit(key, true);
    }

    /**
     * Gives the basic form.
     *
     * @return the form
     */
    public Form form() {
        return form;
    }

    /**
     * Gives the digits after the decimal mark.
     *
     * @return 1 to 9 for {@link Form#DECIMALS}, otherwise 0
     */
    public int decimalPlaces() {
        return decimalPlaces;
    }

    /** The basic forms a value can be written in. */
    public enum Form {
        /** A whole number. */
        NUMBER,
        /** A number with a fixed number of decimal places. */
        DECIMALS,
        /** A duration. */
        TIME,
        /** A distance. */
        DISTANCE,
    }

    /**
     * Gives the unit's whole translation key. Not public, because a format alone does not know its key; others ask {@link StatDefinition#unitKey}.
     *
     * @param namespace the namespace of the stat that uses the format
     * @return the key, or null without a unit
     */
    @Nullable
    String unitKeyFor(String namespace) {
        if (unit == null || isUnitWholeKey) {
            return unit;
        }
        return "unit." + namespace + "." + unit;
    }

    /**
     * Makes a copy of this format with a unit.
     *
     * @param unit the unit's whole translation key or the last part of it
     * @param isWholeKey whether {@code unit} is a whole key
     * @return the new format
     * @throws IllegalStateException when this is a time or distance format
     */
    private StatFormat withUnit(String unit, boolean isWholeKey) {
        if (!(form == Form.NUMBER || form == Form.DECIMALS)) {
            throw new IllegalStateException("The unit '" + unit + "' cannot be set: a " + form + " format writes its own, only NUMBER and DECIMALS take one");
        }
        return new StatFormat(form, decimalPlaces, unit, isWholeKey);
    }
}
