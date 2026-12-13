package io.github.foursource.scoreline.clientcheck;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.foursource.scoreline.Constants;
import io.github.foursource.scoreline.client.TimeFormat;
import io.github.foursource.scoreline.client.ui.settings.DocsLinks;
import io.github.foursource.scoreline.client.ui.settings.SettingEntry;
import io.github.foursource.scoreline.client.ui.settings.SettingsCategory;
import io.github.foursource.scoreline.client.ui.settings.SettingsScreen;
import io.github.foursource.scoreline.client.ui.settings.SettingsScreenState;
import io.github.foursource.scoreline.client.ui.text.StatCatalog;
import io.github.foursource.scoreline.settings.Setting;
import io.github.foursource.scoreline.settings.Setting.BooleanSetting;
import io.github.foursource.scoreline.settings.Setting.EnumSetting;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.ModLoadingIssue;
import net.neoforged.fml.i18n.FMLTranslations;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.config.NeoForgeClientConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.locating.IModFile;

/**
 * The client side of the client startup check ({@code scripts/client-check.sh}): joins the server given by {@code --quickPlayMultiplayer}, holds TAB, takes a screenshot of the list and quits the
 * game. The step {@code settings} instead opens the world given by {@code --quickPlaySingleplayer}, opens Scoreline's settings screen and takes a screenshot of each of its tabs, the Server tab
 * included, which only a game that runs its own server shows; then a screen of made-up settings, longer than the window, at the top, scrolled, and scrolled in a window too narrow for the description
 * panel. It acts only when the system property {@value #STEP_PROPERTY} names a step, which only the {@code clientCheck} run sets; in every other run it does nothing.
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
    /** How long a settings tab is shown before its screenshot, so it is drawn at least once. */
    static final long TAB_SHOW_MILLIS = 1_000;
    /** How long writing the screenshot may take. */
    static final long SAVE_LIMIT_MILLIS = 20_000;
    /** The tabs of the settings screen in the step's singleplayer world: General and Server. */
    static final int SETTINGS_TABS = 2;
    /** The screenshots of the step {@code settings}: one per real tab, then the made-up list at the top, scrolled, and scrolled in a narrow window without the panel. */
    static final int SETTINGS_SHOTS = SETTINGS_TABS + 3;
    /** The made-up settings, far more than a 240-pixel high window shows. */
    static final int MADE_UP_SETTINGS = 30;
    /** The mouse wheel's notches that scroll the made-up list to about its middle; vanilla moves a list by half a row per notch. */
    static final int SCROLL_NOTCHES = 24;
    /**
     * The window's width for the last screenshot: at GUI scale 2 a 350-pixel wide GUI, too narrow for the description panel. A larger GUI scale would not do: the game keeps the GUI at least 320 ×
     * 240, so a 480-pixel high window allows no more than 2.
     */
    static final int NARROW_WINDOW_WIDTH = 700;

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
        /** A server with Scoreline and 45 mock players: 20 of them, the scroll bar and a scrolling header. */
        MODDED_MANY("modded-many", 46),
        /** A singleplayer world: the settings screen, one screenshot per tab ({@code settings-<n>.png}, from 1). */
        SETTINGS("settings", 1);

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
        /** A settings tab is selected and shown until {@link #TAB_SHOW_MILLIS} have passed. */
        SHOWING_TAB,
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
    /** The settings screen, once the step {@code settings} has opened it. */
    private SettingsScreen settingsScreen;
    /** The settings screenshot being taken, from 1. */
    private int settingsShot;
    /** Whether the mod loading warnings were checked; they are complete once the loading overlay is gone. */
    private boolean hasCheckedLoadWarnings;

    private ClientCheck(Minecraft minecraft, Step step, long nowMillis) {
        this.minecraft = minecraft;
        this.step = step;
        this.startMillis = nowMillis;
    }

    /**
     * Starts the check if the run names a step. The options are set here, before the first screen is chosen: the accessibility screen of a fresh game directory or NeoForge's screen of mod loading
     * warnings would otherwise stop the quick play join, and a game that pauses when its window loses focus would cover the list with the pause menu.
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
            // The check reads the warnings itself (checkLoadWarnings), and they stay in the log
            NeoForgeClientConfig.INSTANCE.showLoadWarnings.set(false);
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
        if (!hasCheckedLoadWarnings && minecraft.gui.overlay() == null) {
            hasCheckedLoadWarnings = true;
            checkLoadWarnings();
        }
        switch (phase) {
        case JOINING -> {
            if (minecraft.gui.screen() instanceof DisconnectedScreen) {
                // Refused or dropped, for example by a white-list; the reason is in the server's log
                fail("the server refused or dropped the connection");
            }
            else if (hasJoinedWithAllPlayers()) {
                LOG.info("{}{} joined; GUI {} x {}", PREFIX, step.id, minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
                if (step == Step.SETTINGS) {
                    openSettings(nowMillis);
                }
                else {
                    enter(Phase.HOLDING, nowMillis);
                }
            }
            else if (nowMillis - startMillis > JOIN_LIMIT_MILLIS) {
                fail("the list did not hold " + step.players + " players within " + JOIN_LIMIT_MILLIS / 1000 + " s");
            }
        }
        case HOLDING -> {
            showListOnly();
            if (nowMillis - phaseStartMillis >= HOLD_MILLIS) {
                grab(nowMillis);
            }
        }
        case SHOWING_TAB -> {
            minecraft.gui.toastManager().clear();
            if (minecraft.gui.screen() != settingsScreen) {
                fail("the settings screen closed");
            }
            else if (nowMillis - phaseStartMillis >= TAB_SHOW_MILLIS) {
                grab(nowMillis);
            }
        }
        case SAVING -> {
            showListOnly();
            if (saved.get()) {
                if (step == Step.SETTINGS && settingsShot < SETTINGS_SHOTS) {
                    prepareSettingsShot(settingsShot + 1, nowMillis);
                }
                else {
                    finish();
                }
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
     * Fails on a mod loading warning about Scoreline, which a player would see as a screen at every start; other mods' warnings are logged for the result, since Scoreline cannot fix them.
     */
    private void checkLoadWarnings() {
        List<String> scorelineWarnings = new ArrayList<>();
        for (ModLoadingIssue warning : ModLoader.getLoadingWarnings()) {
            String text = FMLTranslations.translateIssueEnglish(warning).replace('\n', ' ');
            if (isAboutScoreline(warning)) {
                scorelineWarnings.add(text);
            }
            else {
                LOG.info("{}other mod's load warning: {}", PREFIX, text);
            }
        }
        if (!scorelineWarnings.isEmpty()) {
            fail("mod loading warning about Scoreline: " + String.join("; ", scorelineWarnings));
        }
    }

    private static boolean isAboutScoreline(ModLoadingIssue issue) {
        IModInfo mod = issue.affectedMod();
        IModFile file = issue.affectedModFile();
        return (mod != null && mod.getModId().equals(Constants.MOD_ID)) || (file != null && file.getModInfos().stream().anyMatch(info -> info.getModId().equals(Constants.MOD_ID)));
    }

    /**
     * Opens Scoreline's settings screen the way the mod list's Config button does, and shows its first tab.
     *
     * @param nowMillis the current time
     */
    private void openSettings(long nowMillis) {
        ModContainer container = ModList.get().getModContainerById(Constants.MOD_ID).orElseThrow();
        IConfigScreenFactory factory = IConfigScreenFactory.getForMod(container.getModInfo()).orElse(null);
        if (factory == null) {
            fail("Scoreline registered no config screen");
            return;
        }
        Screen screen = factory.createScreen(container, null);
        if (!(screen instanceof SettingsScreen settings)) {
            fail("the config screen is a " + screen.getClass().getName() + ", not Scoreline's SettingsScreen");
            return;
        }
        // Setting the screen runs its init, which builds the tab bar
        minecraft.gui.setScreen(settings);
        settingsScreen = settings;
        LOG.info("{}{}: the settings screen has {} tabs", PREFIX, step.id, settings.tabCount());
        // The check's world runs in this game, so the screen shows General and Server
        if (settings.tabCount() != SETTINGS_TABS) {
            fail("the settings screen has " + settings.tabCount() + " tabs, not " + SETTINGS_TABS);
            return;
        }
        prepareSettingsShot(1, nowMillis);
    }

    /**
     * Readies a screenshot of the step {@code settings}: a real tab, then the made-up list at the top, scrolled, and scrolled in the narrow window. The screenshot follows once the screen has been
     * shown.
     *
     * @param shot the screenshot's number, from 1
     * @param nowMillis the current time
     */
    private void prepareSettingsShot(int shot, long nowMillis) {
        settingsShot = shot;
        if (shot <= SETTINGS_TABS) {
            settingsScreen.selectTab(shot - 1);
        }
        else if (shot == SETTINGS_TABS + 1) {
            settingsScreen = madeUpSettingsScreen();
            minecraft.gui.setScreen(settingsScreen);
        }
        else if (shot < SETTINGS_SHOTS) {
            scrollList(SCROLL_NOTCHES);
        }
        else {
            // The window takes the new size while the game polls its events; the list keeps its scroll position
            minecraft.getWindow().setWindowed(NARROW_WINDOW_WIDTH, minecraft.getWindow().getScreenHeight());
        }
        enter(Phase.SHOWING_TAB, nowMillis);
    }

    /**
     * Turns the mouse wheel over the settings list.
     *
     * @param notches how far down; negative scrolls up
     */
    private void scrollList(int notches) {
        int guiWidth = minecraft.getWindow().getGuiScaledWidth();
        int guiHeight = minecraft.getWindow().getGuiScaledHeight();
        // A point left of the middle and a little below it lies on the list in every layout, with or without the panel
        settingsScreen.mouseScrolled(guiWidth / 4.0, guiHeight * 0.6, 0, -notches);
    }

    /**
     * A settings screen of one tab with {@link #MADE_UP_SETTINGS} settings of all three kinds, the second with a name too long for its room. Their texts come from the {@code scorelinecheck} language
     * file of this source set. Changes are kept in memory only.
     *
     * @return the screen, not yet shown
     */
    private SettingsScreen madeUpSettingsScreen() {
        Map<String, Object> values = new HashMap<>();
        List<SettingEntry<?>> entries = new ArrayList<>();
        for (int i = 1; i <= MADE_UP_SETTINGS; i++) {
            String key = "check" + i;
            Setting<?> setting = switch (i % 3) {
            case 0 -> new IntegerSetting(key, 1_000, 50, 60_000, 50, "scoreline.unit.milliseconds", "v0.5");
            case 1 -> new BooleanSetting(key, i % 2 == 0, "v0.5");
            default -> new EnumSetting<>(key, TimeFormat.class, TimeFormat.LABELED, "v0.5");
            };
            entries.add(entry(setting, values));
        }
        // Save writes the changes into the map, as a config file would hold them
        SettingsCategory category = new SettingsCategory("scorelinecheck.category", "players/configuration", entries, changes -> changes.forEach((setting, value) -> values.put(setting.key(), value)));
        return new SettingsScreen(null, new SettingsScreenState(List.of(category), I18n::get), DocsLinks.SITE + "latest/", new StatCatalog(LOG::warn));
    }

    /**
     * A made-up setting's entry, its value held in a map.
     *
     * @param setting the setting
     * @param values the values of the changed settings, by key
     * @param <T> the setting's value type
     * @return the entry, reading the setting's default until it is changed
     */
    private static <T> SettingEntry<T> entry(Setting<T> setting, Map<String, Object> values) {
        return new SettingEntry<>(setting, () -> valueOf(setting, values));
    }

    /**
     * A made-up setting's value.
     *
     * @param setting the setting
     * @param values the values of the changed settings, by key; each was put there by the tab's save, which gets each setting's value in the setting's own type
     * @param <T> the setting's value type
     * @return the changed value, else the default
     */
    @SuppressWarnings("unchecked")
    private static <T> T valueOf(Setting<T> setting, Map<String, Object> values) {
        return (T) values.getOrDefault(setting.key(), setting.defaultValue());
    }

    /**
     * Starts writing the current screenshot; {@link Phase#SAVING} waits for it.
     *
     * @param nowMillis the current time
     */
    private void grab(long nowMillis) {
        saved.set(false);
        Screenshot.grab(minecraft.gameDirectory, screenshotName(), minecraft.gameRenderer.mainRenderTarget(), 1, message -> saved.set(true));
        enter(Phase.SAVING, nowMillis);
    }

    /**
     * Holds TAB and removes every toast, so the screenshot shows the list uncovered. Called every tick: the game sets the keys from the physical keyboard again when the window gains focus, and toasts
     * keep coming, such as "Chat messages can't be verified" on every join of a server that does not enforce secure chat, which an offline server does not.
     */
    private void showListOnly() {
        // The settings step photographs its screen, not the list
        minecraft.options.keyPlayerList.setDown(step != Step.SETTINGS);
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

    /**
     * The current screenshot's file name.
     *
     * @return the step's name, and for the settings step the screenshot's number from 1, with {@code .png}
     */
    private String screenshotName() {
        return step == Step.SETTINGS ? step.id + "-" + settingsShot + ".png" : step.id + ".png";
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
