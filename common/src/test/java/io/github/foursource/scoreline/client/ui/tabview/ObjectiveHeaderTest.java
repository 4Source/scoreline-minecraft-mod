package io.github.foursource.scoreline.client.ui.tabview;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

public class ObjectiveHeaderTest {
    /** Fills vanilla's registries, which the scoreboard's criteria need; takes several seconds, once per JVM. */
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** An objective {@code kills} with the given display name, on a scoreboard of its own, as the command adds it. */
    private static Objective kills(Component displayName) {
        return new Scoreboard().addObjective("kills", ObjectiveCriteria.DUMMY, displayName, ObjectiveCriteria.RenderType.INTEGER, false, null);
    }

    /**
     * Bug: the internal name shown as a heading, or a set display name ignored
     */
    @Test
    void t335_headingOnlyWhenDisplayNameSet() {
        Component displayName = Component.literal("Kills");

        assertAll(() -> assertNull(ObjectiveHeader.textOf(kills(Component.literal("kills"))), "no display name"),
                () -> assertSame(displayName, ObjectiveHeader.textOf(kills(displayName)), "display name Kills"));
    }

    /**
     * Bug: a heading dropped because only the text is compared
     */
    @Test
    void t336_styledInternalNameIsAHeading() {
        Component gold = Component.literal("kills").withStyle(ChatFormatting.GOLD);

        // Unstyled and equal to the internal name: cannot be told apart from no display name
        assertAll(() -> assertSame(gold, ObjectiveHeader.textOf(kills(gold)), "kills in gold"), () -> assertNull(ObjectiveHeader.textOf(kills(Component.literal("kills"))), "kills without style"));
    }

    /**
     * Bug: a blank heading that still reserves a header row
     */
    @Test
    void t337_blankDisplayNameIsNoHeading() {
        assertAll(() -> assertNull(ObjectiveHeader.textOf(kills(Component.literal(""))), "empty"), () -> assertNull(ObjectiveHeader.textOf(kills(Component.literal("   "))), "spaces"));
    }
}
