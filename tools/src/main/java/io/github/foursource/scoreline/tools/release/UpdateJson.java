package io.github.foursource.scoreline.tools.release;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/**
 * Writes a release into the {@code update.json} that NeoForge's update check reads: the {@code homepage}, the {@code <Minecraft version>-latest} promo and the release's changelog under its Minecraft
 * version. Every other entry stays as it was, so one file can hold the state of all Minecraft versions.
 */
public final class UpdateJson {
    /** The start of the message when the current file cannot be read. */
    static final String UNREADABLE = "update.json cannot be read: ";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private UpdateJson() {}

    /**
     * Returns the file with the release added.
     *
     * @param currentJson the current file; empty when there is none yet
     * @param minecraftVersion the Minecraft version the release is for, for example {@code 26.3}
     * @param modVersion the released version, for example {@code 0.3.0}
     * @param changelog the release's changelog text
     * @param homepage the page the mod list links to for an update
     * @return the new file
     * @throws IllegalArgumentException if the current file is not a JSON object; nothing is to be written then, so its history is not lost
     */
    public static String update(String currentJson, String minecraftVersion, String modVersion, String changelog, String homepage) {
        JsonObject root = parse(currentJson);
        root.addProperty("homepage", homepage);
        child(root, "promos").addProperty(minecraftVersion + "-latest", modVersion);
        child(root, minecraftVersion).addProperty(modVersion, changelog);
        return GSON.toJson(root);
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
