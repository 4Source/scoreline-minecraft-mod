package io.github.foursource.scoreline.client.ui.text;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.api.StatAbout.Sort;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.github.foursource.scoreline.net.wire.StatTarget;
import net.minecraft.resources.Identifier;

/**
 * The API's stats that one server has sent in its hello, as columns. They belong together, so that all of them go at once when the server is left.
 * <p>
 * Nothing is worked out before it is asked for: a hello arrives while the player joins, and "every item" alone means over 1,500 columns. Reads the game's registries and the server's tags. Used on the
 * client thread only.
 */
public class ApiStats {
    /** The sorts of {@link #objectStats()}: items and blocks share one list in the picker. */
    private static final Set<Sort> OBJECTS = EnumSet.of(Sort.ITEM, Sort.BLOCK);
    /** The sorts of {@link #mobStats()}. */
    private static final Set<Sort> MOBS = EnumSet.of(Sort.MOB);
    /** The general descriptions by ID, which is also the ID of their stat; of two with the same ID, the earlier one. */
    private final Map<String, StatDescription> general;
    /** The descriptions about items, blocks or mobs, by the part before the colon of their stats' IDs, see {@link #prefixOf}; those under one key in the server's order. */
    private final Map<String, List<StatDescription>> about;
    /** The columns found so far, by stat ID; an unknown ID is not kept. */
    private final Map<String, StatColumn> found;
    /** Every description of the hello, in the server's order, which the lists keep. */
    private final List<StatDescription> descriptions;
    /** The columns of {@link #generalStats()}; null until first asked for. */
    private @Nullable List<StatColumn> generalStats;
    /** The columns of {@link #objectStats()}; null until first asked for. */
    private @Nullable List<StatColumn> objectStats;
    /** The columns of {@link #mobStats()}; null until first asked for. */
    private @Nullable List<StatColumn> mobStats;

    /**
     * Takes the stats of one hello; makes no columns yet.
     *
     * @param descriptions the stats in the server's order
     */
    public ApiStats(List<StatDescription> descriptions) {
        this.general = new HashMap<>();
        this.about = new HashMap<>();
        this.found = new HashMap<>();
        this.descriptions = descriptions;
        for (StatDescription description : descriptions) {
            if (description.target() == null) {
                general.putIfAbsent(description.id().toString(), description);
            }
            else {
                about.computeIfAbsent(prefixOf(description.id()), key -> new ArrayList<>()).add(description);
            }
        }
    }

    /**
     * Finds the column of a stat this server offers.
     *
     * @param statId the stat's full ID; for a stat about an object the description's ID with a dot, then the object: {@code shopmod.sold:minecraft.bow}
     * @return the column, or empty if the server has no such stat or it is not about this object
     */
    public Optional<StatColumn> find(String statId) {
        StatColumn column = found.get(statId);
        if (column == null) {
            Owner owner = ownerOf(statId);
            if (owner != null) {
                StatDescription description = owner.description();
                String modId = description.id().getNamespace();
                String icon = description.iconItemId() == null ? null : description.iconItemId().toString();
                if (description.target() == null) {
                    column = new StatColumn(statId, description.name(), description.type(), icon, description.format(), modId, modId);
                }
                else {
                    column = StatColumn.about(statId, owner.targetObject(), description.type(), icon, description.format(), modId);
                }
                found.put(statId, column);
            }
        }
        return Optional.ofNullable(column);
    }

    /**
     * Lists the stats about nothing in particular, for the stat picker.
     *
     * @return the columns in the server's order; unmodifiable
     */
    public List<StatColumn> generalStats() {
        if (generalStats == null) {
            generalStats = columnsAbout(Set.of());
        }

        return generalStats;
    }

    /**
     * Lists the stats about items and blocks, for the stat picker.
     *
     * @return a column for each object of each stat, in the server's order; unmodifiable
     */
    public List<StatColumn> objectStats() {
        if (objectStats == null) {
            objectStats = columnsAbout(OBJECTS);
        }
        return objectStats;
    }

    /**
     * Lists the stats about mobs, for the stat picker.
     *
     * @return a column for each mob of each stat, in the server's order; unmodifiable
     */
    public List<StatColumn> mobStats() {
        if (mobStats == null) {
            mobStats = columnsAbout(MOBS);
        }
        return mobStats;
    }

    /**
     * Decides which description a stat ID belongs to, as {@code ServerStats} does on the server, so client and server mean the same stat. {@link #find} and the lists both ask it, so they cannot
     * disagree.
     *
     * @param statId the stat's full ID
     * @return a general description with this ID if there is one, else the earliest one about an object whose target includes the object, with that object; {@code null} if none fits
     */
    private @Nullable Owner ownerOf(String statId) {
        StatDescription generalOne = general.get(statId);
        if (generalOne != null) {
            return new Owner(generalOne, null);
        }
        int colon = statId.indexOf(':');
        if (colon != -1) {
            String objectName = statId.substring(colon + 1);
            for (StatDescription description : about.getOrDefault(statId.substring(0, colon), List.of())) {
                Optional<Object> target = description.target().find(objectName);
                if (target.isPresent()) {
                    return new Owner(description, target.get());
                }
            }
        }
        return null;
    }

    /**
     * Builds the part before the colon that every stat ID of an about description begins with.
     *
     * @param id the description's ID, {@code shopmod:sold}
     * @return the ID with its colon replaced by a dot, {@code shopmod.sold}
     */
    private static String prefixOf(Identifier id) {
        return id.getNamespace() + "." + id.getPath();
    }

    /**
     * Makes a column for each object of each about description whose sort is one of the given ones; for no sort, a column for each general description, each ID once.
     *
     * @param sorts the sorts to list; empty for the general stats
     * @return the columns in the server's order; unmodifiable
     */
    private List<StatColumn> columnsAbout(Set<Sort> sorts) {
        List<StatColumn> columns = new ArrayList<>();
        for (StatDescription description : descriptions) {
            StatTarget target = description.target();
            if (target == null && sorts.isEmpty() && general.get(description.id().toString()) == description) {
                columns.add(find(description.id().toString()).orElseThrow());
            }
            else if (target != null && sorts.contains(target.sort())) {
                String key = prefixOf(description.id());
                for (Object member : target.members()) {
                    String statId = key + ":" + StatTarget.nameOf(member);
                    // By identity: a general description or an earlier one may own the ID, and then lists it, or hides it
                    Owner owner = ownerOf(statId);
                    if (owner != null && owner.description() == description) {
                        columns.add(find(statId).orElseThrow());
                    }
                }
            }
        }
        return List.copyOf(columns);
    }

    /**
     * The description a stat ID belongs to, with the object it is about, so {@link #find} need not search the target again.
     *
     * @param description the description
     * @param targetObject the item, block or entity type the stat is about; {@code null} for a general stat
     */
    private record Owner(StatDescription description, @Nullable Object targetObject) {}
}
