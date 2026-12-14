package io.github.foursource.scoreline.api;

import java.util.function.ToLongBiFunction;
import java.util.function.ToLongFunction;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.api.StatAbout.Sort;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

/**
 * One stat a mod adds to Scoreline: its name, how its values are written and where they come from. Start with {@link #general} for a stat that stands alone ("Quests Completed"), or with
 * {@link #about(StatAbout, Identifier, String, StatKind, ToLongBiFunction)} for one about items, blocks or mobs ("Times Sold"), and end with {@link Builder#build}.
 * <p>
 * Immutable. Texts are translation keys from the mod's own language files; Scoreline reads them on the server, so players without the mod see them too.
 */
public final class StatDefinition {
    /** What the value function returns for a player who has no value. */
    public static final long NO_VALUE = Long.MIN_VALUE;
    /** The most characters an ID may have, with its namespace and the colon. Applies to the IDs of the stat, of what it is about and of its icon. */
    public static final int MAX_ID_LENGTH = 64;
    /** The most characters a translation key may have. A key also needs at least one character, and only printable ASCII characters without spaces are allowed. */
    public static final int MAX_KEY_LENGTH = 64;

    /** The translation key of the type, or null without one. */
    private final @Nullable String typeKey;
    /** How the values are written. */
    private final StatFormat format;
    /** The item drawn as the stat's icon, or null when none was set. */
    private final @Nullable Item icon;
    /** The stat's ID. */
    private final Identifier id;
    /** The translation key of the name, or null for a stat about something. */
    private final @Nullable String nameKey;
    /** How the value changes over time. */
    private final StatKind kind;
    /** What the stat is about, or null for a general stat. */
    private final @Nullable StatAbout<?> about;
    /** Gives a player's value for an object; a general stat ignores the object. */
    private final ToLongBiFunction<ServerPlayer, Object> value;

    /**
     * Creates a stat from what the builder holds now. It copies the fields, so the builder can be used further without changing this stat.
     *
     * @param builder the builder
     */
    private StatDefinition(Builder builder) {
        this.typeKey = builder.typeKey;
        this.format = builder.format;
        this.icon = builder.icon;
        this.id = builder.id;
        this.nameKey = builder.nameKey;
        this.kind = builder.kind;
        this.about = builder.about;
        this.value = builder.value;
    }

    /**
     * Starts a general stat: one value per player.
     *
     * @param id the stat's ID, with the mod's ID as namespace
     * @param nameKey the translation key of its name
     * @param kind how its value changes over time
     * @param value gives a player's value, or {@link #NO_VALUE}; called on the server thread for every request, so it must be fast
     * @return the builder
     * @throws IllegalArgumentException when an ID or the key breaks a limit, see {@link #MAX_ID_LENGTH} and {@link #MAX_KEY_LENGTH}
     */
    public static Builder general(Identifier id, String nameKey, StatKind kind, ToLongFunction<ServerPlayer> value) {
        checkId(id, id);
        checkTranslationKey(id, nameKey);
        return new Builder(id, nameKey, null, kind, null, (ServerPlayer player, Object object) -> value.applyAsLong(player));
    }

    /**
     * Starts a general stat like {@link #general(Identifier, String, StatKind, ToLongFunction)}, with the ID {@code <namespace>:<path>} and the name's translation key {@code stat.<namespace>.<path>}.
     * <p>
     * The built key must keep to {@link #MAX_KEY_LENGTH} too. For an ID too long for that, use the other version with a shorter key.
     *
     * @param namespace the mod's ID
     * @param path the stat's own part of the ID
     * @param kind how its value changes over time
     * @param value gives a player's value, or {@link #NO_VALUE}; called on the server thread for every request, so it must be fast
     * @return the builder
     * @throws net.minecraft.IdentifierException when the namespace or path holds a character an ID does not allow
     * @throws IllegalArgumentException when the ID or the built key is too long
     */
    public static Builder general(String namespace, String path, StatKind kind, ToLongFunction<ServerPlayer> value) {
        Identifier id = Identifier.fromNamespaceAndPath(namespace, path);
        return general(id, id.toLanguageKey("stat"), kind, value);
    }

    /**
     * Starts a stat about an item, block or mob, or about several of them: one value per player for each.
     *
     * @param <T> what the stat is about: an item, a block or an entity type
     * @param about what the stat is about
     * @param id the stat's ID, with the mod's ID as namespace
     * @param typeKey the translation key of what it measures, such as "Times Sold"; the object's own name is added to it
     * @param kind how its value changes over time
     * @param value gives a player's value for an object, or {@link #NO_VALUE}; called on the server thread for every request, so it must be fast
     * @return the builder
     * @throws IllegalArgumentException when an ID or the key breaks a limit, see {@link #MAX_ID_LENGTH} and {@link #MAX_KEY_LENGTH}
     */
    @SuppressWarnings("unchecked")
    public static <T> Builder about(StatAbout<T> about, Identifier id, String typeKey, StatKind kind, ToLongBiFunction<ServerPlayer, T> value) {
        checkId(id, id);
        checkTranslationKey(id, typeKey);
        Identifier aboutId = about.id();
        if (aboutId != null) {
            checkId(id, aboutId);
        }
        // T is gone at run time, so this cast checks nothing. It is safe because Scoreline only passes objects that fit about.
        return new Builder(id, null, typeKey, kind, about, (ServerPlayer player, Object object) -> value.applyAsLong(player, (T) object));
    }

