package io.github.foursource.scoreline.tools.docs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.github.foursource.scoreline.settings.Setting;
import io.github.foursource.scoreline.settings.Setting.BooleanSetting;
import io.github.foursource.scoreline.settings.Setting.EnumSetting;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;
import io.github.foursource.scoreline.settings.Setting.UniqueStatListSetting;
import io.github.foursource.scoreline.settings.SettingList;

/**
 * Fills the generated blocks of a configuration page with each setting's facts: its name in the settings screen, key, default, allowed values and the version it arrived in. Everything outside the
 * blocks is written by hand and kept as it is. Plain Java.
 */
public final class ConfigurationReference {
    /** Every line starting with this opens a block, so a typo in the rest of the line is reported instead of read as prose. */
    private static final String OPENING_START = "<!-- generated";

    /** A well-formed opening line; the group is the setting's key. */
    private static final Pattern OPENING = Pattern.compile("<!-- generated (\\S+) -->");

    private static final String CLOSING = "<!-- /generated -->";

    private ConfigurationReference() {}

    /**
     * A block's content: a blank line, a table with one row, a blank line. The blank lines keep the table apart from the marker lines, which MkDocs would otherwise read as part of the table.
     *
     * @param setting the setting to describe
     * @param translate gives the text of a translation key, or {@code null} if there is none
     * @return the content, ending with a line break
     * @throws IllegalArgumentException if {@code translate} has no text for one of the keys the facts use
     */
    public static String renderFacts(Setting<?> setting, Function<String, String> translate) {
        String defaultValue;
        String allowedValues;
        switch (setting) {
        case BooleanSetting _ -> {
            defaultValue = "`" + setting.defaultValue() + "`";
            allowedValues = "`true`, `false`";
        }
        case IntegerSetting integer -> {
            IntFunction<String> withUnit = unitFormat(integer, translate);
            defaultValue = withUnit.apply(integer.defaultValue());
            allowedValues = withUnit.apply(integer.min()) + " to " + withUnit.apply(integer.max());
            if (integer.step() > 1) {
                allowedValues += ", in steps of " + withUnit.apply(integer.step());
            }
        }
        case EnumSetting<?> choices -> {
            defaultValue = defaultChoice(choices, translate);
            allowedValues = allowedChoices(choices, translate);
        }
        case UniqueStatListSetting stats -> {
            // As the file writes it, so the reader can copy it
            defaultValue = "`" + stats.write(stats.defaultValue()) + "`";
            // The example is the default's first stat, so it is always a valid ID
            String example = stats.defaultValue().stream().filter(id -> !id.isEmpty()).findFirst().map(id -> " such as `" + id + "`").orElse("");
            allowedValues = "a list of " + stats.maxEntries() + " stat IDs" + example + ", each at most once; an empty ID leaves its column empty";
        }
        }
        return "\n| Name | Key | Default | Allowed values | Since |\n| --- | --- | --- | --- | --- |\n| " + text(translate, setting.nameKey()) + " | `" + setting.key() + "` | " + defaultValue + " | "
                + allowedValues + " | " + setting.since() + " |\n\n";
    }

