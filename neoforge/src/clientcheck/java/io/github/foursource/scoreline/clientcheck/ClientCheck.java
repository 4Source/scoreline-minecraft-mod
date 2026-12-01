package io.github.foursource.scoreline.clientcheck;

import java.io.File;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.foursource.scoreline.Constants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The client side of the client startup check ({@code scripts/client-check.sh}): joins the server given by {@code --quickPlayMultiplayer}, holds TAB, takes a screenshot of the list and quits the
 * game. It acts only when the system property {@value #STEP_PROPERTY} names a step, which only the {@code clientCheck} run sets; in every other run it does nothing.
 * <p>
 * A small state machine driven by client ticks. It logs one line per step ({@code Scoreline client check: <step> ok}) and a final {@code Scoreline client check: done}; a phase that does not finish
 * within its time limit logs {@code Scoreline client check: <step> failed: <reason>} and ends the game with exit code 1. Whether the screenshot looks right is for a person to judge.
 * <p>
 * The class lives in the {@code clientcheck} source set, so the released jar does not carry it.
 */
@EventBusSubscriber(modid = Constants.MOD_ID, value = Dist.CLIENT)
public final class ClientCheck {
    /** The step to run; set only by the {@code clientCheck} run. */
    static final String STEP_PROPERTY = "scoreline.clientCheck";
    /** The GUI scale the checks use: 854 × 480 at scale 2 is a 427 × 240 GUI, the size the layout tests use. */
    static final int GUI_SCALE = 2;
    /** From the start of the game until the list has all players: loading the game takes long on a software renderer. */
    static final long JOIN_LIMIT_MILLIS = 300_000;
    /** How long TAB is held before the screenshot: the first response arrives, and a long header has started to scroll. */
    static final long HOLD_MILLIS = 3_000;
    /** How long writing the screenshot may take. */
    static final long SAVE_LIMIT_MILLIS = 20_000;

    private static final Logger LOG = LoggerFactory.getLogger(Constants.MOD_ID + ".clientcheck");
    private static final String PREFIX = "Scoreline client check: ";

    /** The steps of the check; each joins its own server. */
    enum Step {
        /** A vanilla server: the list without stat columns. */
        VANILLA("vanilla", 1),
        /** A server with Scoreline and one mock player: the list with stat columns. */
        MODDED("modded", 2),
        /** A server with Scoreline, 4 mock players, a number objective with a heading and 1 spectator: the objective column beside the stat columns. */
        MODDED_OBJECTIVE("modded-objective", 5),
        /** A server with Scoreline and 45 mock players: 19 players, "+26 more" and a scrolling header. */
        MODDED_MANY("modded-many", 46);

        /** The name the script passes, and the screenshot's file name. */
        final String id;
        /** The players the list must hold before the screenshot: the check's own player and the server's mock players. */
        final int players;

        Step(String id, int players) {
            this.id = id;
            this.players = players;
        }
    }

    /** Where the check stands. */
    private enum Phase {
        /** Waiting until the world is joined and the list holds every player. */
        JOINING,
        /** TAB is held until {@link #HOLD_MILLIS} have passed. */
        HOLDING,
        /** The screenshot is being written; TAB stays held, so a later frame cannot differ. */
        SAVING,
        /** Done or failed; the game is quitting. */
        FINISHED
    }

    private final Minecraft minecraft;
    private final Step step;
    private final long startMillis;
    /** Set by the screenshot's callback, which runs on another thread once the file is written. */
    private final AtomicBoolean saved = new AtomicBoolean();
    private Phase phase = Phase.JOINING;
    /** When the current phase began. */
    private long phaseStartMillis;

    private ClientCheck(Minecraft minecraft, Step step, long nowMillis) {
        this.minecraft = minecraft;
        this.step = step;
        this.startMillis = nowMillis;
    }

    /**
     * Starts the check if the run names a step. The options are set here, before the first screen is chosen: the accessibility screen of a fresh game directory would otherwise stop the quick play
     * join, and a game that pauses when its window loses focus would cover the list with the pause menu.
     *
     * @param event the client setup event on the mod bus
     */
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        String id = System.getProperty(STEP_PROPERTY);
        if (id == null) {
            return;
        }
        event.enqueueWork(() -> {
            Step step = Arrays.stream(Step.values()).filter(candidate -> candidate.id.equals(id)).findFirst().orElse(null);
            if (step == null) {
                LOG.error("{}{} failed: unknown step", PREFIX, id);
                System.exit(1);
            }
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.options.onboardAccessibility = false;
            minecraft.options.pauseOnLostFocus = false;
            minecraft.options.guiScale().set(GUI_SCALE);
            minecraft.resizeGui();

            ClientCheck check = new ClientCheck(minecraft, step, Util.getMillis());
            new File(minecraft.gameDirectory, Screenshot.SCREENSHOT_DIR + "/" + check.screenshotName()).delete();
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, tickEvent -> check.tick(Util.getMillis()));
            LOG.info("{}{} started", PREFIX, step.id);
        });
    }

    /**
     * Moves the check on by one client tick.
     *
     * @param nowMillis the current time
     */
    private void tick(long nowMillis) {
        switch (phase) {
        case JOINING -> {
            if (minecraft.gui.screen() instanceof DisconnectedScreen) {
                // Refused or dropped, for example by a white-list; the reason is in the server's log
                fail("the server refused or dropped the connection");
            }
            else if (hasJoinedWithAllPlayers()) {
                LOG.info("{}{} joined; GUI {} x {}", PREFIX, step.id, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
                enter(Phase.HOLDING, nowMillis);
            }
            else if (nowMillis - startMillis > JOIN_LIMIT_MILLIS) {
                fail("the list did not hold " + step.players + " players within " + JOIN_LIMIT_MILLIS / 1000 + " s");
            }
        }
        case HOLDING -> {
            showListOnly();
            if (nowMillis - phaseStartMillis >= HOLD_MILLIS) {
                Screenshot.grab(minecraft.gameDirectory, screenshotName(), minecraft.gameRenderer.mainRenderTarget(), 1, message -> saved.set(true));
                enter(Phase.SAVING, nowMillis);
            }
        }
        case SAVING -> {
            showListOnly();
            if (saved.get()) {
                finish();
            }
            else if (nowMillis - phaseStartMillis > SAVE_LIMIT_MILLIS) {
                fail("the screenshot was not written within " + SAVE_LIMIT_MILLIS / 1000 + " s");
            }
        }
        case FINISHED -> {
            // the game is quitting
        }
        }
    }

    /**
     * Holds TAB and removes every toast, so the screenshot shows the list uncovered. Called every tick: the game sets the keys from the physical keyboard again when the window gains focus, and toasts
     * keep coming, such as "Chat messages can't be verified" on every join of a server that does not enforce secure chat, which an offline server does not.
     */
    private void showListOnly() {
        minecraft.options.keyPlayerList.setDown(true);
        minecraft.gui.toastManager().clear();
    }

    private boolean hasJoinedWithAllPlayers() {
        ClientPacketListener connection = minecraft.getConnection();
        return minecraft.player != null && connection != null && minecraft.gui.screen() == null && connection.getListedOnlinePlayers().size() >= step.players;
    }

    private void enter(Phase next, long nowMillis) {
        phase = next;
        phaseStartMillis = nowMillis;
    }

    private String screenshotName() {
        return step.id + ".png";
    }

    /**
     * Checks that the screenshot exists, releases TAB, leaves the server and quits the game.
     */
    private void finish() {
        phase = Phase.FINISHED;
        minecraft.options.keyPlayerList.setDown(false);
        File screenshot = new File(minecraft.gameDirectory, Screenshot.SCREENSHOT_DIR + "/" + screenshotName());
        if (!screenshot.isFile()) {
            fail("no screenshot at " + screenshot);
            return;
        }
        LOG.info("{}{} ok", PREFIX, step.id);
        // Leaving tells the screenshot server that the check is done with it
        minecraft.disconnectFromWorld(Component.literal("Scoreline client check done"));
        LOG.info("{}done", PREFIX);
        minecraft.stop();
    }

    private void fail(String reason) {
        phase = Phase.FINISHED;
        LOG.error("{}{} failed: {}", PREFIX, step.id, reason);
        System.exit(1);
    }
}
