package io.github.foursource.scoreline.settings;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/**
 * The definition of one setting: its key in the file, its default, its allowed values, the version it arrived in and its translation keys.
 * <p>
 * One definition feeds the config file, the settings screen and the configuration reference. The values themselves live in a {@link SettingStore}.
 *
 * @param <T> the type of the setting's value
 */
public sealed interface Setting<T> {
    /**
     * The key in the config file.
     *
     * @return the key, in lowerCamelCase
     */
    String key();

    /**
     * The value when neither the config file nor the modpack's defaults file sets one.
     *
     * @return the mod's default
     */
    T defaultValue();

    /**
     * The version the setting arrived in.
     *
     * @return the version, for example {@code "v0.4"}
     */
    String since();

    /**
     * The translation key of the setting's name.
     *
     * @return {@code "scoreline.setting."} and the key
     */
    default String nameKey() {
        return "scoreline.setting." + key();
    }

    /**
     * The translation key of the setting's description.
     *
     * @return the {@link #nameKey()} and {@code ".description"}
     */
    default String descriptionKey() {
        return "scoreline.setting." + key() + ".description";
    }

    /**
     * The value a file entry stands for. Never throws for a bad entry: a value of the wrong type gives the default, one outside the allowed values the nearest allowed one, each with one warning
     * naming the key.
     *
     * @param element the entry's value as Gson read it
     * @param warn receives a warning for each value that was replaced
     * @return an allowed value
     */
    T read(JsonElement element, Consumer<String> warn);

    /**
     * The file entry for a value.
     *
     * @param value an allowed value
     * @return the entry, which {@link #read} turns back into the same value
     */
    JsonElement write(T value);

    /**
     * The allowed value nearest to a value.
     *
     * @param value any value
     * @return an allowed value
     */
    T normalize(T value);

    /**
     * An on/off setting. Only a JSON boolean is read; {@code "true"} as a string is the wrong type.
     * <p>
     * The default is a {@code Boolean}, not a {@code boolean}: a record accessor {@code boolean defaultValue()} could not implement {@link Setting#defaultValue()}.
     *
     * @param key the key in the config file, in lowerCamelCase
     * @param defaultValue the mod's default
     * @param since the version the setting arrived in
     */
    public record BooleanSetting(String key, Boolean defaultValue, String since) implements Setting<Boolean> {
        /**
         * Defines a boolean setting.
         *
         * @param key the key in the config file, in lowerCamelCase
         * @param defaultValue the mod's default
         * @param since the version the setting arrived in
         * @throws NullPointerException if {@code defaultValue} is {@code null}
         */
        public BooleanSetting {
            Objects.requireNonNull(defaultValue);
        }

        /**
         * {@inheritDoc}
         * <p>
         * Takes only a JSON boolean; a string, a number or {@code null} is the wrong type.
         */
        @Override
        public Boolean read(JsonElement element, Consumer<String> warn) {
            // isBoolean, not getAsBoolean alone: Gson's getAsBoolean also turns the string "true" into true
            if (element instanceof JsonPrimitive primitive && primitive.isBoolean()) {
                return primitive.getAsBoolean();
            }
            warn.accept("Error in value '" + element.toString() + "' for key '" + key + "' using default value '" + defaultValue + "' instead!");
            return defaultValue;
        }

        @Override
        public JsonElement write(Boolean value) {
            return new JsonPrimitive(value);
        }

        /**
         * {@inheritDoc}
         * <p>
         * Both values are allowed, so this returns {@code value}.
         */
        @Override
        public Boolean normalize(Boolean value) {
            return value;
        }
    }