    /**
     * The page with the content of every block replaced by {@link #renderFacts} of its setting.
     *
     * @param page the page's Markdown, with LF line endings
     * @param settings the settings of the file the page describes, in definition order
     * @param translate gives the text of a translation key, or {@code null} if there is none
     * @return the updated page; equal to {@code page} when it was up to date
     * @throws IllegalArgumentException listing every problem of the page: a setting without a block, a block for no setting of {@code settings}, a second block for a setting, an opening line inside a
     * block, a block not closed, a closing line without an opening one, blocks out of definition order, a missing text, a block whose nearest heading above lacks the id {@code { #<key> }} the
     * settings screen links to
     */
    public static String update(String page, SettingList settings, Function<String, String> translate) {
        Map<String, Setting<?>> byKey = new HashMap<>();
        settings.settings().forEach(setting -> byKey.put(setting.key(), setting));

        String[] lines = page.split("\n", -1);
        StringBuilder out = new StringBuilder(page.length());
        List<String> problems = new ArrayList<>();
        // The line of each block's opening line, and the keys in the page's order
        Map<String, Integer> lineByKey = new HashMap<>();
        List<String> pageOrder = new ArrayList<>();
        // The line of the open block's opening line; 0 while no block is open
        int openLine = 0;
        // The nearest heading above, which the settings screen links to by the setting's key; null before the first
        String heading = null;
        // Inside a fenced code block, where a line starting with # is a comment, such as one of the settings file, not a heading
        boolean isInFence = false;

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int number = i + 1;
            boolean isOpening = line.startsWith(OPENING_START);
            boolean isClosing = line.equals(CLOSING);
            if (openLine > 0 && !isOpening && !isClosing) {
                // The block's old content, replaced by the facts written after its opening line
                continue;
            }
            String facts = "";
            if (line.startsWith("```") || line.startsWith("~~~")) {
                isInFence = !isInFence;
            }
            else if (!isInFence && line.startsWith("#")) {
                heading = line;
            }
            if (isOpening) {
                if (openLine > 0) {
                    problems.add("line " + number + ": a block opens inside the block of line " + openLine);
                }
                else {
                    openLine = number;
                    Matcher matcher = OPENING.matcher(line);
                    if (!matcher.matches()) {
                        problems.add("line " + number + ": a malformed opening line, expected <!-- generated <key> -->: " + line);
                    }
                    else {
                        String key = matcher.group(1);
                        if (!byKey.containsKey(key)) {
                            problems.add("line " + number + ": `" + key + "` is no setting of this file");
                        }
                        else if (lineByKey.containsKey(key)) {
                            problems.add("line " + number + ": a second block for `" + key + "`, the first is on line " + lineByKey.get(key));
                        }
                        else {
                            lineByKey.put(key, number);
                            pageOrder.add(key);
                            String id = "{ #" + key + " }";
                            if (heading == null || !heading.endsWith(id)) {
                                problems.add("line " + number + ": the heading above the block of `" + key + "` lacks " + id + ", which the settings screen links to");
                            }
                            try {
                                facts = renderFacts(byKey.get(key), translate);
                            }
                            catch (IllegalArgumentException e) {
                                problems.add("line " + number + ": " + e.getMessage());
                            }
                        }
                    }
                }
            }
            else if (isClosing) {
                if (openLine > 0) {
                    openLine = 0;
                }
                else {
                    problems.add("line " + number + ": a closing line without an opening one");
                }
            }
            out.append(line);
            if (i < lines.length - 1) {
                out.append('\n');
            }
            out.append(facts);
        }

        if (openLine > 0) {
            problems.add("line " + openLine + ": the block is not closed");
        }
        List<String> definitionOrder = settings.settings().stream().map(Setting::key).toList();
        for (String key : definitionOrder) {
            if (!lineByKey.containsKey(key)) {
                problems.add("`" + key + "` has no block");
            }
        }
        List<String> expectedOrder = definitionOrder.stream().filter(lineByKey::containsKey).toList();
        for (int j = 0; j < pageOrder.size(); j++) {
            String key = pageOrder.get(j);
            if (!key.equals(expectedOrder.get(j))) {
                problems.add("line " + lineByKey.get(key) + ": `" + key + "` is out of order; the blocks follow the settings' order: " + String.join(", ", expectedOrder));
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join("\n", problems));
        }
        return out.toString();
    }

    /** Writes a value with the setting's unit, or as the bare number for a setting without one. */
    private static IntFunction<String> unitFormat(IntegerSetting setting, Function<String, String> translate) {
        if (setting.unitKey() == null) {
            return Integer::toString;
        }
        String unit = text(translate, setting.unitKey());
        return value -> String.format(Locale.ROOT, unit, value);
    }

    /** The text of a key, with {@code |} escaped so it cannot end the table cell; a missing one throws, so it never reaches the page as "null". */
    private static String text(Function<String, String> translate, String key) {
        String text = translate.apply(key);
        if (text == null) {
            throw new IllegalArgumentException("no text for " + key);
        }
        return text.replace("|", "\\|");
    }

    /** One choice as the page shows it: {@code `file_value` (Translated name)}. */
    private static <E extends Enum<E>> String choice(EnumSetting<E> setting, E value, Function<String, String> translate) {
        return "`" + EnumSetting.fileValue(value) + "` (" + text(translate, setting.valueKey(value)) + ")";
    }

    /** Every choice, in declaration order. */
    private static <E extends Enum<E>> String allowedChoices(EnumSetting<E> setting, Function<String, String> translate) {
        return Arrays.stream(setting.type().getEnumConstants()).map(value -> choice(setting, value, translate)).collect(Collectors.joining(", "));
    }

    private static <E extends Enum<E>> String defaultChoice(EnumSetting<E> setting, Function<String, String> translate) {
        return choice(setting, setting.defaultValue(), translate);
    }
}
