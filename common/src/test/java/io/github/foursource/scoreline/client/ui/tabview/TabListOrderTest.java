package io.github.foursource.scoreline.client.ui.tabview;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.mojang.authlib.GameProfile;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

public class TabListOrderTest {
    /**
     * A {@link PlayerInfo} that answers the getters of vanilla's order without a running client. The real {@code getTeam} reads {@code Minecraft.getInstance().level}, which is null in a unit test;
     * the game mode is overridden too, so the test does not depend on what {@code setGameMode} does beyond storing it.
     */
    private static final class FakePlayerInfo extends PlayerInfo {
        private static final Scoreboard SCOREBOARD = new Scoreboard();

        private final GameType gameMode;
        private final PlayerTeam team;

        FakePlayerInfo(PlayerEntry<String> player) {
            super(new GameProfile(player.id(), player.profileName()), false);
            setTabListOrder(player.tabListOrder());
            gameMode = player.isSpectator() ? GameType.SPECTATOR : GameType.SURVIVAL;
            team = player.teamName().isEmpty() ? null : new PlayerTeam(SCOREBOARD, player.teamName());
        }

        @Override
        public GameType getGameMode() {
            return gameMode;
        }

        @Override
        public PlayerTeam getTeam() {
            return team;
        }
    }

    /**
     * The entry of a player with the given name as profile and display name, latency 0, health 0 and no number.
     *
     * @param name the profile name, which also derives the UUID
     * @param tabListOrder the order the server set for the list
     * @param isSpectator whether the player is in spectator mode
     * @param teamName the team's name, or {@code ""} without a team
     * @return the entry
     */
    private static PlayerEntry<String> player(String name, int tabListOrder, boolean isSpectator, String teamName) {
        return new PlayerEntry<>(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), tabListOrder, isSpectator, teamName, name, new MeasuredText<>(name, name.length()), 0, 0, null);
    }

    /**
     * Sorts the players with {@link TabListOrder#VANILLA} and returns their names in the sorted order. Each test passes the players in the opposite of the expected order, so a comparator that returns
     * 0 fails instead of passing through the stable sort.
     */
    @SafeVarargs
    private static List<String> sortedNames(PlayerEntry<String>... players) {
        List<PlayerEntry<String>> list = new ArrayList<>(List.of(players));
        list.sort(TabListOrder.VANILLA);
        return list.stream().map(PlayerEntry::profileName).toList();
    }

    /**
     * Bug: ascending instead of descending tab-list order
     */
    @Test
    void t242_higherTabListOrderFirst() {
        assertEquals(List.of("five", "one"), sortedNames(player("one", 1, false, ""), player("five", 5, false, "")));
    }

    /**
     * Bug: spectators not moved last
     */
    @Test
    void t243_spectatorsLast() {
        assertEquals(List.of("b", "a"), sortedNames(player("a", 0, true, ""), player("b", 0, false, "")));
    }

    /**
     * Bug: teams compared in the wrong direction, or no team after teams
     */
    @Test
    void t244_teamNameAscendingAndNoTeamFirst() {
        assertEquals(List.of("b", "a"), sortedNames(player("a", 0, false, "red"), player("b", 0, false, "blue")));
        assertEquals(List.of("b", "a"), sortedNames(player("a", 0, false, "blue"), player("b", 0, false, "")));
    }

    /**
     * Bug: case-sensitive name order
     */
    @Test
    void t245_nameIgnoresCase() {
        assertEquals(List.of("alex", "Bob"), sortedNames(player("Bob", 0, false, ""), player("alex", 0, false, "")));
    }

    /**
     * Bug: spectator rule ranked above the tab-list order
     */
    @Test
    void t246_tabListOrderBeforeSpectatorRule() {
        assertEquals(List.of("spectator", "player"), sortedNames(player("player", 1, false, ""), player("spectator", 9, true, "")));
    }

    /**
     * Bug: a rule that differs from vanilla in a case the single tests do not reach, or vanilla's order changed in a Minecraft update. {@code Integer.MIN_VALUE} catches an order that is reversed
     * instead of negated: vanilla's negation overflows there and lists that player first.
     */
    @Test
    void t282_matchesVanillaComparator() throws ReflectiveOperationException {
        Field field = PlayerTabOverlay.class.getDeclaredField("PLAYER_COMPARATOR");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Comparator<PlayerInfo> vanilla = (Comparator<PlayerInfo>) field.get(null);

        List<PlayerEntry<String>> players = new ArrayList<>();
        for (int tabListOrder : new int[] { Integer.MIN_VALUE, -1, 0, 5, Integer.MAX_VALUE }) {
            for (boolean isSpectator : new boolean[] { false, true }) {
                for (String teamName : List.of("", "blue", "Blue", "red")) {
                    for (String name : List.of("alex", "Bob", "bob")) {
                        players.add(player(name, tabListOrder, isSpectator, teamName));
                    }
                }
            }
        }
        List<PlayerInfo> infos = players.stream().<PlayerInfo>map(FakePlayerInfo::new).toList();

        for (int i = 0; i < players.size(); i++) {
            for (int j = 0; j < players.size(); j++) {
                PlayerEntry<String> a = players.get(i);
                PlayerEntry<String> b = players.get(j);
                assertEquals(Integer.signum(vanilla.compare(infos.get(i), infos.get(j))), Integer.signum(TabListOrder.compareVanilla(a, b)), () -> a + " vs " + b);
            }
        }
    }
}
