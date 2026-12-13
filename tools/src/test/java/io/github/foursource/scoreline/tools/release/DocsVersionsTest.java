package io.github.foursource.scoreline.tools.release;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.foursource.scoreline.client.ui.settings.DocsLinks;

public class DocsVersionsTest {
    private static final List<String> SET_DEFAULT = List.of("set-default", "latest");

    /** {@code mike list --json}'s entry for a version. */
    private static String titledEntry(String version, String title, String... aliases) {
        StringBuilder json = new StringBuilder("{\"version\": \"" + version + "\", \"title\": \"" + title + "\", \"aliases\": [");
        for (int i = 0; i < aliases.length; i++) {
            json.append(i == 0 ? "" : ", ").append('"').append(aliases[i]).append('"');
        }
        return json.append("]}").toString();
    }

    private static String entry(String version, String... aliases) {
        return titledEntry(version, version, aliases);
    }

    private static String versions(String... entries) {
        return "[" + String.join(", ", entries) + "]";
    }

    private static final String DEV = entry("dev");

    private static List<String> deploy(String minor) {
        return List.of("deploy", "--update-aliases", minor, "latest");
    }

    private static List<String> delete(String version) {
        return List.of("delete", version);
    }

    /**
     * Bug: the first deploy treated as a merge with nothing, or dev deleted
     */
    @Test
    void t434_firstDeployPublishesTheMinorAsLatest() {
        List<List<String>> expected = List.of(deploy("0.4"), SET_DEFAULT);

        assertEquals(expected, DocsVersions.deployCommands("[]", "0.4.0", true));
        assertEquals(expected, DocsVersions.deployCommands("[]", "0.4.0", false));
        assertEquals(expected, DocsVersions.deployCommands(versions(DEV), "0.4.0", true));
        assertEquals(expected, DocsVersions.deployCommands(versions(DEV), "0.4.0", false));
    }

    /**
     * Bug: a changed release merged, or the old version kept before 1.0
     */
    @Test
    void t435_changedReleaseReplacesTheOldVersion() {
        String json = versions(DEV, entry("0.4", "latest"));

        assertEquals(List.of(deploy("0.5"), delete("0.4"), SET_DEFAULT), DocsVersions.deployCommands(json, "0.5.0", true));
    }

    /**
     * Bug: the old minor lost instead of becoming an alias, or the delete after the deploy (mike refuses an alias named like a version)
     */
    @Test
    void t436_unchangedReleaseMergesTheOldVersion() {
        String json = versions(DEV, entry("0.4", "latest"));

        List<List<String>> expected = List.of(delete("0.4"), List.of("deploy", "--update-aliases", "--title", "0.4 – 0.5", "0.5", "latest", "0.4"), SET_DEFAULT);
        assertEquals(expected, DocsVersions.deployCommands(json, "0.5.0", false));
    }

    /**
     * Bug: a second merge forgetting the first one's minors
     */
    @Test
    void t437_secondMergeKeepsTheFirstOnesMinors() {
        String json = versions(DEV, titledEntry("0.5", "0.4 – 0.5", "0.4", "latest"));

        List<List<String>> expected = List.of(delete("0.5"), List.of("deploy", "--update-aliases", "--title", "0.4 – 0.6", "0.6", "latest", "0.4", "0.5"), SET_DEFAULT);
        assertEquals(expected, DocsVersions.deployCommands(json, "0.6.0", false));
    }

    /**
     * Bug: minors compared as text, so 0.10 sorts before 0.9
     */
    @Test
    void t438_comparesMinorsAsNumbers() {
        String json = versions(DEV, titledEntry("0.10", "0.9 – 0.10", "latest", "0.9"));

        List<List<String>> expected = List.of(delete("0.10"), List.of("deploy", "--update-aliases", "--title", "0.9 – 0.11", "0.11", "latest", "0.9", "0.10"), SET_DEFAULT);
        assertEquals(expected, DocsVersions.deployCommands(json, "0.11.0", false));

        // The major decides before the minor: 1.0 is newer than 0.10
        String beforeMajor = versions(DEV, entry("0.10", "latest"));
        assertEquals(List.of(deploy("1.0"), SET_DEFAULT), DocsVersions.deployCommands(beforeMajor, "1.0.0", true));
    }

