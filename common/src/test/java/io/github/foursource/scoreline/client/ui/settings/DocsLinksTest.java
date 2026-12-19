package io.github.foursource.scoreline.client.ui.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The links from the settings screen to the docs site.
 */
public class DocsLinksTest {
    /** The docs site. */
    private static final String SITE = "https://4source.github.io/scoreline-minecraft-mod/";

    /**
     * Bug: a link to a version folder the docs no longer keep, versions compared as text or by the minor part alone, a pre-release suffix in the path, or an id the page does not have
     */
    @Test
    void t550_linksToTheKeptVersionElseTheNewest() {
        assertEquals(SITE + "1.0/", DocsLinks.versionBase("1.0.0"));
        assertEquals(SITE + "1.0/", DocsLinks.versionBase("1.0.0-beta.1"));
        assertEquals(SITE + "1.0/", DocsLinks.versionBase("1.0.1-dev.g56f4445"), "a development build after 1.0.0");
        assertEquals(SITE + "1.12/", DocsLinks.versionBase("1.12.1"), "two-digit minors");
        assertEquals(SITE + "2.0/", DocsLinks.versionBase("2.0.0"));
        assertEquals(SITE + "latest/", DocsLinks.versionBase("0.12.0"), "0.12 comes before 1.0");
        assertEquals(SITE + "latest/", DocsLinks.versionBase("0.9.0"));
        assertEquals(SITE + "latest/", DocsLinks.versionBase("0.5.0"));
        assertEquals(SITE + "latest/", DocsLinks.versionBase("0.5.1-dev.g56f4445.dirty"), "a development build before 1.0");
        assertEquals(SITE + "latest/", DocsLinks.versionBase("dev"));
        assertEquals(SITE + "1.2/players/configuration/#timeFormat", DocsLinks.setting(DocsLinks.versionBase("1.2.0"), "players/configuration", "timeFormat"));
    }
}
