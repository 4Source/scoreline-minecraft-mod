package io.github.foursource.scoreline.settings;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import io.github.foursource.scoreline.net.Protocol;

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
        public static String fileValue(Enum<?> value) {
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

    /**
     * A fixed number of stat IDs, each at most once, such as the stat columns. Each entry is a stat ID or {@code ""} for an empty entry; the entries keep their places, so clearing the second does not
     * move the third. The number of entries is the default's length. In the file it is a JSON array of strings.
     *
     * @param key the key in the config file, in lowerCamelCase
     * @param defaultValue the mod's default, one entry per place; copied
     * @param since the version the setting arrived in
     */
    public record UniqueStatListSetting(String key, List<String> defaultValue, String since) implements Setting<List<String>> {
        /**
         * Defines a stat list setting.
         *
         * @param key the key in the config file, in lowerCamelCase
         * @param defaultValue the mod's default, one entry per place; copied
         * @param since the version the setting arrived in
         * @throws IllegalArgumentException if the default holds an ID that is not valid by {@link #isValidStatId} or names one ID twice
         */
        public UniqueStatListSetting {
            Set<String> unique = new HashSet<>();
            for (String entry : defaultValue) {
                if (entry.isEmpty()) {
                    continue;
                }
                if (!isValidStatId(entry)) {
                    throw new IllegalArgumentException("default of '" + key + "' holds an invalid stat ID: '" + entry + "'");
                }
                if (!unique.add(entry)) {
                    throw new IllegalArgumentException("default of '" + key + "' holds '" + entry + "' twice");
                }
            }
            defaultValue = List.copyOf(defaultValue);
        }

        /**
         * The number of entries every value has.
         *
         * @return the default's length
         */
        public int maxEntries() {
            return defaultValue().size();
        }

        /**
         * {@inheritDoc}
         * <p>
         * Takes a JSON array of strings. An entry that is no string, or not valid by {@link #isValidStatId}, becomes {@code ""}, and so does an ID an earlier entry already has; each with a warning
         * naming the entry, counted from 0 ({@code entry 1} is the second). A shorter array is filled with {@code ""}, with one warning naming how many were added; a longer one is cut to
         * {@link #maxEntries}, with a warning. A value that is no array gives the default.
         */
        @Override
        public List<String> read(JsonElement element, Consumer<String> warn) {
            if (element instanceof JsonArray array) {
                List<String> statIds = new ArrayList<>(maxEntries());
                int i = 0;
                for (; i < array.size(); i++) {
                    if (i >= maxEntries()) {
                        warn.accept("Error too many values for key '" + key + "' has " + i + " entries, keeping the first " + maxEntries() + "!");
                        break;
                    }
                    if (array.get(i) instanceof JsonPrimitive primitive && primitive.isString()) {
                        String value = primitive.getAsString();
                        if (value.isEmpty()) {
                            statIds.add(value);
                        }
                        else if (isValidStatId(value)) {
                            int first = statIds.indexOf(value);
                            if (first == -1) {
                                statIds.add(value);
                            }
                            else {
                                warn.accept("Error duplicate value '" + value + "' for key '" + key + "' entry " + i + " repeats entry " + first + ". Using None ('\"\"') value instead!");
                                statIds.add("");
                            }
                        }
                        else {
                            warn.accept("Error in value '" + value + "' for key '" + key + "' entry " + i + " is no valid stat id or \"\" using None ('\"\"') value instead!");
                            statIds.add("");
                        }
                    }
                    else {
                        warn.accept("Error in value '" + array.get(i).toString() + "' for key '" + key + "' entry " + i + " is no valid stat id or \"\" using None ('\"\"') value instead!");
                        statIds.add("");
                    }
                }
                if (i < maxEntries()) {
                    warn.accept("Error filling missing values for key '" + key + "' adding " + (maxEntries() - i) + " missing None ('\"\"') entries!");
                    for (; i < maxEntries(); i++) {
                        statIds.add("");
                    }
                }
                return statIds;
            }
            warn.accept("Error in value '" + element.toString() + "' for key '" + key + "' expected JSON Array but is not. using default value '" + defaultValue + "' instead!");
            return defaultValue;
        }

        /**
         * {@inheritDoc}
         * <p>
         * A JSON array of the IDs, in order, {@code ""} for an empty entry.
         */
        @Override
        public JsonElement write(List<String> value) {
            JsonArray array = new JsonArray(maxEntries());
            for (int i = 0; i < maxEntries(); i++) {
                array.add(new JsonPrimitive(value.get(i)));
            }
            return array;
        }

        /**
         * {@inheritDoc}
         * <p>
         * The rules of {@link #read} without warnings: an invalid ID and a repeated one become {@code ""}, and the list is filled with {@code ""} or cut to {@link #maxEntries}.
         */
        @Override
        public List<String> normalize(List<String> value) {
            Set<String> unique = new HashSet<>();
            List<String> normalized = new ArrayList<>(maxEntries());
            for (int i = 0; i < maxEntries(); i++) {
                if (value.size() <= i) {
                    normalized.add("");
                    continue;
                }
                String entry = value.get(i);
                if (entry.isEmpty() || (isValidStatId(entry) && unique.add(entry))) {
                    normalized.add(entry);
                }
                else {
                    normalized.add("");
                }
            }
            return normalized;
        }

        /**
         * Puts a stat ID into one entry. If another entry already has the ID, that one gets this entry's previous value, so the two swap and no ID is there twice.
         *
         * @param value an allowed value, which stays as it is
         * @param index the entry to change, from 0
         * @param statId the stat ID, or {@code ""} to empty the entry
         * @return the new value; equal to {@code value} when the entry already has the ID
         */
        public List<String> pick(List<String> value, int index, String statId) {
            List<String> newValue = new ArrayList<>(value);
            int j = value.indexOf(statId);
            // Any number of entries may be empty, so emptying one never swaps
            if (!statId.isEmpty() && j != -1) {
                newValue.set(j, value.get(index));
            }
            newValue.set(index, statId);
            return newValue;
        }

        /**
         * Whether an ID has the form of a Minecraft stat's ID, {@code <type>:<namespace>.<path>}, and fits a request. The type is {@code <namespace>.<path>} too, or a namespace alone. Each part has
         * Minecraft's resource location characters, a path also {@code /}. Another mod's stat about an item, block or mob has the same form.
         * <p>
         * Does not check that the stat exists. Only an ID of this form may reach {@code ObjectiveCriteria.byName}, which throws for other characters. A client can send the server any number of
         * unknown IDs, so this allocates nothing, unlike a regular expression.
         *
         * @param id the ID to check
         * @return whether it matches the form and has at most {@link Protocol#MAX_STAT_ID_LENGTH} characters
         */
        public static boolean isMinecraftStatId(String id) {
            if (id.length() > Protocol.MAX_STAT_ID_LENGTH) {
                return false;
            }
            int colon = id.indexOf(':');
            // The type as a namespace alone comes first: that may hold dots, but no slash, which only a path may have
            return colon >= 1 && (hasOnlyIdCharacters(id, 0, colon, false) || isNamespaceAndPath(id, 0, colon)) && isNamespaceAndPath(id, colon + 1, id.length());
        }

        /**
         * Whether an ID has the form of a stat ID and fits a request: that of {@link #isMinecraftStatId}, or {@code <namespace>:<path>}, which a general stat of another mod has.
         * <p>
         * Does not check that the stat exists: the registries of mods differ between games. A Minecraft stat's ID without its second namespace, such as {@code minecraft.mined:diamond_ore}, therefore
         * passes as the ID of a general stat that nobody defined.
         *
         * @param id the ID to check
         * @return whether it matches the form and has at most {@link Protocol#MAX_STAT_ID_LENGTH} characters
         */
        public static boolean isValidStatId(String id) {
            if (id.length() > Protocol.MAX_STAT_ID_LENGTH) {
                return false;
            }
            int colon = id.indexOf(':');
            return isMinecraftStatId(id) || (colon >= 1 && colon < id.length() - 1 && hasOnlyIdCharacters(id, 0, colon, false) && hasOnlyIdCharacters(id, colon + 1, id.length(), true));
        }

        /**
         * Checks one part of an ID for characters a resource location does not allow.
         *
         * @param id the ID
         * @param start the part's first character
         * @param end the character after the part's last one
         * @param allowsSlash whether the part may hold {@code /}
         * @return whether every character of the part is allowed; true for an empty part
         */
        private static boolean hasOnlyIdCharacters(String id, int start, int end, boolean allowsSlash) {
            for (int i = start; i < end; i++) {
                char c = id.charAt(i);
                boolean isAllowed = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '.' || c == '-' || (allowsSlash && c == '/');
                if (!isAllowed) {
                    return false;
                }
            }
            return true;
        }

        /**
         * Checks whether one part of an ID is a namespace, a dot and a path, neither of them empty.
         * <p>
         * In an ID without any dot, the type passes here by mistake, but the part after the colon never does, so {@link #isMinecraftStatId} still refuses the ID.
         *
         * @param id the ID
         * @param start the part's first character
         * @param end the character after the part's last one
         * @return whether the part has this form
         */
        private static boolean isNamespaceAndPath(String id, int start, int end) {
            // The namespace has at least one character, and may hold dots itself; the first dot that can end it leaves the most to the path, which allows more characters
            int dot = id.indexOf('.', start + 1);
            // A dot behind the part fails the first check. Without any dot, at -1, the last check covers the ID from its start: for the part after the colon it fails at the colon
            return dot < end - 1 && hasOnlyIdCharacters(id, start, dot, false) && hasOnlyIdCharacters(id, dot + 1, end, true);
        }
    }
}
