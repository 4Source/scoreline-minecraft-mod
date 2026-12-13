package io.github.foursource.scoreline.tools.release;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class UpdateJsonTest {
    private static final String HOMEPAGE = "https://4source.github.io/scoreline-minecraft-mod/latest/changelog/";

    private static JsonObject update(String current, String minecraft, String mod, String changelog) {
        return JsonParser.parseString(UpdateJson.update(current, minecraft, mod, changelog, HOMEPAGE)).getAsJsonObject();
    }

    /**
     * Bug: a new file gets the wrong key names, so NeoForge finds no version
     */
    @Test
    void t271_startsANewFile() {
        JsonObject json = update("", "26.3", "0.3.0", "First alpha");

        assertEquals(HOMEPAGE, json.get("homepage").getAsString());
        assertEquals("0.3.0", json.getAsJsonObject("promos").get("26.3-latest").getAsString());
        assertEquals("First alpha", json.getAsJsonObject("26.3").get("0.3.0").getAsString());
        assertEquals(3, json.size());
    }

    /**
     * Bug: the entries of other Minecraft versions are overwritten
     */
    @Test
    void t272_keepsOtherMinecraftVersions() {
        String current = """
                {"homepage": "old", "promos": {"26.2-latest": "0.2.5"}, "26.2": {"0.2.5": "Fix"}}
                """;
        JsonObject json = update(current, "26.3", "0.3.0", "First alpha");

        assertEquals("0.2.5", json.getAsJsonObject("promos").get("26.2-latest").getAsString());
        assertEquals("Fix", json.getAsJsonObject("26.2").get("0.2.5").getAsString());
        assertEquals("0.3.0", json.getAsJsonObject("promos").get("26.3-latest").getAsString());
        assertEquals(HOMEPAGE, json.get("homepage").getAsString());
    }

    /**
     * Bug: the changelog of earlier versions is dropped, or latest stays at the old version
     */
    @Test
    void t273_addsToTheMinecraftVersion() {
        String current = UpdateJson.update("", "26.3", "0.3.0", "First alpha", HOMEPAGE);
        JsonObject json = update(current, "26.3", "0.3.1", "Fixes");

        assertEquals("First alpha", json.getAsJsonObject("26.3").get("0.3.0").getAsString());
        assertEquals("Fixes", json.getAsJsonObject("26.3").get("0.3.1").getAsString());
        assertEquals("0.3.1", json.getAsJsonObject("promos").get("26.3-latest").getAsString());
    }

    /**
     * Bug: promos of other kinds are lost
     */
    @Test
    void t274_keepsOtherPromos() {
        String current = """
                {"promos": {"26.3-recommended": "0.3.0"}}
                """;
        JsonObject json = update(current, "26.3", "0.3.1", "Fixes");

        assertEquals("0.3.0", json.getAsJsonObject("promos").get("26.3-recommended").getAsString());
        assertEquals("0.3.1", json.getAsJsonObject("promos").get("26.3-latest").getAsString());
    }

    /**
     * Bug: a broken file is replaced by a fresh one, losing all history
     */
    @Test
    void t275_malformedInputIsAnError() {
        IllegalArgumentException unterminated = assertThrows(IllegalArgumentException.class, () -> UpdateJson.update("{\"promos\": {", "26.3", "0.3.0", "First alpha", HOMEPAGE));
        assertTrue(unterminated.getMessage().startsWith(UpdateJson.UNREADABLE), unterminated.getMessage());

        IllegalArgumentException notAnObject = assertThrows(IllegalArgumentException.class, () -> UpdateJson.update("[]", "26.3", "0.3.0", "First alpha", HOMEPAGE));
        assertTrue(notAnObject.getMessage().startsWith(UpdateJson.UNREADABLE), notAnObject.getMessage());
    }

    /**
     * Bug: a re-run release adds a duplicate key or fails
     */
    @Test
    void t276_sameVersionTwiceReplacesItsChangelog() {
        String current = UpdateJson.update("", "26.3", "0.3.0", "Draft notes", HOMEPAGE);
        JsonObject json = update(current, "26.3", "0.3.0", "First alpha");

        assertEquals(1, json.getAsJsonObject("26.3").size());
        assertEquals("First alpha", json.getAsJsonObject("26.3").get("0.3.0").getAsString());
    }

    /**
     * Bug: the update screen, which shows the text as it is, draws a box for each Windows line end and Markdown's marks, or names the version twice
     */
    @Test
    void t543_writesTheChangelogAsPlainText() {
        String markdown = "## 0.4.0 - 2026-12-06\r\n\r\n### Features\r\n\r\n- **settings:** Add `SettingStore`\r\n- **docs:** See [the page](https://example.org)\r\n\r\n\r\n### Fixes\r\n\r\n- **docs:** Fix it\r\n";
        JsonObject json = update("", "26.3", "0.4.0", markdown);

        assertEquals("Features:\n- settings: Add SettingStore\n- docs: See the page\n\nFixes:\n- docs: Fix it", json.getAsJsonObject("26.3").get("0.4.0").getAsString());
    }
}
