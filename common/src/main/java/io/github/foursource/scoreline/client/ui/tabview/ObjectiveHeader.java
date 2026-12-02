package io.github.foursource.scoreline.client.ui.tabview;

import org.jspecify.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;

/**
 * Decides whether an objective has a heading above its column in the TAB list: its display name, when the server set one.
 * <p>
 * Without a display name, vanilla's command sets {@code Component.literal(name)}, so a display name equal to that counts as not set. A display name with the same text but a style of its own is not
 * equal to it, and counts as set.
 */
public final class ObjectiveHeader {
    private ObjectiveHeader() {}

    /**
     * The objective's heading.
     *
     * @param objective the objective in the list slot
     * @return its display name, or null when it equals the literal internal name (not set) or its text is blank
     */
    public static @Nullable Component textOf(Objective objective) {
        Component displayName = objective.getDisplayName();
        if (displayName.getString().isBlank()) {
            return null;
        }
        if (displayName.equals(Component.literal(objective.getName()))) {
            return null;
        }
        return displayName;
    }
}
