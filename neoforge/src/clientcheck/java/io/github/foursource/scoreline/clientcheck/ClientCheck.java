package io.github.foursource.scoreline.clientcheck;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import com.mojang.blaze3d.platform.InputConstants;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.foursource.scoreline.Constants;
import io.github.foursource.scoreline.client.ClientSettings;
import io.github.foursource.scoreline.client.TimeFormat;
import io.github.foursource.scoreline.client.ui.settings.DocsLinks;
import io.github.foursource.scoreline.client.ui.settings.SettingEntry;
import io.github.foursource.scoreline.client.ui.settings.SettingsCategory;
import io.github.foursource.scoreline.client.ui.settings.SettingsScreen;
import io.github.foursource.scoreline.client.ui.settings.SettingsScreenState;
import io.github.foursource.scoreline.client.ui.statpicker.StatPickerScreen;
import io.github.foursource.scoreline.client.ui.tabview.TabViewHook;
import io.github.foursource.scoreline.client.ui.text.StatCatalog;
import io.github.foursource.scoreline.settings.Setting;
import io.github.foursource.scoreline.settings.Setting.BooleanSetting;
import io.github.foursource.scoreline.settings.Setting.EnumSetting;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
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
 * The client side of the client startup check ({@code scripts/client-check.sh}): one game that goes through every {@link Step}. It joins the servers the script started in turn, and on each holds TAB
 * and takes a screenshot of the list; on the first server with Scoreline also one of the stat picker, with the stats of a mod this client lacks. The last step, {@code settings}, creates a
 * singleplayer world, opens Scoreline's settings screen and takes a screenshot of each of its tabs, General with the stat columns' group open and the Server tab included, which only a game that runs
 * its own server shows; then the stat picker for the third column; then a screen of made-up settings, longer than the window, at the top, scrolled, and scrolled in a window too narrow for the
 * description panel. It acts only when the system property {@value #CHECK_PROPERTY} is {@code true}, which only the {@code clientCheck} run sets; in every other run it does nothing.
 * <p>
 * A small state machine driven by client ticks. It logs {@code Scoreline client check: <step> started} and {@code <step> ok} for each step, and a final {@code Scoreline client check: done}; a phase
 * that does not finish within its time limit logs {@code <step> failed: <reason>}, and the check goes on with the next step, so one run shows every result. After a failed step the game ends with exit
 * code 1. Whether the screenshot looks right is for a person to judge.
 * <p>
 * The class lives in the {@code clientcheck} source set, so the released jar does not carry it.
 */
@EventBusSubscriber(modid = Constants.MOD_ID, value = Dist.CLIENT)
public final class ClientCheck {
    /** {@code true}: run the check; set only by the {@code clientCheck} run. */
    static final String CHECK_PROPERTY = "scoreline.clientCheck";
    /** The vanilla server's address, with the port {@code scripts/client-check.sh} gives it. */
    static final String VANILLA_SERVER = "localhost:25601";
    /** The address of the server with Scoreline, with the port {@code scripts/client-check.sh} gives it. */
    static final String MODDED_SERVER = "localhost:25602";
    /** The save folder of the singleplayer world; the script deletes it before each run. */
    static final String WORLD = "scoreline-check";
    /** The GUI scale the checks use: 854 × 480 at scale 2 is a 427 × 240 GUI, the size the layout tests use. */
    static final int GUI_SCALE = 2;
    /** The view distance in chunks: short, because leaving the singleplayer world saves every chunk around the player, which took 20 s at the default. */
    static final int VIEW_DISTANCE = 2;
    /** How long the game may take to the title screen, and each step until the list has all players: loading takes long on a software renderer. */
    static final long JOIN_LIMIT_MILLIS = 300_000;
    /** How long TAB is held before the screenshot: the first response arrives, and a long header has started to scroll. */
    static final long HOLD_MILLIS = 3_000;
    /** How long a settings tab is shown before its screenshot, so it is drawn at least once. */
    static final long TAB_SHOW_MILLIS = 1_000;
    /** How long writing the screenshot may take. */
    static final long SAVE_LIMIT_MILLIS = 20_000;
    /** The tabs of the settings screen in the step's singleplayer world: General and Server. */
    static final int SETTINGS_TABS = 2;
    /** The number of the stat picker's screenshot, after those of the real tabs. */
    static final int PICKER_SHOT = SETTINGS_TABS + 1;
    /** The screenshots of the step {@code settings}: one per real tab, the stat picker, then the made-up list at the top, scrolled, and scrolled in a narrow window without the panel. */
    static final int SETTINGS_SHOTS = PICKER_SHOT + 3;
    /** The name of the stat in the third column, by which its button is found; {@code scripts/client-check.sh} writes the columns into the settings file. */
    static final String THIRD_COLUMN_NAME_KEY = "stat.minecraft.walk_one_cm";
    /** What the step {@code modded} searches the stat picker for: Example Mod's name, which the server's hello gives, so the picker lists the stats of a mod this client lacks. */
    static final String MOD_SEARCH = "Example Mod";
    /** How many rows the list with more players than fit is scrolled, so the scroll bar's handle is away from the top. */
    static final int LIST_SCROLL_ROWS = 5;
    /** The made-up settings, far more than a 240-pixel high window shows. */
    static final int MADE_UP_SETTINGS = 30;
    /** The mouse wheel's notches that scroll the made-up list to about its middle; vanilla moves a list by half a row per notch. */
    static final int SCROLL_NOTCHES = 24;
    /**
     * The window's width for the second screenshot of the step {@code modded-many} and for the last one: at GUI scale 2 a 350-pixel wide GUI, too narrow for six stat columns and for the description
     * panel. A larger GUI scale would not do: the game keeps the GUI at least 320 × 240, so a 480-pixel high window allows no more than 2.
     */
    static final int NARROW_WINDOW_WIDTH = 700;

    private static final Logger LOG = LoggerFactory.getLogger(Constants.MOD_ID + ".clientcheck");
    private static final String PREFIX = "Scoreline client check: ";

    /** The steps of the check, in the order they run. */
    enum Step {
        /** A vanilla server: the list without stat columns. */
        VANILLA("vanilla", 1, VANILLA_SERVER),
        /** The server with Scoreline and one mock player: the list with stat columns, then the stat picker. The server moves on to the next step's mock players when the client leaves. */
        MODDED("modded", 2, MODDED_SERVER),
        /** The same server with 4 mock players, a number objective with a heading and 1 spectator: the objective column beside the stat columns. */
        MODDED_OBJECTIVE("modded-objective", 5, MODDED_SERVER),
        /** The same server with 45 mock players: 20 of them, five rows down, with the scroll bar; then the same in a narrow window, which leaves stat columns out. */
        MODDED_MANY("modded-many", 46, MODDED_SERVER),
        /** A singleplayer world: the settings screen, one screenshot per tab ({@code settings-<n>.png}, from 1). */
        SETTINGS("settings", 1, null);

        /** The name the script looks for in the log, and the screenshot's file name. */
        final String id;
        /** The players the list must hold before the screenshot: the check's own player and the server's mock players. */
        final int players;
        /** The server to join; null for a singleplayer world. */
        final @Nullable String server;

        /**
         * Creates a step.
         *
         * @param id the name in the log and of the screenshot
         * @param players the players the list must hold
         * @param server the server to join; null for a singleplayer world
         */
        Step(String id, int players, @Nullable String server) {
            this.id = id;
            this.players = players;
            this.server = server;
        }
    }

    /** Where the check stands. */
    private enum Phase {
        /** Waiting for the title screen. */
        LOADING,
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
    /** Set by the screenshot's callback, which runs on another thread once the file is written. */
    private final AtomicBoolean saved = new AtomicBoolean();
    private Phase phase = Phase.LOADING;
    /** The running step; the first one while the game loads. */
    private Step step = Step.values()[0];
    /** Whether a step failed, so the game ends with exit code 1. */
    private boolean hasFailed;
    /** When the current phase began. */
    private long phaseStartMillis;
    /** The settings screen, once the step {@code settings} has opened it. */
    private SettingsScreen settingsScreen;
    /** The screen the next screenshot of the step {@code settings} shows: the settings screen or the stat picker. */
    private Screen shownScreen;
    /** Whether the running step has scrolled the list. */
    private boolean hasScrolledList;
    /** Whether the step {@code modded} has moved on from the list to the stat picker, so TAB stays released. */
    private boolean isShowingPicker;
    /** The window's width before the list's screenshot in the narrow window; 0 while the window has its own width. */
    private int normalWindowWidth;
    /** The settings screenshot being taken, from 1. */
    private int settingsShot;
    /** Whether the mod loading warnings were checked; they are complete once the loading overlay is gone. */
    private boolean hasCheckedLoadWarnings;

    /**
     * Creates the check; it waits for the title screen first.
     *
     * @param minecraft the game
     * @param nowMillis the current time
     */
    private ClientCheck(Minecraft minecraft, long nowMillis) {
        this.minecraft = minecraft;
        this.phaseStartMillis = nowMillis;
    }

    /**
     * Starts the check if the run asks for it. The options are set here, before the first screen is chosen: the accessibility screen of a fresh game directory or NeoForge's screen of mod loading
     * warnings would otherwise come before the title screen, and a game that pauses when its window loses focus would cover the list with the pause menu.
     *
     * @param event the client setup event on the mod bus
     */
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        if (!Boolean.getBoolean(CHECK_PROPERTY)) {
            return;
        }
        event.enqueueWork(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            // The check reads the warnings itself (checkLoadWarnings), and they stay in the log
            NeoForgeClientConfig.INSTANCE.showLoadWarnings.set(false);
            minecraft.options.onboardAccessibility = false;
            minecraft.options.pauseOnLostFocus = false;
            minecraft.options.guiScale().set(GUI_SCALE);
            minecraft.options.renderDistance().set(VIEW_DISTANCE);
            minecraft.resizeGui();

            ClientCheck check = new ClientCheck(minecraft, Util.getMillis());
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, tickEvent -> check.tick(Util.getMillis()));
            LOG.info("{}client started", PREFIX);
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
        case LOADING -> {
            if (minecraft.gui.overlay() == null && minecraft.gui.screen() instanceof TitleScreen) {
                begin(step, nowMillis);
            }
            else if (nowMillis - phaseStartMillis > JOIN_LIMIT_MILLIS) {
                fail("the game did not reach the title screen within " + JOIN_LIMIT_MILLIS / 1000 + " s", nowMillis);
            }
        }
        case JOINING -> {
            if (minecraft.gui.screen() instanceof DisconnectedScreen) {
                // Refused or dropped, for example by a white-list; the reason is in the server's log
                fail("the server refused or dropped the connection", nowMillis);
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
            else if (nowMillis - phaseStartMillis > JOIN_LIMIT_MILLIS) {
                fail("the list did not hold " + step.players + " players within " + JOIN_LIMIT_MILLIS / 1000 + " s", nowMillis);
            }
        }
        case HOLDING -> {
            showListOnly();
            if (step == Step.MODDED_MANY && !hasScrolledList) {
                // The list takes the wheel only once it has been drawn, so this may need a few ticks
                hasScrolledList = TabViewHook.onScroll(-LIST_SCROLL_ROWS);
            }
            if (nowMillis - phaseStartMillis >= HOLD_MILLIS) {
                if (step == Step.MODDED_MANY && !hasScrolledList) {
                    fail("the list did not take the mouse wheel", nowMillis);
                }
                else {
                    grab(nowMillis);
                }
            }
        }
        case SHOWING_TAB -> {
            minecraft.gui.toastManager().clear();
            if (minecraft.gui.screen() != shownScreen) {
                fail("the screen of screenshot " + screenshotName() + " closed", nowMillis);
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
                else if (step == Step.MODDED && !isShowingPicker) {
                    preparePickerShot(nowMillis);
                }
                else if (step == Step.MODDED_MANY && normalWindowWidth == 0) {
                    // Six columns fit the normal window; in the narrow one the list leaves some out. TAB stays held, so the list stays scrolled
                    normalWindowWidth = minecraft.getWindow().getScreenWidth();
                    resizeWindow(NARROW_WINDOW_WIDTH);
                    enter(Phase.HOLDING, nowMillis);
                }
                else {
                    finish(nowMillis);
                }
            }
            else if (nowMillis - phaseStartMillis > SAVE_LIMIT_MILLIS) {
                fail("the screenshot was not written within " + SAVE_LIMIT_MILLIS / 1000 + " s", nowMillis);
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
            // Not a step's own failure: the steps still run
            hasFailed = true;
            LOG.error("{}start failed: mod loading warning about Scoreline: {}", PREFIX, String.join("; ", scorelineWarnings));
        }
    }

    private static boolean isAboutScoreline(ModLoadingIssue issue) {
        IModInfo mod = issue.affectedMod();
        IModFile file = issue.affectedModFile();
        return (mod != null && mod.getModId().equals(Constants.MOD_ID)) || (file != null && file.getModInfos().stream().anyMatch(info -> info.getModId().equals(Constants.MOD_ID)));
    }

    /**
     * Starts a step: joins its server, or creates the singleplayer world.
     *
     * @param next the step
     * @param nowMillis the current time
     */
    private void begin(Step next, long nowMillis) {
        step = next;
        hasScrolledList = false;
        isShowingPicker = false;
        LOG.info("{}{} started", PREFIX, step.id);
        // First, so a connection refused at once is noticed in this phase
        enter(Phase.JOINING, nowMillis);
        if (step.server != null) {
            ServerData server = new ServerData(step.id, step.server, ServerData.Type.OTHER);
            ConnectScreen.startConnecting(new TitleScreen(), minecraft, ServerAddress.parseString(step.server), server, false, null);
        }
        else {
            // Peaceful: slimes spawn on flat land, and a killed player would get the death screen in place of the settings
            LevelSettings.DifficultySettings peaceful = new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false);
            LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, peaceful, true, WorldDataConfiguration.DEFAULT);
            minecraft.createWorldOpenFlows().createFreshLevel(WORLD, settings, WorldOptions.testWorldWithRandomSeed(), WorldPresets::createTestWorldDimensions, new TitleScreen());
        }
    }

    /**
     * Leaves the step's world and starts the next step, or quits the game after the last one. Leaving tells the server with Scoreline to move on to the next step's mock players.
     *
     * @param nowMillis the current time
     */
    private void leave(long nowMillis) {
        minecraft.options.keyPlayerList.setDown(false);
        if (normalWindowWidth != 0) {
            resizeWindow(normalWindowWidth);
            normalWindowWidth = 0;
        }
        if (minecraft.level != null) {
            minecraft.disconnectFromWorld(Component.literal("Scoreline client check done"));
        }
        // Also ends a connection attempt that took too long: the game starts no second one while its screen shows
        minecraft.gui.setScreen(new TitleScreen());
        int next = step.ordinal() + 1;
        if (next < Step.values().length) {
            begin(Step.values()[next], nowMillis);
            return;
        }
        phase = Phase.FINISHED;
        LOG.info("{}done", PREFIX);
        if (hasFailed) {
            System.exit(1);
        }
        minecraft.stop();
    }

    /**
     * Opens Scoreline's settings screen the way the mod list's Config button does, and shows its first tab.
     *
     * @param nowMillis the current time
     */
    private void openSettings(long nowMillis) {
        SettingsScreen settings = showSettingsScreen(nowMillis);
        if (settings == null) {
            return;
        }
        LOG.info("{}{}: the settings screen has {} tabs", PREFIX, step.id, settings.tabCount());
        // The check's world runs in this game, so the screen shows General and Server
        if (settings.tabCount() != SETTINGS_TABS) {
            fail("the settings screen has " + settings.tabCount() + " tabs, not " + SETTINGS_TABS, nowMillis);
            return;
        }
        prepareSettingsShot(1, nowMillis);
    }

    /**
     * Creates Scoreline's settings screen the way the mod list's Config button does, and shows it.
     *
     * @param nowMillis the current time
     * @return the screen, also kept in {@link #settingsScreen}; null when the step failed because Scoreline has no such screen
     */
    private @Nullable SettingsScreen showSettingsScreen(long nowMillis) {
        ModContainer container = ModList.get().getModContainerById(Constants.MOD_ID).orElseThrow();
        IConfigScreenFactory factory = IConfigScreenFactory.getForMod(container.getModInfo()).orElse(null);
        if (factory == null) {
            fail("Scoreline registered no config screen", nowMillis);
            return null;
        }
        Screen screen = factory.createScreen(container, null);
        if (!(screen instanceof SettingsScreen settings)) {
            fail("the config screen is a " + screen.getClass().getName() + ", not Scoreline's SettingsScreen", nowMillis);
            return null;
        }
        // Setting the screen runs its init, which builds the tab bar
        minecraft.gui.setScreen(settings);
        settingsScreen = settings;
        return settings;
    }

    /**
     * Readies the step {@code modded}'s screenshot of the stat picker: releases TAB, opens the settings screen, which on a server has the General tab alone, opens the picker for the third column and
     * searches it for Example Mod's name. The screenshot follows once the picker has been shown.
     *
     * @param nowMillis the current time
     */
    private void preparePickerShot(long nowMillis) {
        isShowingPicker = true;
        minecraft.options.keyPlayerList.setDown(false);
        if (showSettingsScreen(nowMillis) == null) {
            return;
        }
        // The group is folded when the screen opens
        if (!press(ClientSettings.STAT_COLUMNS.nameKey())) {
            fail("the General tab has no heading for the stat columns", nowMillis);
            return;
        }
        if (!press(THIRD_COLUMN_NAME_KEY) || !(minecraft.gui.screen() instanceof StatPickerScreen picker)) {
            fail("the third column's button did not open the stat picker", nowMillis);
            return;
        }
        Optional<EditBox> search = picker.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst();
        if (search.isEmpty()) {
            fail("the stat picker has no search field", nowMillis);
            return;
        }
        search.get().setValue(MOD_SEARCH);
        shownScreen = picker;
        enter(Phase.SHOWING_TAB, nowMillis);
    }

    /**
     * Readies a screenshot of the step {@code settings}: a real tab, the stat picker, then the made-up list at the top, scrolled, and scrolled in the narrow window. The screenshot follows once the
     * screen has been shown.
     *
     * @param shot the screenshot's number, from 1
     * @param nowMillis the current time
     */
    private void prepareSettingsShot(int shot, long nowMillis) {
        settingsShot = shot;
        if (shot <= SETTINGS_TABS) {
            settingsScreen.selectTab(shot - 1);
            // The group is folded when the screen opens
            if (shot == 1 && !press(ClientSettings.STAT_COLUMNS.nameKey())) {
                fail("the General tab has no heading for the stat columns", nowMillis);
                return;
            }
        }
        else if (shot == PICKER_SHOT) {
            settingsScreen.selectTab(0);
            if (!press(THIRD_COLUMN_NAME_KEY) || !(minecraft.gui.screen() instanceof StatPickerScreen)) {
                fail("the third column's button did not open the stat picker", nowMillis);
                return;
            }
        }
        else if (shot == PICKER_SHOT + 1) {
            settingsScreen = madeUpSettingsScreen();
            minecraft.gui.setScreen(settingsScreen);
        }
        else if (shot < SETTINGS_SHOTS) {
            scrollList(SCROLL_NOTCHES);
        }
        else {
            // The list keeps its scroll position
            resizeWindow(NARROW_WINDOW_WIDTH);
        }
        shownScreen = minecraft.gui.screen();
        enter(Phase.SHOWING_TAB, nowMillis);
    }

    /**
     * Presses a button of the settings screen, as a click or Enter would.
     *
     * @param textKey the translation key of the button's text
     * @return whether the screen has such a button and it is active
     */
    private boolean press(String textKey) {
        Optional<Button> button = findButton(settingsScreen, I18n.get(textKey)).filter(found -> found.active);
        button.ifPresent(found -> found.onPress(new KeyEvent(InputConstants.KEY_RETURN, 0, 0)));
        return button.isPresent();
    }

    /**
     * Finds a button by its text, also in the rows of a list.
     *
     * @param container the screen, list or row to search
     * @param text the button's text
     * @return the first button with that text; empty if there is none
     */
    private static Optional<Button> findButton(ContainerEventHandler container, String text) {
        for (GuiEventListener child : container.children()) {
            if (child instanceof Button button && button.getMessage().getString().equals(text)) {
                return Optional.of(button);
            }
            if (child instanceof ContainerEventHandler inner) {
                Optional<Button> found = findButton(inner, text);
                if (found.isPresent()) {
                    return found;
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Changes the window's width and lays the GUI out for it at once, as the game does after its own size changes. The window alone would do so only with the next events: a frame drawn before that
     * clips to the new window while the GUI still has the old width, and text right of the new edge, as in the list, would crash the game.
     *
     * @param width the new width in pixels
     */
    private void resizeWindow(int width) {
        minecraft.getWindow().setWindowed(width, minecraft.getWindow().getScreenHeight());
        minecraft.framebufferSizeChanged();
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
        return new SettingsScreen(null, new SettingsScreenState(List.of(category), I18n::get), DocsLinks.SITE + "latest/", new StatCatalog(LOG::warn, () -> {
        }, id -> Optional.empty()));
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
     * Holds TAB, except while a screen is photographed, and removes every toast, so the screenshot shows the list uncovered. Called every tick: the game sets the keys from the physical keyboard again
     * when the window gains focus, and toasts keep coming, such as "Chat messages can't be verified" on every join of a server that does not enforce secure chat, which an offline server does not.
     */
    private void showListOnly() {
        // The settings step and the stat picker photograph a screen, not the list
        minecraft.options.keyPlayerList.setDown(step != Step.SETTINGS && !isShowingPicker);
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
     * @return the step's name, for the settings step with the screenshot's number from 1, for the stat picker with {@code -picker}, for the list in the narrow window with {@code -narrow}, and
     * {@code .png}
     */
    private String screenshotName() {
        if (step == Step.SETTINGS) {
            return step.id + "-" + settingsShot + ".png";
        }
        if (isShowingPicker) {
            return step.id + "-picker.png";
        }
        return normalWindowWidth != 0 ? step.id + "-narrow.png" : step.id + ".png";
    }

    /**
     * Checks that the step's last screenshot exists and goes on with the next step.
     *
     * @param nowMillis the current time
     */
    private void finish(long nowMillis) {
        File screenshot = new File(minecraft.gameDirectory, Screenshot.SCREENSHOT_DIR + "/" + screenshotName());
        if (!screenshot.isFile()) {
            fail("no screenshot at " + screenshot, nowMillis);
            return;
        }
        LOG.info("{}{} ok", PREFIX, step.id);
        leave(nowMillis);
    }

    /**
     * Logs why the step failed and goes on with the next one.
     *
     * @param reason what went wrong
     * @param nowMillis the current time
     */
    private void fail(String reason, long nowMillis) {
        hasFailed = true;
        LOG.error("{}{} failed: {}", PREFIX, step.id, reason);
        leave(nowMillis);
    }
}