    /**
     * Bug: a patch merged into itself (deleting its own version) or its range title reset
     */
    @Test
    void t439_patchReleaseDeploysItsOwnVersion() {
        String json = versions(DEV, titledEntry("0.5", "0.4 – 0.5", "0.4", "latest"));

        List<List<String>> expected = List.of(deploy("0.5"), SET_DEFAULT);
        assertEquals(expected, DocsVersions.deployCommands(json, "0.5.1", true));
        assertEquals(expected, DocsVersions.deployCommands(json, "0.5.1", false));
    }

    /**
     * Bug: the v1.0 boundary off by one, or the major ignored, so a 0.x minor above 0 counts as kept
     */
    @Test
    void t440_keepsOldVersionsFrom10() {
        String from10 = versions(DEV, entry("0.12", "latest"));
        assertEquals(List.of(deploy("1.0"), SET_DEFAULT), DocsVersions.deployCommands(from10, "1.0.0", true));

        String before10 = versions(DEV, entry("0.10"), entry("0.11", "latest"));
        assertEquals(List.of(deploy("0.12"), delete("0.10"), delete("0.11"), SET_DEFAULT), DocsVersions.deployCommands(before10, "0.12.0", true));
    }

    /**
     * Bug: a maintenance release taking latest from newer docs
     */
    @Test
    void t441_maintenanceReleaseOfADeletedVersionDeploysNothing() {
        String json = versions(DEV, entry("0.6", "latest"));

        assertEquals(List.of(), DocsVersions.deployCommands(json, "0.5.2", true));
    }

    /**
     * Bug: the merged version deleted again as a stale one, which now deletes its alias
     */
    @Test
    void t442_mergeDeletesStaleVersionsOnce() {
        String json = versions(DEV, entry("0.3"), entry("0.4", "latest"));

        List<List<String>> expected = List.of(delete("0.4"), List.of("deploy", "--update-aliases", "--title", "0.4 – 0.5", "0.5", "latest", "0.4"), delete("0.3"), SET_DEFAULT);
        assertEquals(expected, DocsVersions.deployCommands(json, "0.5.0", false));
    }

    /**
     * Bug: a maintenance release of a kept version left undeployed, or one of a merged minor overwriting the newer docs
     */
    @Test
    void t443_maintenanceReleaseDeploysOnlyAKeptVersion() {
        String kept = versions(DEV, entry("1.0"), entry("1.1", "latest"));
        assertEquals(List.of(List.of("deploy", "1.0")), DocsVersions.deployCommands(kept, "1.0.3", true));

        String merged = versions(DEV, titledEntry("0.6", "0.4 – 0.6", "0.4", "0.5", "latest"));
        assertEquals(List.of(), DocsVersions.deployCommands(merged, "0.4.2", true));
    }

    /**
     * Bug: a malformed tag or mike output deploying under a wrong name
     */
    @Test
    void t444_malformedInputThrows() {
        for (String release : List.of("0.5", "v0.5.0", "0.5.0-beta")) {
            IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class, () -> DocsVersions.deployCommands("[]", release, true));
            assertTrue(thrown.getMessage().contains(release), thrown.getMessage());
        }
        for (String json : List.of("{", "{}", "[{\"version\": \"0.4\"}]", "[{\"aliases\": []}]", "", "null", "[null]")) {
            IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class, () -> DocsVersions.deployCommands(json, "0.4.0", true));
            assertTrue(thrown.getMessage().contains(json), thrown.getMessage());
        }
    }

    /**
     * Bug: the settings screen's docs link and the docs workflow disagreeing on the first version whose docs are kept, so the link points at a deleted folder
     */
    @Test
    void t552_settingsScreenKeepsTheSameFirstVersion() {
        assertEquals(DocsVersions.FIRST_KEPT, DocsLinks.FIRST_KEPT_MAJOR + ".0");
    }
}
