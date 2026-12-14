package io.github.foursource.scoreline.server;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.ScorelineCommon;
import io.github.foursource.scoreline.api.StatDefinition;
import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.wire.StatTarget;
import io.github.foursource.scoreline.settings.Setting.UniqueStatListSetting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.Stat;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/**
 * Finds every stat the server can answer by its ID, whether Minecraft counts it or another mod defines it, so the rest of the server does not care where a stat comes from.
 * <p>
 * The ID tells where to look:
 * <ul>
 * <li>{@code questmod:quests_completed} is a general stat of a mod: the ID of its definition.</li>
 * <li>{@code shopmod.sold:minecraft.bow} is a stat of a mod about an object: before the colon the ID of its definition, {@code shopmod:sold}, after it the object's, both with a dot in place of their
 * own colon. Several definitions may have the same ID, for example one about swords and one about bows.</li>
 * <li>{@code minecraft.mined:minecraft.stone} is a stat of Minecraft, which builds its IDs the same way.</li>
 * </ul>
 * One instance lives for one running server and is used on the server thread only.
 *
 * @param <P> how the loader represents a player, as in {@link GameServer}
 */
public class ServerStats<P> {
    /** The running game server, which reads the values. */
    private final GameServer<P> server;
    /** The clock that measures the mods' code, in nanoseconds. */
    private final LongSupplier nanoTime;
    /** The definitions that were not left out, in the order they were given. */
    private final List<StatDefinition> kept;
    /** The general definitions by ID, which is also the ID of their stat. */
    private final Map<String, ProvidedDefinition> general;
    /**
     * The definitions about items, blocks or mobs, by the part before the colon of their stats' IDs, see {@link #keyOf}. Those under one key are in the order they were given: the first that fits
     * answers.
     */
    private final Map<String, List<ProvidedDefinition>> about;
    /** The stats asked for so far, by ID; at most as many as there are, because an unknown ID is not kept. */
    private final Map<String, ServerStat<P>> found;

    /**
     * Takes the definitions of all mods, except those it has to leave out, with a warning that names the mod:
     * <ul>
     * <li>one whose stats another one has already, Minecraft or an earlier definition</li>
     * <li>each one past {@link Protocol#MAX_DEFINITIONS}, in one warning per mod</li>
     * </ul>
     * Writes how many it took and from which mods to the log, if there are any.
     *
     * @param server the running game server
     * @param definitions the definitions of all mods; where two define the same stat, the first one answers
     * @param warn receives each warning, with the error that caused it, or {@code null}; also later ones, when a mod's code fails or is slow
     * @param nanoTime the clock that measures the mods' code, in nanoseconds
     */
    public ServerStats(GameServer<P> server, List<StatDefinition> definitions, BiConsumer<String, @Nullable Throwable> warn, LongSupplier nanoTime) {
        this.server = server;
        this.nanoTime = nanoTime;
        this.kept = new ArrayList<>();
        this.general = new HashMap<>();
        this.about = new HashMap<>();
        this.found = new HashMap<>();

        // Both sorted by mod, so the log is the same at every start
        Map<String, Integer> tooMany = new TreeMap<>();
        Set<String> mods = new TreeSet<>();
        for (StatDefinition definition : definitions) {
            String mod = definition.id().getNamespace();
            ProvidedDefinition provided = new ProvidedDefinition(definition, warn);
            // Before the limit, so a definition that is left out anyway is not reported as one too many
            if (isTaken(provided)) {
                warn.accept("The stat " + definition.id() + " of " + mod + " is left out, its ID is already taken", null);
            }
            else if (kept.size() == Protocol.MAX_DEFINITIONS) {
                tooMany.merge(mod, 1, Integer::sum);
            }
            else {
                if (sharesStats(provided)) {
                    warn.accept("The stat " + definition.id() + " of " + mod + " shares some of its items, blocks or mobs with an earlier definition, which answers for those", null);
                }
                keep(provided);
                mods.add(mod);
            }
        }
        tooMany.forEach((mod, count) -> warn.accept(count + " API stat definitions from " + mod + " are left out, a server takes at most " + Protocol.MAX_DEFINITIONS, null));
        if (!kept.isEmpty()) {
            ScorelineCommon.LOG.info("{} API stat definitions from {}", kept.size(), String.join(", ", mods));
        }
    }

    /**
     * Finds a stat by its ID. Looks it up only the first time, as a client asks for the same stats again and again.
     * <p>
     * An unknown ID is looked up each time: a client could otherwise fill the memory with made-up ones, and an item that a reload of the data packs adds to a tag would never be found. One that a
     * reload takes out of a tag is still found if it was asked for before, until the server restarts.
     *
     * @param id an ID from a request, which can be any text
     * @return the stat, or empty if the server cannot answer the ID
     */
    public Optional<ServerStat<P>> find(String id) {
        ServerStat<P> stat = found.get(id);
        if (stat == null) {
            stat = lookUp(id);
            if (stat != null) {
                found.put(id, stat);
            }
        }
        return Optional.ofNullable(stat);
    }

    /**
     * Lists the definitions that were not left out.
     *
     * @return the definitions, in the order they were given; unmodifiable
     */
    public List<StatDefinition> definitions() {
        return Collections.unmodifiableList(kept);
    }