    /**
     * A whole number from {@code min} to {@code max} in steps of {@code step}, the shape of a slider. The allowed values are {@code min}, {@code min + step}, … up to {@code max}.
     *
     * @param key the key in the config file, in lowerCamelCase
     * @param defaultValue the mod's default, one of the allowed values
     * @param min the smallest allowed value
     * @param max the largest allowed value
     * @param step the distance between two allowed values; at least 1
     * @param unitKey the translation key of the unit, with one {@code %s} for the value; {@code null} for a value without a unit, such as a count
     * @param since the version the setting arrived in
     */
    public record IntegerSetting(String key, Integer defaultValue, int min, int max, int step, @Nullable String unitKey, String since) implements Setting<Integer> {
        /**
         * Defines a whole-number setting.
         *
         * @param key the key in the config file, in lowerCamelCase
         * @param defaultValue the mod's default, one of the allowed values
         * @param min the smallest allowed value
         * @param max the largest allowed value
         * @param step the distance between two allowed values; at least 1
         * @param unitKey the translation key of the unit, with one {@code %s} for the value; {@code null} for a value without a unit
         * @param since the version the setting arrived in
         * @throws NullPointerException if {@code defaultValue} is {@code null}
         * @throws IllegalArgumentException unless {@code step >= 1}, {@code min <= defaultValue <= max}, and both {@code max - min} and {@code defaultValue - min} are multiples of {@code step}; or if
         * {@code unitKey} is blank, which no language file can hold as a key
         */
        public IntegerSetting {
            Objects.requireNonNull(defaultValue);
            // A step of 0 would divide by zero in normalize, a negative one would never reach max
            if (step < 1) {
                throw new IllegalArgumentException("step has to be >= 1");
            }
            if (min > defaultValue || defaultValue > max) {
                throw new IllegalArgumentException("defaultValue has to be in the range of [min, max]");
            }
            // As long, so a range wider than int cannot overflow; max must itself be a step, or the slider could not reach it
            if (((long) max - min) % step != 0) {
                throw new IllegalArgumentException("max has to be 'min + x * step'");
            }
            // The default must be a value the slider can show
            if (((long) defaultValue - min) % step != 0) {
                throw new IllegalArgumentException("defaultValue has to be 'min + x * step'");
            }
            if (unitKey != null && unitKey.isBlank()) {
                throw new IllegalArgumentException("unitKey has to contain a translation key or 'null'");
            }
        }

        /**
         * {@inheritDoc}
         * <p>
         * Takes a JSON number whose value is whole: {@code 2.0} is 2, a fraction is the wrong type, and a whole number beyond {@code int} clamps to the nearer bound.
         */
        @Override
        public Integer read(JsonElement element, Consumer<String> warn) {
            // isNumber rejects strings such as "7", which Gson's getAsInt would read without a sign, and the unquoted NaN and Infinity, which Gson's lenient reader
            // gives as strings
            if (!(element instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
                wrongType(warn, element.toString());
                return defaultValue;
            }
            // Compared as a BigDecimal and never turned into a BigInteger, so a huge exponent such as 1e999999999 costs nothing
            BigDecimal value;
            try {
                value = new BigDecimal(primitive.getAsString());
            }
            catch (NumberFormatException e) {
                // NaN and Infinity, which a number primitive built in code can hold
                wrongType(warn, element.toString());
                return defaultValue;
            }
            // A fraction: 2.5 is the wrong type, while 2.0 strips to scale 0 and counts as 2
            if (value.stripTrailingZeros().scale() > 0) {
                wrongType(warn, element.toString());
                return defaultValue;
            }
            // Compared before intValueExact, so a whole number beyond int clamps instead of throwing
            if (BigDecimal.valueOf(min).compareTo(value) > 0) {
                warn.accept("Error in value '" + element.toString() + "' for key '" + key + "' is less than min using min value '" + min + "' instead!");
                return min;
            }
            else if (BigDecimal.valueOf(max).compareTo(value) < 0) {
                warn.accept("Error in value '" + element.toString() + "' for key '" + key + "' is more than max using max value '" + max + "' instead!");
                return max;
            }
            else {
                // Within [min, max], so it fits an int
                int valueInt = value.intValueExact();
                int normalized = normalize(valueInt);
                if (normalized != valueInt) {
                    warn.accept("Error in value '" + element.toString() + "' for key '" + key + "' is not a multiple of step using '" + normalized + "' instead!");
                }
                return normalized;
            }
        }

        /**
         * {@inheritDoc}
         * <p>
         * A JSON number without a fraction.
         */
        @Override
        public JsonElement write(Integer value) {
            return new JsonPrimitive(value);
        }

        /** Clamps to {@code [min, max]}, then moves to the nearest step; halfway rounds up. */
        @Override
        public Integer normalize(Integer value) {
            int clamped = Math.clamp(value, min, max);
            // As long, so clamped - min cannot overflow for a range wider than int
            long offset = (long) clamped - min;
            // Half a step added before the division rounds to the nearest step, halfway up; offset is never negative, so the division rounds down
            long steps = (offset + step / 2) / step;
            return (int) (min + steps * step);
        }

        /**
         * Warns that a file value has the wrong type and the default is used.
         *
         * @param warn receives the warning
         * @param input the file value as written in the file
         */
        private void wrongType(Consumer<String> warn, String input) {
            warn.accept("Error in value '" + input + "' for key '" + key + "' using default value '" + defaultValue + "' instead!");
        }
    }