    /**
     * Starts a stat like {@link #about(StatAbout, Identifier, String, StatKind, ToLongBiFunction)}, with the ID {@code <namespace>:<path>} and the type's translation key
     * {@code stat_type.<namespace>.<path>}.
     * <p>
     * The built key must keep to {@link #MAX_KEY_LENGTH} too. For an ID too long for that, use the other version with a shorter key.
     *
     * @param <T> what the stat is about: an item, a block or an entity type
     * @param about what the stat is about
     * @param namespace the mod's ID
     * @param path the stat's own part of the ID
     * @param kind how its value changes over time
     * @param value gives a player's value for an object, or {@link #NO_VALUE}; called on the server thread for every request, so it must be fast
     * @return the builder
     * @throws net.minecraft.IdentifierException when the namespace or path holds a character an ID does not allow
     * @throws IllegalArgumentException when an ID or the built key is too long
     */
    public static <T> Builder about(StatAbout<T> about, String namespace, String path, StatKind kind, ToLongBiFunction<ServerPlayer, T> value) {
        Identifier id = Identifier.fromNamespaceAndPath(namespace, path);
        return about(about, id, id.toLanguageKey("stat_type"), kind, value);
    }

    /**
     * Gives the stat's ID.
     *
     * @return the ID
     */
    public Identifier id() {
        return id;
    }

    /**
     * Gives the translation key of a general stat's name.
     *
     * @return the key, or null for a stat about something, which is named after that
     */
    public @Nullable String nameKey() {
        return nameKey;
    }

    /**
     * Gives the translation key of what the stat measures.
     *
     * @return the key, or null for a general stat without a type
     */
    public @Nullable String typeKey() {
        return typeKey;
    }

    /**
     * Gives the whole translation key of the unit. The format alone cannot give it, because the key may hold the namespace of this stat's ID.
     *
     * @return the key, or null without a unit
     */
    public @Nullable String unitKey() {
        return format.unitKeyFor(id.getNamespace());
    }

    /**
     * Tells how the value changes over time.
     *
     * @return the kind
     */
    public StatKind kind() {
        return kind;
    }

    /**
     * Tells how the values are written.
     *
     * @return the format, {@link StatFormat#number()} when none was set
     */
    public StatFormat format() {
        return format;
    }

    /**
     * Gives what the stat is about.
     *
     * @return what it is about, or null for a general stat
     */
    public @Nullable StatAbout<?> about() {
        return about;
    }

    /**
     * Gives the icon that was set.
     *
     * @return the item, or null when none was set, as for every stat about an item or block
     */
    public @Nullable Item icon() {
        return icon;
    }

    /**
     * Asks the mod's value function. Public only because Scoreline's server calls it from another package; a mod has no need to call it.
     *
     * @param player the player
     * @param object the item, block or entity type to get the value for, which must fit {@link #about()}; null for a general stat
     * @return the value, or {@link #NO_VALUE} when the player has none
     */
    public long valueOf(ServerPlayer player, @Nullable Object object) {
        return value.applyAsLong(player, object);
    }

    /**
     * Refuses an ID that is too long.
     *
     * @param statId the stat's ID, for the message
     * @param checked the ID to check: the stat's own, or that of what it is about or of its icon
     * @throws IllegalArgumentException when it has more than {@link #MAX_ID_LENGTH} characters
     */
    private static void checkId(Identifier statId, Identifier checked) {
        if (checked.toString().length() > MAX_ID_LENGTH) {
            throw new IllegalArgumentException("Stat " + statId + ": the ID '" + checked + "' has " + checked.toString().length() + " characters, at most " + MAX_ID_LENGTH + " are allowed");
        }
    }

    /**
     * Refuses a translation key that is empty, too long or holds a character other than printable ASCII.
     *
     * @param statId the stat's ID, for the message
     * @param key the key to check: that of the name, the type or the unit
     * @throws IllegalArgumentException when the key breaks one of these rules
     */
    private static void checkTranslationKey(Identifier statId, String key) {
        if (key.isEmpty()) {
            throw new IllegalArgumentException("Stat " + statId + ": a translation key must not be empty");
        }
        if (key.length() > MAX_KEY_LENGTH) {
            throw new IllegalArgumentException("Stat " + statId + ": the translation key '" + key + "' has " + key.length() + " characters, at most " + MAX_KEY_LENGTH + " are allowed");
        }
        if (key.chars().anyMatch(c -> '!' > c || c > '~')) {
            throw new IllegalArgumentException("Stat " + statId + ": the translation key '" + key + "' may only hold printable ASCII characters and no spaces");
        }
    }