    /**
     * Looks a stat up among the mods' definitions, then among Minecraft's stats.
     *
     * @param id an ID from a request
     * @return the stat, or {@code null} if there is none
     */
    private @Nullable ServerStat<P> lookUp(String id) {
        ProvidedDefinition generalDefinition = general.get(id);
        if (generalDefinition != null) {
            return new ApiStat<>(server, id, generalDefinition, null, nanoTime);
        }
        int colon = id.indexOf(':');
        // On a server without such definitions, the ID is not cut up for nothing
        if (colon != -1 && !about.isEmpty()) {
            String objectName = id.substring(colon + 1);
            for (ProvidedDefinition provided : about.getOrDefault(id.substring(0, colon), List.of())) {
                Optional<Object> object = provided.target().find(objectName);
                if (object.isPresent()) {
                    return new ApiStat<>(server, id, provided, object.get(), nanoTime);
                }
            }
        }
        Stat<?> stat = minecraftStat(id);
        return stat == null ? null : new MinecraftStat<>(server, stat);
    }

    /**
     * Looks a stat of Minecraft up by its ID, as the game names it.
     *
     * @param id an ID from a request or of a definition
     * @return the stat, or {@code null} for a malformed ID, an unknown one, a criterion that is no stat, or an alias whose name differs from {@code id}
     */
    private static @Nullable Stat<?> minecraftStat(String id) {
        // The form comes first, because byName throws for characters an ID cannot have. The name is compared, because byName also finds a stat by other spellings of its ID
        if (UniqueStatListSetting.isMinecraftStatId(id) && ObjectiveCriteria.byName(id).orElse(null) instanceof Stat<?> stat && stat.getName().equals(id)) {
            return stat;
        }
        return null;
    }

    /**
     * Checks whether a definition would define again what another one has already: its stats would never answer, or would hide Minecraft's.
     * <p>
     * Two definitions about different objects may have the same ID, as their stats get different ones. {@link #sharesStats} finds those that overlap in part.
     *
     * @param provided the definition to check, not kept yet
     * @return whether it must be left out
     */
    private boolean isTaken(ProvidedDefinition provided) {
        StatDefinition definition = provided.definition();
        if (definition.about() == null) {
            // Also finds the stat of an object whose ID looks the same: shopmod.sold:minecraft.bow can be a general stat of the mod shopmod.sold, or the bow's of shopmod:sold
            return lookUp(definition.id().toString()) != null;
        }
        else {
            String key = keyOf(definition.id());
            // With the key of a stat type, such as minecraft.mined, its stats would have the IDs of that type's. The keys are compared, not the IDs: testmod:jobs.done and testmod.jobs:done have the same key
            if (BuiltInRegistries.STAT_TYPE.keySet().stream().anyMatch(typeId -> keyOf(typeId).equals(key))) {
                return true;
            }
            List<ProvidedDefinition> aboutDefinitions = about.getOrDefault(key, List.of());
            for (ProvidedDefinition providedDefinition : aboutDefinitions) {
                if (provided.target().equals(providedDefinition.target())) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * Checks whether a definition has a stat in common with an earlier one: with one about objects, such as one about the diamond pickaxe with one about all pickaxes, or with a general one whose ID
     * looks like that of an object's stat. The other one answers for it, because {@link #lookUp} takes general definitions first, and then the first that fits.
     *
     * @param provided the definition to check, not kept yet
     * @return whether an earlier definition answers for at least one of its objects
     */
    private boolean sharesStats(ProvidedDefinition provided) {
        StatDefinition definition = provided.definition();
        if (definition.about() == null) {
            return false;
        }
        String key = keyOf(definition.id());
        StatTarget target = provided.target();
        // A general definition whose ID looks like that of one of these stats
        String prefix = key + ":";
        if (general.keySet().stream().anyMatch(id -> id.startsWith(prefix) && target.find(id.substring(prefix.length())).isPresent())) {
            return true;
        }
        List<ProvidedDefinition> earlier = about.getOrDefault(key, List.of());
        // The usual case, and members() goes through a whole registry
        if (earlier.isEmpty()) {
            return false;
        }
        // By name, not by object: the item and the block stone are two objects, but their stats would have the same ID
        return target.members().stream().map(StatTarget::nameOf).anyMatch(name -> earlier.stream().anyMatch(other -> other.target().find(name).isPresent()));
    }

    /**
     * Keeps a definition, so that {@link #lookUp} finds its stats.
     *
     * @param provided the definition, checked already
     */
    private void keep(ProvidedDefinition provided) {
        StatDefinition definition = provided.definition();
        kept.add(definition);
        if (definition.about() == null) {
            general.put(definition.id().toString(), provided);
        }
        else {
            about.computeIfAbsent(keyOf(definition.id()), k -> new ArrayList<>()).add(provided);
        }
    }

    /**
     * Gives the part before the colon that the IDs of a definition's stats have: {@code shopmod.sold} for {@code shopmod:sold}.
     *
     * @param id the ID of a definition about items, blocks or mobs, or of a stat type
     * @return its key in {@link #about}
     */
    private static String keyOf(Identifier id) {
        return id.toString().replace(':', '.');
    }
}