    /**
     * One of the constants of an enum. In the file a constant is its name in lower case ({@code "second_one"}); any other value, including another case or a constant of a newer version, is the wrong
     * type.
     *
     * @param key the key in the config file, in lowerCamelCase
     * @param type the enum's class, for its constants
     * @param defaultValue the mod's default
     * @param since the version the setting arrived in
     * @param <E> the enum
     */
    public record EnumSetting<E extends Enum<E>>(String key, Class<E> type, E defaultValue, String since) implements Setting<E> {
        /**
         * Defines an enum setting.
         *
         * @param key the key in the config file, in lowerCamelCase
         * @param type the enum's class, for its constants
         * @param defaultValue the mod's default
         * @param since the version the setting arrived in
         * @throws NullPointerException if {@code type} or {@code defaultValue} is {@code null}
         */
        public EnumSetting {
            Objects.requireNonNull(type);
            Objects.requireNonNull(defaultValue);
        }

        /**
         * {@inheritDoc}
         * <p>
         * Takes only a JSON string equal to a constant's name in lower case.
         */
        @Override
        public E read(JsonElement element, Consumer<String> warn) {
            if (element instanceof JsonPrimitive primitive && primitive.isString()) {
                String value = primitive.getAsString();

                // Compared exactly instead of Enum.valueOf, which throws for a constant of a newer version and would accept the upper-case name
                for (E constant : type().getEnumConstants()) {
                    if (fileValue(constant).equals(value)) {
                        return constant;
                    }
                }
            }
            warn.accept("Error in value '" + element.toString() + "' for key '" + key + "' is not one of " + allowedValues() + ", using default value '" + defaultValue + "' instead!");
            return defaultValue;
        }

        /**
         * {@inheritDoc}
         * <p>
         * The constant's name in lower case, as a JSON string.
         */
        @Override
        public JsonElement write(E value) {
            return new JsonPrimitive(fileValue(value));
        }

        /**
         * {@inheritDoc}
         * <p>
         * Every constant is allowed, so this returns {@code value}.
         */
        @Override
        public E normalize(E value) {
            return value;
        }

        /**
         * The translation key of one choice.
         *
         * @param value the choice
         * @return the {@link #nameKey()}, a dot and the constant's name in lower case
         */
        public String valueKey(E value) {
            return nameKey() + "." + fileValue(value);
        }

        /**
         * The constant's name in the file.
         * <p>
         * Lower-cased with {@link Locale#ROOT}, so a Turkish system locale does not turn {@code I} into a dotless {@code ı}.
         *
         * @param value the constant
         * @return its name in lower case
         */
        private static String fileValue(Enum<?> value) {
            return value.name().toLowerCase(Locale.ROOT);
        }

        /**
         * The values the file may hold, for a warning.
         *
         * @return each constant's file value in single quotes, separated by commas, in declaration order
         */
        private String allowedValues() {
            return Arrays.stream(type.getEnumConstants()).map(c -> "'" + fileValue(c) + "'").collect(Collectors.joining(", "));
        }
    }
}
