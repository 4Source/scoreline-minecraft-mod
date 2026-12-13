package io.github.foursource.scoreline.tools.release;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/**
 * Writes a release into the {@code update.json} that NeoForge's update check reads: the {@code homepage}, the {@code <Minecraft version>-latest} promo and the release's changelog under its Minecraft
 * version. NeoForge's update screen shows the changelog as it is, so it is written as plain text, not as the Markdown of the release's notes. Every other entry stays as it was, so one file can hold
 * the state of all Minecraft versions.
 */
public final class UpdateJson {
    /** The start of the message when the current file cannot be read. */
    static final String UNREADABLE = "update.json cannot be read: ";

    /** The start of the heading that names the version, as {@code cliff.toml} writes it. */
    private static final String VERSION_HEADING = "## ";
    /** The start of the heading of a section, such as Features. */
    private static final String SECTION_HEADING = "### ";
    /** A Markdown link; its first group is the text. */
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]*)]\\([^)]*\\)");

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private UpdateJson() {}

    /**
     * Returns the file with the release added.
     *
     * @param currentJson the current file; empty when there is none yet
     * @param minecraftVersion the Minecraft version the release is for, for example {@code 26.3}
     * @param modVersion the released version, for example {@code 0.3.0}
     * @param changelog the release's changelog in Markdown, with line ends of any kind
     * @param homepage the page the mod list links to for an update
     * @return the new file
     * @throws IllegalArgumentException if the current file is not a JSON object; nothing is to be written then, so its history is not lost
     */
    public static String update(String currentJson, String minecraftVersion, String modVersion, String changelog, String homepage) {
        JsonObject root = parse(currentJson);
        root.addProperty("homepage", homepage);
        child(root, "promos").addProperty(minecraftVersion + "-latest", modVersion);
        child(root, minecraftVersion).addProperty(modVersion, plainText(changelog));
        return GSON.toJson(root);
    }

    /**
     * Turns a changelog into the text the update screen shows: no version heading, as the screen names the version, section headings ending in a colon with an empty line between sections, and no
     * Markdown marks.
     *
     * @param markdown the changelog, as git-cliff writes it or GitHub hands it over, which has Windows line ends
     * @return the text, its lines separated by {@code \n}
     */
    private static String plainText(String markdown) {
        List<String> lines = new ArrayList<>();
        markdown.lines().filter(line -> !line.isBlank() && !line.startsWith(VERSION_HEADING)).forEach(line -> {
            if (!line.startsWith(SECTION_HEADING)) {
                lines.add(withoutMarks(line));
                return;
            }
            if (!lines.isEmpty()) {
                lines.add("");
            }
            lines.add(line.substring(SECTION_HEADING.length()) + ":");
        });
        return String.join("\n", lines);
    }

    /**
     * Removes the Markdown marks the changelog uses: bold, code and links.
     *
     * @param line one line of the changelog
     * @return the line with each link as its text
     */
    private static String withoutMarks(String line) {
        return LINK.matcher(line.replace("**", "").replace("`", "")).replaceAll("$1");
    }

    private static JsonObject parse(String json) {
        if (json.isBlank()) {
            return new JsonObject();
        }
        try {
            return JsonParser.parseString(json).getAsJsonObject();
        }
        catch (JsonParseException | IllegalStateException e) {
            throw new IllegalArgumentException(UNREADABLE + e.getMessage(), e);
        }
    }

    /**
     * Returns the object under a key, adding an empty one if the key is missing.
     */
    private static JsonObject child(JsonObject parent, String key) {
        if (!parent.has(key)) {
            parent.add(key, new JsonObject());
        }
        return parent.getAsJsonObject(key);
    }
}
