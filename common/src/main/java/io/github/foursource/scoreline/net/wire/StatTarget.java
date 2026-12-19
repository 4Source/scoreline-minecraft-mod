package io.github.foursource.scoreline.net.wire;

import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.api.StatAbout;
import io.github.foursource.scoreline.api.StatAbout.Scope;
import io.github.foursource.scoreline.api.StatAbout.Sort;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/**
 * What a stat of another mod is about: one item, block or mob, those in a tag, or every one. Client and server each read the objects from their own registries with it, so both must decide alike which
 * ones it includes: the client offers a stat for each, and the server answers those.
 *
 * @param sort whether it is about items, blocks or mobs
 * @param scope whether it is about one object, those in a tag, or every one
 * @param id the ID of the one object or of the tag, or {@code null} for every one
 */
public record StatTarget(Sort sort, Scope scope, @Nullable Identifier id) {
    /**
     * Makes the target of a stat definition.
     *
     * @param about what the definition is about
     * @return the target
     */
    public static StatTarget of(StatAbout<?> about) {
        return new StatTarget(about.sort(), about.scope(), about.id());
    }

    /**
     * Turns a target into bytes and back: the scope, the sort, then the ID unless the scope is {@link Scope#EVERY}. Empty when read means a sort or scope a newer version added, which the client
     * cannot show; an empty one cannot be written.
     */
    public static final StreamCodec<ByteBuf, Optional<StatTarget>> STREAM_CODEC = StreamCodec.of(StatTarget::encode, StatTarget::decode);

    /**
     * Lists every object the target includes now; a reload of the data packs can change a tag. Goes through the whole registry, unless the target is about one object.
     *
     * @return the items, blocks or entity types, in registry order; empty for an unknown object or tag; unmodifiable
     */
    public List<Object> members() {
        return membersOf(registry());
    }

    /**
     * Finds an object by the name it has in a stat ID. The name may come from a client, so a malformed one finds nothing and does not throw.
     *
     * @param objectName the name as {@link #nameOf} gives it, for example {@code minecraft.diamond_sword}
     * @return the item, block or entity type, or empty if there is none of that name or the target does not include it
     */
    public Optional<Object> find(String objectName) {
        // A mod may define a stat for each of a thousand items, and each of those targets is asked: this refuses nearly all of them without reading the name or the registry
        if (scope == Scope.ONE && !objectName.endsWith(id.getPath())) {
            return Optional.empty();
        }
        return findIn(registry(), objectName);
    }

    /**
     * Gives the name an object has in a stat ID: its own ID with a dot in place of the colon, as Minecraft does for its stats. An item and a block can have the same name, such as
     * {@code minecraft.stone}.
     *
     * @param object an item, a block or an entity type
     * @return the name, for example {@code minecraft.diamond_sword}
     */
    public static String nameOf(Object object) {
        Identifier id = switch (object) {
        case Item item -> BuiltInRegistries.ITEM.getKey(item);
        case Block block -> BuiltInRegistries.BLOCK.getKey(block);
        default -> BuiltInRegistries.ENTITY_TYPE.getKey((EntityType<?>) object);
        };
        return id.toString().replace(':', '.');
    }

    /**
     * Decides whether the target includes an object. The one rule behind {@link #members} and {@link #find}, so that everything listed is also found.
     *
     * @param <T> what the registry holds
     * @param registry the registry of this target's sort
     * @param object an entry of that registry
     * @return whether it can have a stat at all and lies in the scope
     */
    private <T> boolean includes(Registry<T> registry, T object) {
        boolean canBeShown = switch (sort) {
        case ITEM -> object != Items.AIR;
        // Not a comparison with Blocks.AIR: cave air and void air are blocks of their own
        case BLOCK -> !((Block) object).defaultBlockState().isAir();
        // Only what can be killed has attributes: mobs and the player, but no arrows or boats
        case MOB -> DefaultAttributes.hasSupplier((EntityType<?>) object);
        };
        return canBeShown && switch (scope) {
        case ONE -> registry.getKey(object).equals(id);
        case TAG -> registry.wrapAsHolder(object).is(TagKey.create(registry.key(), id));
        case EVERY -> true;
        };
    }

    /**
     * Does the work of {@link #members}. A method of its own, because the compiler accepts a registry's entries back in that registry only once their type has a name, {@code T}.
     *
     * @param <T> what the registry holds
     * @param registry the registry of this target's sort
     * @return the entries the target includes, in registry order; unmodifiable
     */
    private <T> List<Object> membersOf(Registry<T> registry) {
        if (scope == Scope.ONE) {
            // includes() still decides, as the one object can be a thing without stats, such as an arrow
            return registry.getOptional(id).stream().filter(object -> includes(registry, object)).<Object>map(object -> object).toList();
        }
        // The map changes nothing but the type, from T to Object
        return registry.stream().filter(object -> includes(registry, object)).<Object>map(object -> object).toList();
    }

