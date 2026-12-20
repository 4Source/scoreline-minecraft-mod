package io.github.foursource.scoreline.gametest;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.foursource.scoreline.Constants;
import net.minecraft.commands.Commands;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Fills a normal server's player list with mock players, for the client startup check's screenshots ({@code runScreenshotServer}) and for looking at the list by hand ({@code runMockServer}). It acts
 * only when the system property {@value #MOCK_PLAYERS_PROPERTY} names a count; in every other run it does nothing.
 * <p>
 * The players join through {@link MockClient}, so they are in the server's player list and every real client that joins receives them like real players. They never send anything. Each gets different
 * values for the six stats the client startup check shows, so the screenshot shows varied values. Two more properties add a number objective ({@value #OBJECTIVE_PROPERTY}) and turn the last mock
 * players into spectators ({@value #SPECTATORS_PROPERTY}). Where Example Mod is installed, most of them also complete some of its quests, so its stats have values.
 * <p>
 * Each of these three properties may list several values, separated by commas: the server's stages. When a real player leaves, the server moves on to the next stage, and after the last one it stops,
 * so the check's script needs neither a server per screenshot nor a console to stop it. With {@value #KEEP_RUNNING_PROPERTY} it stays at its first stage and keeps running.
 * <p>
 * The class lives in the {@code gametest} source set, so the released jar does not carry it.
 */
@EventBusSubscriber(modid = Constants.MOD_ID)
public final class MockPlayerServer {
    /** The number of mock players, for each stage at least as many as for the one before; set only by the runs {@code screenshotServer} and {@code mockServer}. */
    static final String MOCK_PLAYERS_PROPERTY = "scoreline.mockPlayers";
    /** {@code true}: a number objective "Kills" in the list slot, with a score for each mock player. */
    static final String OBJECTIVE_PROPERTY = "scoreline.mockObjective";
    /** How many of the mock players, counted from the last, are spectators. */
    static final String SPECTATORS_PROPERTY = "scoreline.mockSpectators";
    /** {@code true}: the server keeps running when a real player leaves, so one can join again. */
    static final String KEEP_RUNNING_PROPERTY = "scoreline.mockKeepRunning";
    /**
     * Names of 3 to 10 characters, so both stat columns keep their normal width at a 427 × 240 GUI (see the client startup check). Unique, and valid player names.
     */
    private static final List<String> NAMES = List.of("Ada", "Bob", "Cleo", "Dimitri", "Elif", "Fynn", "Greta", "Hiroshi", "Ines", "Jonas", "Kofi", "Lena", "Mateo", "Nadia", "Oskar", "Priya", "Quinn",
            "Rosa", "Sven", "Tariq", "Uma", "Viktor", "Wanda", "Xiaoling", "Yusuf", "Zoe", "Amara", "Bjorn", "Carmen", "Dario", "Emeka", "Freya", "Gustavo", "Hana", "Ivan", "Jasmine", "Kenji",
            "Lucia", "Malik", "Nora", "Olu", "Pavel", "Konstantin", "Maximilian", "Tomasz");
    /** How many of Example Mod's quests the mock players complete, in turn. Every third completes none and so has no balance; the first completes some, for a list with a single mock player. */
    private static final List<Integer> QUESTS = List.of(4, 8, 0);
    /** Ticks between two emptyings of the mock connections' queues: what the server sends them is never read. */
    private static final int RELEASE_INTERVAL_TICKS = 20;
    /** Ticks in a minute, for the play times. */
    private static final int TICKS_PER_MINUTE = 1200;

    private static final Logger LOG = LoggerFactory.getLogger(Constants.MOD_ID + ".mockplayers");

    /** The mock players of this server; empty unless the property is set. */
    private static final List<MockClient> CLIENTS = new ArrayList<>();
    /** The current stage, from 0. */
    private static int stage;
    /** Whether a real player left, so the next tick moves on; not done in the logout event, while the server is still removing the player. */
    private static boolean isNextStageDue;

    private MockPlayerServer() {}

    /**
     * Logs the first stage's mock players in once the server has started.
     *
     * @param event the server's started event on the game bus
     */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (System.getProperty(MOCK_PLAYERS_PROPERTY) != null) {
            showStage(event.getServer());
        }
    }

    /**
     * Brings the list to the current stage: logs in the mock players that are missing, sets every game mode, and shows or hides the objective.
     *
     * @param server the running server
     */
    private static void showStage(MinecraftServer server) {
        int count = Integer.parseInt(stageValue(MOCK_PLAYERS_PROPERTY, "0"));
        int spectators = Integer.parseInt(stageValue(SPECTATORS_PROPERTY, "0"));
        if (count < CLIENTS.size()) {
            throw new IllegalStateException(MOCK_PLAYERS_PROPERTY + " goes down from " + CLIENTS.size() + " to " + count + ", but mock players never leave");
        }
        if (count > NAMES.size()) {
            throw new IllegalStateException(MOCK_PLAYERS_PROPERTY + " is " + count + ", but there are only " + NAMES.size() + " names");
        }
        for (int i = CLIENTS.size(); i < count; i++) {
            String name = NAMES.get(i);
            // Offline-mode UUIDs from the name, as the server gives them to players without an account
            GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)), name);
            MockClient client = MockClient.join(server.overworld(), profile, MockClient.Kind.MODDED, ClientInformation.createDefault());
            ServerPlayer player = client.player();
            // Varied values: hours and minutes of play, a few deaths, up to some kilometres walked
            player.getStats().setValue(player, Stats.CUSTOM.get(Stats.PLAY_TIME), (i * 97 + 13) % 600 * TICKS_PER_MINUTE);
            player.getStats().setValue(player, Stats.CUSTOM.get(Stats.DEATHS), i * 7 % 23);
            player.getStats().setValue(player, Stats.CUSTOM.get(Stats.WALK_ONE_CM), (i * 7_919 + 431) % 10_000 * 100);
            player.getStats().setValue(player, Stats.CUSTOM.get(Stats.JUMP), (i * 613 + 57) % 5_000);
            player.getStats().setValue(player, Stats.BLOCK_MINED.get(Blocks.DIAMOND_ORE), i * 11 % 37);
            player.getStats().setValue(player, Stats.ENTITY_KILLED.get(EntityTypes.ZOMBIE), i * 29 % 211);
            completeQuests(player, QUESTS.get(i % QUESTS.size()));
            CLIENTS.add(client);
        }
        for (int i = 0; i < count; i++) {
            // Also back to the normal mode: a spectator of the stage before may be none now
            CLIENTS.get(i).player().setGameMode(i >= count - spectators ? GameType.SPECTATOR : server.getDefaultGameType());
        }
        if (Boolean.parseBoolean(stageValue(OBJECTIVE_PROPERTY, "false"))) {
            showKills(server);
        }
        else {
            server.getScoreboard().setDisplayObjective(DisplaySlot.LIST, null);
        }
        if (count > 0) {
            // scripts/client-check.sh waits for this line before it starts the client
            LOG.info("{} mock players joined", count);
        }
    }

    /**
     * Completes quests with Example Mod's command, as if the player had typed it. Does nothing on a server without that mod.
     *
     * @param player the player
     * @param count how many quests to complete
     */
    private static void completeQuests(ServerPlayer player, int count) {
        Commands commands = player.level().getServer().getCommands();
        if (commands.getDispatcher().getRoot().getChild("examplemod") == null) {
            return;
        }
        for (int i = 0; i < count; i++) {
            commands.performPrefixedCommand(player.createCommandSourceStack(), "/examplemod complete_quest");
        }
    }

    /**
     * A property's value for the current stage.
     *
     * @param property the property, its values separated by commas
     * @param absent the value of a stage the property does not name
     * @return the value, without spaces around it
     */
    private static String stageValue(String property, String absent) {
        String[] values = System.getProperty(property, "").split(",");
        return stage < values.length && !values[stage].isBlank() ? values[stage].strip() : absent;
    }

    /**
     * Shows a number objective in the list, as {@code /scoreboard objectives add kills playerKillCount "Kills"} and {@code /scoreboard objectives setdisplay list kills} would. It has a display name
     * of its own, so the list shows it as the objective column's heading. Each mock player gets a score; the real client's player gets none, as a player who never killed.
     *
     * @param server the started server
     */
    private static void showKills(MinecraftServer server) {
        ServerScoreboard scoreboard = server.getScoreboard();
        Objective kills = scoreboard.addObjective("kills", ObjectiveCriteria.KILL_COUNT_PLAYERS, Component.literal("Kills"), ObjectiveCriteria.RenderType.INTEGER, true, null);
        scoreboard.setDisplayObjective(DisplaySlot.LIST, kills);
        for (int i = 0; i < CLIENTS.size(); i++) {
            scoreboard.getOrCreatePlayerScore(CLIENTS.get(i).player(), kills).set(i * 5 % 17);
        }
    }

    /**
     * Moves on to the next stage once a real player has left, or stops the server after the last one; and empties the mock connections' queues now and then, so the packets the server sends them do
     * not pile up.
     *
     * @param event the server's tick event on the game bus
     */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (isNextStageDue) {
            isNextStageDue = false;
            stage++;
            if (stage < System.getProperty(MOCK_PLAYERS_PROPERTY, "").split(",").length) {
                showStage(event.getServer());
            }
            else {
                event.getServer().halt(false);
            }
        }
        if (CLIENTS.isEmpty() || event.getServer().getTickCount() % RELEASE_INTERVAL_TICKS != 0) {
            return;
        }
        for (MockClient client : CLIENTS) {
            client.takeReceivedPayloads(CustomPacketPayload.class);
        }
    }

    /**
     * Ends the stage when a real player leaves: the client startup check is done with it. A server with {@value #KEEP_RUNNING_PROPERTY} stays at its stage.
     *
     * @param event the logout event on the game bus
     */
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (CLIENTS.isEmpty() || Boolean.getBoolean(KEEP_RUNNING_PROPERTY) || CLIENTS.stream().anyMatch(client -> client.player() == event.getEntity())) {
            return;
        }
        isNextStageDue = true;
    }
}