    /** Collects what is optional about a stat. Each method changes this builder and returns it. */
    public static final class Builder {
        /** The translation key of the type, or null without one. */
        private @Nullable String typeKey;
        /** How the values are written. */
        private StatFormat format;
        /** The item drawn as the stat's icon, or null without one. */
        private @Nullable Item icon;
        /** The stat's ID. */
        private final Identifier id;
        /** The translation key of the name, or null for a stat about something. */
        private final @Nullable String nameKey;
        /** How the value changes over time. */
        private final StatKind kind;
        /** What the stat is about, or null for a general stat. */
        private final @Nullable StatAbout<?> about;
        /** Gives a player's value for an object; a general stat ignores the object. */
        private final ToLongBiFunction<ServerPlayer, Object> value;

        /**
         * Starts a stat with the default format and no icon. {@link StatDefinition#general} and {@link StatDefinition#about} check the arguments.
         *
         * @param id the stat's ID
         * @param nameKey the translation key of the name, or null for a stat about something
         * @param typeKey the translation key of the type, or null without one
         * @param kind how the value changes over time
         * @param about what the stat is about, or null for a general stat
         * @param value gives a player's value for an object; a general stat ignores the object
         */
        private Builder(Identifier id, @Nullable String nameKey, @Nullable String typeKey, StatKind kind, @Nullable StatAbout<?> about, ToLongBiFunction<ServerPlayer, Object> value) {
            this.typeKey = typeKey;
            this.format = StatFormat.number();
            this.icon = null;
            this.id = id;
            this.nameKey = nameKey;
            this.kind = kind;
            this.about = about;
            this.value = value;
        }

        /**
         * Sets the type of a general stat by its whole translation key, for a key of another pattern than {@link #type} builds. It replaces a type set earlier.
         *
         * @param typeKey the translation key of the type
         * @return this builder
         * @throws IllegalStateException for a stat about something, whose type is already given
         * @throws IllegalArgumentException when the key breaks a limit, see {@link StatDefinition#MAX_KEY_LENGTH}
         */
        public Builder typeKey(String typeKey) {
            if (about != null) {
                throw new IllegalStateException("Stat " + id + ": a type can only be set for a general stat, this one got its type in about(...)");
            }
            checkTranslationKey(id, typeKey);
            this.typeKey = typeKey;
            return this;
        }

        /**
         * Sets the type of a general stat, for a mod that measures the same of several things: "Wizards: Reputation" and "Thieves: Reputation" share the type "Reputation". It replaces a type set
         * earlier.
         *
         * @param path the last part of the type's translation key: {@code reputation} stands for {@code stat_type.<namespace>.reputation}, with the namespace of the stat's ID
         * @return this builder
         * @throws IllegalStateException for a stat about something, whose type is already given
         * @throws net.minecraft.IdentifierException when the path holds a character an ID does not allow
         * @throws IllegalArgumentException when the built key is too long, see {@link StatDefinition#MAX_KEY_LENGTH}
         */
        public Builder type(String path) {
            return typeKey(id.withPath(path).toLanguageKey("stat_type"));
        }

        /**
         * Sets how the values are written.
         *
         * @param format the format
         * @return this builder
         * @throws IllegalArgumentException when the key of the format's unit breaks a limit, see {@link StatDefinition#MAX_KEY_LENGTH}
         */
        public Builder format(StatFormat format) {
            String unitKey = format.unitKeyFor(id.getNamespace());
            if (unitKey != null) {
                checkTranslationKey(id, unitKey);
            }
            this.format = format;
            return this;
        }

        /**
         * Sets the item drawn as the stat's icon, for a general stat or one about mobs.
         *
         * @param icon the item, or a block that has one
         * @return this builder
         * @throws IllegalStateException for a stat about items or blocks, which shows those
         * @throws IllegalArgumentException for air, for a block without an item, and when the item's ID is longer than {@link StatDefinition#MAX_ID_LENGTH}
         */
        public Builder icon(ItemLike icon) {
            if (about != null && (about.sort() == Sort.ITEM || about.sort() == Sort.BLOCK)) {
                throw new IllegalStateException("Stat " + id + ": a stat about an item or a block shows that one and takes no other icon");
            }
            // A block without an item, such as fire, gives air here
            Item item = icon.asItem();
            if (item == Items.AIR) {
                throw new IllegalArgumentException("Stat " + id + ": " + icon + " cannot be the icon, it is air or a block without an item");
            }
            checkId(id, BuiltInRegistries.ITEM.getKey(item));
            this.icon = item;
            return this;
        }

        /**
         * Makes the stat.
         *
         * @return the stat
         */
        public StatDefinition build() {
            return new StatDefinition(this);
        }
    }
}