    /**
     * Does the work of {@link #find}, with the registry's type named as for {@link #membersOf}.
     *
     * @param <T> what the registry holds
     * @param registry the registry of this target's sort
     * @param name the object's name in a stat ID
     * @return the entry, or empty if there is none of that name or the target does not include it
     */
    private <T> Optional<Object> findIn(Registry<T> registry, String name) {
        // tryBySeparator gives null for characters an ID cannot have. It also takes "diamond_sword" for "minecraft:diamond_sword"; comparing the names refuses that, because a stat has only one ID.
        // getOptional, because the registry's other lookups give air or a pig for an unknown ID
        return Optional.ofNullable(Identifier.tryBySeparator(name, '.')).flatMap(registry::getOptional).filter(object -> includes(registry, object) && nameOf(object).equals(name))
                .map(object -> object);
    }

    /**
     * Picks the registry that holds the objects of this target's sort.
     *
     * @return the registry of items, blocks or entity types
     */
    private Registry<?> registry() {
        return switch (sort) {
        case ITEM -> BuiltInRegistries.ITEM;
        case BLOCK -> BuiltInRegistries.BLOCK;
        case MOB -> BuiltInRegistries.ENTITY_TYPE;
        };
    }

    /**
     * Writes a target.
     *
     * @param buffer the buffer to write to
     * @param statTarget the target
     * @throws IllegalArgumentException if the target is empty: the description's flag would announce a target that is not there
     */
    private static void encode(ByteBuf buffer, Optional<StatTarget> statTarget) {
        StatTarget target = statTarget.orElseThrow(() -> new IllegalArgumentException("Only a target that is there can be written"));
        buffer.writeByte(numberOf(target.scope));
        buffer.writeByte(numberOf(target.sort));
        if (target.scope == Scope.ONE || target.scope == Scope.TAG) {
            WireCodecs.IDENTIFIER.encode(buffer, target.id);
        }
    }

    /**
     * Reads a target.
     *
     * @param buffer the description's part, at the target
     * @return the target, or empty for a sort or scope this version does not know
     * @throws io.netty.handler.codec.DecoderException if the ID is broken or over its limit
     */
    private static Optional<StatTarget> decode(ByteBuf buffer) {
        Scope scope = scopeOf(buffer.readUnsignedByte());
        Sort sort = sortOf(buffer.readUnsignedByte());

        Identifier id = scope == Scope.ONE || scope == Scope.TAG ? WireCodecs.IDENTIFIER.decode(buffer) : null;

        // An unknown scope may have an ID or not; what is left is skipped with the description's length
        if (scope == null || sort == null) {
            return Optional.empty();
        }
        return Optional.of(new StatTarget(sort, scope, id));
    }

    /**
     * Gives a sort's number on the wire. Fixed for each constant, so the order of the API's constants never changes the bytes.
     *
     * @param sort the sort
     * @return its number, from 0 to 255
     */
    private static int numberOf(Sort sort) {
        return switch (sort) {
        case ITEM -> 0;
        case BLOCK -> 1;
        case MOB -> 2;
        };
    }

    /**
     * Finds the sort a number on the wire stands for.
     *
     * @param number the number, from 0 to 255
     * @return the sort, or {@code null} for a number that a newer version gave to a sort of its own
     */
    private static @Nullable Sort sortOf(int number) {
        return switch (number) {
        case 0 -> Sort.ITEM;
        case 1 -> Sort.BLOCK;
        case 2 -> Sort.MOB;
        default -> null;
        };
    }

    /**
     * Gives a scope's number on the wire. Fixed for each constant, so the order of the API's constants never changes the bytes.
     *
     * @param scope the scope
     * @return its number, from 0 to 255
     */
    private static int numberOf(Scope scope) {
        return switch (scope) {
        case ONE -> 0;
        case TAG -> 1;
        case EVERY -> 2;
        };
    }

    /**
     * Finds the scope a number on the wire stands for.
     *
     * @param number the number, from 0 to 255
     * @return the scope, or {@code null} for a number that a newer version gave to a scope of its own
     */
    private static @Nullable Scope scopeOf(int number) {
        return switch (number) {
        case 0 -> Scope.ONE;
        case 1 -> Scope.TAG;
        case 2 -> Scope.EVERY;
        default -> null;
        };
    }
}
