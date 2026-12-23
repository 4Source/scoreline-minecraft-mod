package io.github.foursource.scoreline;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;

/**
 * Fills tags of one registry while it is open, as loading a data pack does, because a unit test loads none. The registries are shared by every test of a JVM, so {@link #close()} puts the old tags
 * back.
 *
 * @param <T> what the registry holds, for example items
 */
public final class RegistryTags<T> implements AutoCloseable {
    /** The registry whose tags are changed. */
    private final Registry<T> registry;
    /** The registry's tags before the first change. */
    private final Map<TagKey<T>, List<Holder<T>>> before;

    /**
     * Remembers the registry's tags.
     *
     * @param registry the registry
     */
    private RegistryTags(Registry<T> registry) {
        this.registry = registry;
        before = registry.getTags().collect(Collectors.toMap(tag -> tag.key(), tag -> tag.stream().toList()));
    }

    /**
     * Starts changing a registry's tags; nothing is changed yet.
     *
     * @param <T> what the registry holds
     * @param registry the registry, already filled by the game's bootstrap
     * @return the open change; close it with try-with-resources
     */
    public static <T> RegistryTags<T> of(Registry<T> registry) {
        return new RegistryTags<>(registry);
    }

    /**
     * Gives one tag its members, as a {@code /reload} would. Every other tag goes back to what it was before this object changed anything.
     *
     * @param tag the tag
     * @param members its members, in the tag's order
     * @return this, so that a test can fill a tag where it opens the change
     */
    @SafeVarargs
    public final RegistryTags<T> fill(TagKey<T> tag, T... members) {
        Map<TagKey<T>, List<Holder<T>>> tags = new HashMap<>(before);
        tags.put(tag, Stream.of(members).map(registry::wrapAsHolder).toList());
        load(tags);
        return this;
    }

    /** Puts the old tags back. */
    @Override
    public void close() {
        load(before);
    }

    /**
     * Replaces every tag of the registry.
     *
     * @param tags the new tags
     */
    private void load(Map<TagKey<T>, List<Holder<T>>> tags) {
        registry.prepareTagReload(new TagLoader.LoadResult<>(registry.key(), tags)).apply();
    }
}
