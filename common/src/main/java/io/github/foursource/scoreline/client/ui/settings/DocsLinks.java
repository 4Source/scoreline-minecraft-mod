package io.github.foursource.scoreline.client.ui.settings;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The docs site's links for a setting, to the configuration reference of the docs for this Scoreline version, or of the newest docs while the site keeps only those.
 */
public final class DocsLinks {
    /** The docs site, which holds one folder per kept {@code <major>.<minor>} version and the alias {@code latest} for the newest. */
    public static final String SITE = "https://4source.github.io/scoreline-minecraft-mod/";
    /**
     * The first major whose docs the site keeps once a newer version comes out, from its {@code .0} on; before it only the newest docs exist. The docs workflow's {@code DocsVersions} holds the same.
     */
    public static final int FIRST_KEPT_MAJOR = 1;
    /** A version's major and minor parts at its start; a patch part and a pre-release suffix may follow. */
    private static final Pattern MAJOR_MINOR = Pattern.compile("(\\d+)\\.(\\d+)(\\..*)?");
    /** The folder of the newest docs. */
    private static final String LATEST = "latest/";

    /** Static methods only. */
    private DocsLinks() {}

    /**
     * The folder of a version's docs.
     *
     * @param modVersion the mod's version, such as {@code 1.0.0} or {@code 1.0.0-beta.1}; a development build's, such as {@code 1.0.1-dev.g56f4445}, opens the docs of the release before it
     * @return the site and {@code <major>.<minor>/} for a version from {@link #FIRST_KEPT_MAJOR} on, which the docs keep; else, and for a version that does not start with {@code <n>.<n>}, the site
     * and {@code latest/}
     */
    public static String versionBase(String modVersion) {
        Matcher matcher = MAJOR_MINOR.matcher(modVersion);
        if (!matcher.matches() || Integer.parseInt(matcher.group(1)) < FIRST_KEPT_MAJOR) {
            return SITE + LATEST;
        }
        return SITE + matcher.group(1) + "." + matcher.group(2) + "/";
    }

    /**
     * The link to a setting's heading in the configuration reference.
     *
     * @param versionBase the version's folder, from {@link #versionBase}
     * @param page the page that describes the setting, such as {@code players/configuration}
     * @param key the setting's key in the file, which is its heading's id
     * @return the page's link with the heading's id
     */
    public static String setting(String versionBase, String page, String key) {
        return versionBase + page + "/#" + key;
    }
}
