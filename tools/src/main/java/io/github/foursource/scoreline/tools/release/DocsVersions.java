package io.github.foursource.scoreline.tools.release;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

/**
 * Decides what the docs deploy of a release does: which mike commands publish its docs, merge it into the newest version when its docs did not change, and delete what the spec no longer keeps. The
 * decision is here, so it is tested; {@code docs.yml} only runs the commands.
 */
public final class DocsVersions {
    /** The alias of the newest docs, which the site's root redirects to. */
    static final String LATEST = "latest";

    /** The docs of master, never deleted with the old versions. */
    static final String DEV = "dev";

    /** The first minor whose docs are kept after a newer one is published (spec, Documentation). */
    private static final String FIRST_KEPT = "0.9";

    private static final Pattern RELEASE = Pattern.compile("(\\d+)\\.(\\d+)\\.\\d+");

    /** Orders versions as the pair (major, minor) of numbers, so 0.9 comes before 0.10. */
    private static final Comparator<String> BY_NUMBER = Comparator.<String>comparingInt(version -> part(version, 0)).thenComparingInt(version -> part(version, 1));

    private DocsVersions() {}

    /** One entry of {@code mike list --json}; Gson fills the fields, a missing one stays {@code null}. */
    private record Entry(String version, List<String> aliases) {}

    /**
     * Returns the mike commands that publish a release's docs.
     *
     * @param versionsJson the output of {@code mike list --json}
     * @param releaseVersion the released version without {@code v}, for example {@code 0.5.0}
     * @param haveDocsChanged whether the docs sources differ from the previous release's
     * @return the arguments of each command, in order, without {@code --push}; empty when this release's docs are not to be published
     * @throws IllegalArgumentException if {@code releaseVersion} is not {@code <n>.<n>.<n>}, or {@code versionsJson} not an array of entries with {@code version} and {@code aliases}
     */
    public static List<List<String>> deployCommands(String versionsJson, String releaseVersion, boolean haveDocsChanged) {
        Matcher release = RELEASE.matcher(releaseVersion);
        if (!release.matches()) {
            throw new IllegalArgumentException("not a release version <n>.<n>.<n>: " + releaseVersion);
        }
        String minor = release.group(1) + "." + release.group(2);
        List<Entry> entries = parse(versionsJson);
        Optional<Entry> current = entries.stream().filter(entry -> entry.aliases().contains(LATEST)).findFirst();

        List<List<String>> commands = new ArrayList<>();
        Set<String> deleted = new HashSet<>();
        if (current.isEmpty()) {
            commands.add(List.of("deploy", "--update-aliases", minor, LATEST));
        }
        else {
            Entry newest = current.get();
            int order = BY_NUMBER.compare(newest.version(), minor);
            if (order > 0) {
                // A release from a maintenance branch: its own docs get the fix, latest stays; a minor that is gone or
                // merged into a newer version is not deployed, which would overwrite newer docs
                if (entries.stream().anyMatch(entry -> entry.version().equals(minor))) {
                    return List.of(List.of("deploy", minor));
                }
                return List.of();
            }
            if (order < 0 && !haveDocsChanged) {
                // A merge: mike refuses an alias named like a version, so the newest version is deleted first
                List<String> members = Stream.concat(Stream.of(newest.version()), newest.aliases().stream().filter(alias -> !alias.equals(LATEST))).sorted(BY_NUMBER).toList();
                commands.add(List.of("delete", newest.version()));
                deleted.add(newest.version());
                List<String> deploy = new ArrayList<>(List.of("deploy", "--update-aliases", "--title", members.getFirst() + " – " + minor, minor, LATEST));
                deploy.addAll(members);
                commands.add(deploy);
            }
            else {
                commands.add(List.of("deploy", "--update-aliases", minor, LATEST));
            }
        }
        if (BY_NUMBER.compare(minor, FIRST_KEPT) < 0) {
            for (Entry entry : entries) {
                String version = entry.version();
                if (!version.equals(minor) && !version.equals(DEV) && !deleted.contains(version)) {
                    commands.add(List.of("delete", version));
                }
            }
        }
        commands.add(List.of("set-default", LATEST));
        return commands;
    }

    private static List<Entry> parse(String versionsJson) {
        Entry[] entries;
        try {
            entries = new Gson().fromJson(versionsJson, Entry[].class);
        }
        catch (JsonParseException e) {
            throw new IllegalArgumentException("mike's version list cannot be read: " + versionsJson, e);
        }
        // Gson reads an empty text and "null" as no array, and "[null]" as an array holding null
        if (entries == null) {
            throw new IllegalArgumentException("mike's version list is empty or null: " + versionsJson);
        }
        for (Entry entry : entries) {
            if (entry == null || entry.version() == null || entry.aliases() == null) {
                throw new IllegalArgumentException("mike's version list has an entry without version or aliases: " + versionsJson);
            }
        }
        return List.of(entries);
    }

    /** The major (index 0) or minor (index 1) of a version {@code <major>.<minor>}; a part that is no number throws a {@link NumberFormatException}, an {@link IllegalArgumentException}. */
    private static int part(String version, int index) {
        return Integer.parseInt(version.split("[.]")[index]);
    }
}
