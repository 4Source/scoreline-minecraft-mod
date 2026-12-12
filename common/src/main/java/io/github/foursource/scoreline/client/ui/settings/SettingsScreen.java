package io.github.foursource.scoreline.client.ui.settings;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BiFunction;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.Constants;
import io.github.foursource.scoreline.settings.Setting;
import io.github.foursource.scoreline.settings.Setting.BooleanSetting;
import io.github.foursource.scoreline.settings.Setting.EnumSetting;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;
import io.github.foursource.scoreline.settings.Setting.UniqueStatListSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.components.WidgetTooltipHolder;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/**
 * Scoreline's settings screen, drawn from vanilla's widgets: a tab per category, a search field across the content, a list with one row per setting (its name, its control and Reset) and a panel
 * beside it that describes one setting, and Save and Done.
 * <p>
 * Draws only: the pending values, Reset's state, the marks of unsaved changes, the search results, the described setting and the widths come from {@link SettingsScreenState} and
 * {@link SettingsScreenLayout}.
 */
public final class SettingsScreen extends Screen {
    /** The size of the icons of Reset, the clear button and the docs button, as vanilla's 12-pixel icons. */
    private static final int ICON_SIZE = 12;
    /** The Reset icon: an arrow turning back, white while Reset is active and grey while not. */
    private static final WidgetSprites RESET_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/reset"),
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/reset_disabled"), Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/reset"));
    /** The search's clear button: a cross, white while there is text to clear and grey while not. */
    private static final WidgetSprites CLEAR_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/clear"),
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/clear_disabled"), Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/clear"));
    /** The docs link: a square with an arrow out of it; always active. */
    private static final WidgetSprites DOCS_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/docs"),
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/docs"), Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/docs"));
    /** Vanilla's list background in the menus, outside a world. */
    private static final Identifier MENU_LIST_BACKGROUND = Identifier.withDefaultNamespace("textures/gui/menu_list_background.png");
    /** The most characters the search field takes; vanilla's default of 32 is shorter than the field. */
    private static final int SEARCH_MAX_LENGTH = 256;
    /** The space between the parts of the panel: heading, rule, description and facts. */
    private static final int PARAGRAPH_GAP = 4;
    /** The colour of the panel's heading and of a row's name, as vanilla's white text. */
    private static final int NAME_COLOR = 0xFFFFFFFF;
    /** The colour of the panel's other texts, as vanilla's grey text. */
    private static final int TEXT_COLOR = 0xFFA0A0A0;
    /** The colour of the line between the list and the panel and of the rule below the panel's heading: white, a quarter opaque. */
    private static final int LINE_COLOR = 0x40FFFFFF;
    /** The width of the Save and Done buttons. */
    private static final int FOOTER_BUTTON_WIDTH = 150;

    /** The screen this one returns to; {@code null} returns to the game. */
    private final @Nullable Screen parent;
    /** The pending values and everything else the screen shows. */
    private final SettingsScreenState state;
    /** The docs site's folder for this Scoreline version, from {@link DocsLinks#versionBase}. */
    private final String docsBase;
    /** Places the tab bar's space, the contents and the footer. */
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
    /** Adds the selected tab's widgets, none here, and reports which tab was selected. */
    private final TabManager tabManager = new TabManager(this::addRenderableWidget, this::removeWidget, this::onTabSelected, tab -> {
    });
    /** One tab per category, in the content's order; filled in {@link #init()}. */
    private final List<Tab> tabs = new ArrayList<>();

    /** The tab bar; set in {@link #init()}. */
    private @Nullable MenuTabBar tabBar;
    /** The search field; set in {@link #init()}. */
    private @Nullable EditBox searchBox;
    /** Empties the search field; active only while it holds text. Set in {@link #init()}. */
    private @Nullable Button clearButton;
    /** Opens the described setting's entry in the docs; shown only with the panel. Set in {@link #init()}. */
    private @Nullable Button docsButton;
    /** The setting the panel describes this frame, if any. */
    private @Nullable SettingEntry<?> described;
    /** The rows; set in {@link #init()}. */
    private @Nullable SettingsList list;
    /** The Save button, active only while a change is pending; set in {@link #init()}. */
    private @Nullable Button saveButton;
    /** The category of the selected tab, whose settings the list shows while the search field has no words. */
    private @Nullable SettingsCategory selected;
    /** Where the parts go across the window; set in {@link #repositionElements()}. */
    private SettingsScreenLayout bounds = SettingsScreenLayout.withPanel(0, 0, 0);
    /** The settings the list shows, as the state chose them for the search text and the selected tab. */
    private List<SettingEntry<?>> shown = List.of();
    /** The setting {@link #descriptionLines} belong to; {@code null} before the first. */
    private @Nullable SettingEntry<?> linesEntry;
    /** The panel width {@link #descriptionLines} were split for; -1 before the first split. */
    private int linesWidth = -1;
    /** The described setting's description split into lines; split again only when the setting or the panel's width changes, not every frame. */
    private List<FormattedCharSequence> descriptionLines = List.of();
    /** The described setting's name split into lines, as {@link #descriptionLines}. */
    private List<FormattedCharSequence> nameLines = List.of();

    /**
     * Creates the screen; its widgets are created when it is first shown.
     *
     * @param parent the screen to return to on Done and Escape; {@code null} returns to the game
     * @param state the pending values, built when the screen opens
     * @param docsBase the docs site's folder for this Scoreline version, from {@link DocsLinks#versionBase}
     */
    public SettingsScreen(@Nullable Screen parent, SettingsScreenState state, String docsBase) {
        super(Component.translatable("scoreline.settings.title"));
        this.parent = parent;
        this.state = state;
        this.docsBase = docsBase;
    }

    /** Creates the tab bar, the search field, the list and the footer, then selects the first tab. */
    @Override
    protected void init() {
        list = new SettingsList(minecraft);
        searchBox = new EditBox(font, SettingsScreenLayout.MAX_WIDTH, SettingsScreenLayout.WIDGET_HEIGHT, Component.translatable("scoreline.settings.search"));
        searchBox.setHint(Component.translatable("scoreline.settings.search"));
        searchBox.setMaxLength(SEARCH_MAX_LENGTH);
        searchBox.setResponder(text -> {
            state.forgetPointed();
            showRows();
            updateMarks();
        });
        clearButton = SpriteIconButton.builder(Component.translatable("scoreline.settings.clear"), button -> {
            searchBox.setValue("");
            setFocused(searchBox);
        }, true).sprite(CLEAR_SPRITES, ICON_SIZE, ICON_SIZE).size(SettingsScreenLayout.ICON_BUTTON_SIZE, SettingsScreenLayout.ICON_BUTTON_SIZE).withTootip().build();
        docsButton = SpriteIconButton.builder(Component.translatable("scoreline.settings.docs"), button -> openDocs(), true).sprite(DOCS_SPRITES, ICON_SIZE, ICON_SIZE)
                .size(SettingsScreenLayout.DOCS_BUTTON_SIZE, SettingsScreenLayout.DOCS_BUTTON_SIZE).withTootip().build();

        tabs.clear();
        MenuTabBar.Builder tabBarBuilder = MenuTabBar.builder(tabManager, width);
        for (SettingsCategory category : state.categories()) {
            Tab tab = new GridLayoutTab(Component.translatable(category.nameKey()));
            tabs.add(tab);
            tabBarBuilder.addTab(tab);
        }
        tabBar = tabBarBuilder.build();
        addRenderableWidget(tabBar);
        addRenderableWidget(searchBox);
        addRenderableWidget(clearButton);
        addRenderableWidget(list);
        addRenderableWidget(docsButton);

        LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        saveButton = footer.addChild(Button.builder(Component.translatable("scoreline.settings.save"), button -> save()).width(FOOTER_BUTTON_WIDTH).build());
        footer.addChild(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).width(FOOTER_BUTTON_WIDTH).build());
        layout.visitWidgets(this::addRenderableWidget);

        tabBar.selectTab(0, false);
        updateMarks();
        repositionElements();
    }

    /** Puts the cursor into the search field, so a player can type at once. */
    @Override
    protected void setInitialFocus() {
        if (searchBox != null) {
            setInitialFocus(searchBox);
        }
    }

    /**
     * Places every widget for the current window size, as vanilla's statistics screen does: the header ends where the tab bar ends. Across the window, {@link SettingsScreenLayout} places the search
     * field, the list and the panel.
     */
    @Override
    protected void repositionElements() {
        if (tabBar == null || searchBox == null || clearButton == null || list == null) {
            return;
        }
        tabBar.arrangeElements(width);
        int tabBarBottom = tabBar.getRectangle().bottom();
        layout.setHeaderHeight(tabBarBottom);
        layout.arrangeElements();
        tabManager.setTabArea(new ScreenRectangle(0, tabBarBottom, width, layout.getContentHeight()));

        bounds = SettingsScreenLayout.withPanel(width, tabBarBottom, height - layout.getFooterHeight());
        searchBox.setPosition(bounds.left(), bounds.searchY());
        searchBox.setWidth(bounds.searchWidth());
        clearButton.setPosition(bounds.clearX(), bounds.searchY());
        list.updateSizeAndPosition(bounds.listWidth(), bounds.listHeight(), bounds.left(), bounds.listTop());
        list.applyTooltips();
    }

    /**
     * Draws the menu background, then vanilla's list background and the separators above and below the list across the content column, so neither reaches past the search, the list and the panel.
     *
     * @param graphics where the screen draws
     * @param mouseX the pointer's x
     * @param mouseY the pointer's y
     * @param a the partial tick
     */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a);
        boolean isInWorld = minecraft.level != null;
        Identifier background = isInWorld ? AbstractSelectionList.INWORLD_MENU_LIST_BACKGROUND : MENU_LIST_BACKGROUND;
        int left = bounds.left();
        int listTop = bounds.listTop();
        // The texture's offset is the area's bottom right, as vanilla's list has it, so the tiles line up with the window. Unlike vanilla's, the background stays still while the rows
        // scroll, as it lies behind the panel too
        graphics.blit(RenderPipelines.GUI_TEXTURED, background, left, listTop, bounds.right(), bounds.bottom(), bounds.width(), bounds.listHeight(), 32, 32);
        Identifier header = isInWorld ? Screen.INWORLD_HEADER_SEPARATOR : Screen.HEADER_SEPARATOR;
        Identifier footer = isInWorld ? Screen.INWORLD_FOOTER_SEPARATOR : Screen.FOOTER_SEPARATOR;
        graphics.blit(RenderPipelines.GUI_TEXTURED, header, left, listTop - SettingsScreenLayout.SEPARATOR_HEIGHT, 0, 0, bounds.width(), SettingsScreenLayout.SEPARATOR_HEIGHT, 32,
                SettingsScreenLayout.SEPARATOR_HEIGHT);
        graphics.blit(RenderPipelines.GUI_TEXTURED, footer, left, bounds.bottom(), 0, 0, bounds.width(), SettingsScreenLayout.SEPARATOR_HEIGHT, 32, SettingsScreenLayout.SEPARATOR_HEIGHT);
    }

    /**
     * Decides the described setting and places the docs button, draws the widgets, then, beside the list, the line and the panel describing the setting; while a search finds nothing in the selected
     * tab, a line saying so.
     *
     * @param graphics where the screen draws
     * @param mouseX the pointer's x
     * @param mouseY the pointer's y
     * @param a the partial tick
     */
    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        if (list == null || docsButton == null || clearButton == null || searchBox == null) {
            super.extractRenderState(graphics, mouseX, mouseY, a);
            return;
        }
        Row pointedRow = list.pointedRow();
        if (pointedRow != null) {
            state.point(pointedRow.entry);
        }
        described = bounds.hasPanel() ? state.described(shown).orElse(null) : null;
        docsButton.visible = described != null;
        docsButton.setPosition(bounds.docsX(), bounds.panelTop());
        clearButton.active = !searchBox.getValue().isEmpty();
        super.extractRenderState(graphics, mouseX, mouseY, a);
        if (shown.isEmpty()) {
            Component noMatches = Component.translatable("scoreline.settings.noMatches");
            graphics.text(font, noMatches, bounds.rowLeft() + (bounds.rowWidth() - font.width(noMatches)) / 2, bounds.panelTop(), TEXT_COLOR);
        }
        // While the list scrolls, its scroll bar takes the line's place
        if (bounds.hasPanel() && list.maxScrollAmount() == 0) {
            graphics.fill(bounds.separatorX(), bounds.listTop(), bounds.separatorX() + 1, bounds.bottom(), LINE_COLOR);
        }
        if (described != null) {
            extractDescription(graphics, described);
        }
    }

    /**
     * Passes a click on, then moves the cursor from the search's clear button into the empty search field: vanilla focuses a clicked button after its action, so the action alone cannot do it.
     *
     * @param event the click
     * @param doubleClick whether it is the second of a double click
     * @return whether a widget handled the click
     */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        boolean isHandled = super.mouseClicked(event, doubleClick);
        if (clearButton != null && searchBox != null && getFocused() == clearButton && searchBox.getValue().isEmpty()) {
            setFocused(searchBox);
        }
        return isHandled;
    }

    /**
     * Lets the tab bar handle its keys first (Ctrl+Tab, Ctrl+number), as vanilla's statistics screen does.
     *
     * @param event the key pressed
     * @return whether a widget handled the key
     */
    @Override
    public boolean keyPressed(KeyEvent event) {
        return tabBar != null && tabBar.keyPressed(event) || super.keyPressed(event);
    }

    /** Returns to the parent screen; with changes pending, first asks whether to save them. Done and Escape both end here. */
    @Override
    public void onClose() {
        if (state.changeCount() == 0) {
            minecraft.gui.setScreen(parent);
            return;
        }
        minecraft.gui.setScreen(new UnsavedChangesScreen(() -> {
            state.save();
            minecraft.gui.setScreen(parent);
        }, () -> minecraft.gui.setScreen(parent), () -> minecraft.gui.setScreen(this)));
    }

    /**
     * The number of tabs, for the client check.
     *
     * @return one tab per category
     */
    public int tabCount() {
        return tabs.size();
    }

    /**
     * Selects a tab, for the client check.
     *
     * @param index the tab's position, from 0
     */
    public void selectTab(int index) {
        if (tabBar != null) {
            tabBar.selectTab(index, false);
        }
    }

    /**
     * Shows the selected tab's settings, and lets the panel show the first of them.
     *
     * @param tab the tab the tab manager selected
     */
    private void onTabSelected(Tab tab) {
        selected = state.categories().get(tabs.indexOf(tab));
        state.forgetPointed();
        showRows();
    }

    /** Fills the list with the rows the state chooses for the search text and the selected tab. */
    private void showRows() {
        if (list == null || searchBox == null || selected == null) {
            return;
        }
        shown = state.shownEntries(searchBox.getValue(), selected);
        list.showRows(shown);
    }

    /** Applies every pending change and keeps the screen open; the rows and the marks then show the saved values. */
    private void save() {
        state.save();
        if (list != null) {
            list.children().forEach(Row::update);
        }
        updateMarks();
    }

    /**
     * Updates what follows the pending changes and the search outside the rows: each tab's title, marked while one of its settings has a pending value and with its number of hits while the search
     * field holds words, and Save, which counts the pending changes and is active only while there is one. Vanilla reads a tab's title only when it builds the tab bar, so the tab buttons' messages
     * are set.
     */
    private void updateMarks() {
        if (tabBar == null || searchBox == null || saveButton == null) {
            return;
        }
        List<? extends GuiEventListener> tabButtons = tabBar.children();
        for (int i = 0; i < tabButtons.size(); i++) {
            SettingsCategory category = state.categories().get(i);
            Component name = marked(Component.translatable(category.nameKey()), state.hasChanges(category));
            OptionalInt hits = state.hitCount(searchBox.getValue(), category);
            ((AbstractWidget) tabButtons.get(i)).setMessage(hits.isPresent() ? Component.translatable("scoreline.settings.tabWithHits", name, hits.getAsInt()) : name);
        }
        int changeCount = state.changeCount();
        saveButton.setMessage(changeCount > 0 ? Component.translatable("scoreline.settings.saveWithCount", changeCount) : Component.translatable("scoreline.settings.save"));
        saveButton.active = changeCount > 0;
    }

    /**
     * A name as a row or a tab shows it.
     *
     * @param name the setting's or the tab's name
     * @param isChanged whether a pending value belongs to it
     * @return the name, or, while a value is pending, the name with an asterisk in italics
     */
    private static Component marked(Component name, boolean isChanged) {
        if (!isChanged) {
            return name;
        }
        return Component.translatable("scoreline.settings.changed", name).withStyle(style -> style.withItalic(true));
    }

    /**
     * Draws a setting into the panel, top down: its name beside the docs button, a rule, its description, then its example where it has one, its default, the version it arrived in and its key.
     *
     * @param graphics where the screen draws
     * @param entry the setting
     */
    private void extractDescription(GuiGraphicsExtractor graphics, SettingEntry<?> entry) {
        int x = bounds.panelLeft();
        int panelWidth = bounds.panelWidth();
        Setting<?> setting = entry.setting();
        if (entry != linesEntry || panelWidth != linesWidth) {
            nameLines = font.split(Component.translatable(setting.nameKey()), bounds.headingWidth());
            descriptionLines = font.split(Component.translatable(setting.descriptionKey()), panelWidth);
            linesEntry = entry;
            linesWidth = panelWidth;
        }
        int top = bounds.panelTop();
        // The name's first line is centred on the docs button
        int y = top + (SettingsScreenLayout.DOCS_BUTTON_SIZE - font.lineHeight) / 2;
        for (FormattedCharSequence line : nameLines) {
            graphics.text(font, line, x, y, NAME_COLOR);
            y += font.lineHeight;
        }
        y = Math.max(y, top + SettingsScreenLayout.DOCS_BUTTON_SIZE) + PARAGRAPH_GAP / 2;
        graphics.fill(x, y, bounds.panelRight(), y + 1, LINE_COLOR);
        y += 1 + PARAGRAPH_GAP;
        for (FormattedCharSequence line : descriptionLines) {
            graphics.text(font, line, x, y, TEXT_COLOR);
            y += font.lineHeight;
        }
        y += PARAGRAPH_GAP * 2;
        Optional<String> example = SettingValueTexts.exampleOf(state.value(entry));
        if (example.isPresent()) {
            y = extractFact(graphics, "scoreline.settings.example", Component.literal(example.get()), y);
        }
        y = extractFact(graphics, "scoreline.settings.default", defaultText(setting), y);
        y = extractFact(graphics, "scoreline.settings.since", Component.literal(setting.since()), y);
        extractFact(graphics, "scoreline.settings.key", Component.literal(setting.key()), y);
    }

    /**
     * Draws one fact of the panel: its label, then its value, which scrolls to and fro when it is too long for the rest of the line, so the label stays in sight.
     *
     * @param graphics where the screen draws
     * @param labelKey the translation key of the label
     * @param value the value
     * @param y the line's top
     * @return the next line's top
     */
    private int extractFact(GuiGraphicsExtractor graphics, String labelKey, Component value, int y) {
        int x = bounds.panelLeft();
        Component label = CommonComponents.optionNameValue(Component.translatable(labelKey), Component.empty());
        graphics.text(font, label, x, y, TEXT_COLOR);
        int valueLeft = x + font.width(label);
        // acceptScrolling centres the text in the given height one pixel low, so the box starts one pixel higher than the label
        graphics.textRenderer().acceptScrolling(value.copy().withColor(TEXT_COLOR), valueLeft, valueLeft, bounds.panelRight(), y - 1, y - 1 + font.lineHeight);
        return y + font.lineHeight;
    }

    /** Asks with vanilla's question whether to open the described setting's entry in the docs, then opens it. */
    private void openDocs() {
        if (described == null || selected == null) {
            return;
        }
        ConfirmLinkScreen.confirmLinkNow(this, URI.create(DocsLinks.setting(docsBase, selected.docsPage(), described.setting().key())));
    }

    /**
     * The row of one setting, with the control its type asks for.
     *
     * @param entry the setting and its values
     * @return the row
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    private Row row(SettingEntry<?> entry) {
        // Each kind of setting fixes the entry's type: a BooleanSetting's entry is a SettingEntry<Boolean>, and so on; Java cannot see that through the wildcard
        return switch (entry.setting()) {
        case BooleanSetting _ -> booleanRow((SettingEntry<Boolean>) entry);
        case EnumSetting<?> setting -> enumRow((EnumSetting) setting, (SettingEntry) entry);
        case IntegerSetting setting -> integerRow(setting, (SettingEntry<Integer>) entry);
        case UniqueStatListSetting setting -> throw new IllegalStateException("not on a tab: " + setting.key());
        };
    }

    /**
     * The row of an on/off setting: a button that switches between on and off.
     *
     * @param entry the setting and its values
     * @return the row
     */
    private Row booleanRow(SettingEntry<Boolean> entry) {
        return new Row(entry, (name, onChange) -> {
            CycleButton<Boolean> button = CycleButton.onOffBuilder(state.value(entry)).displayOnlyValue().create(0, 0, SettingsScreenLayout.CONTROL_WIDTH, SettingsScreenLayout.WIDGET_HEIGHT, name,
                    (b, value) -> {
                        state.change(entry, value);
                        onChange.run();
                    });
            return new Control(button, () -> button.setValue(state.value(entry)));
        });
    }

    /**
     * The row of an enum setting: a button that cycles through the constants.
     *
     * @param setting the setting's definition
     * @param entry the setting and its values
     * @param <E> the enum
     * @return the row
     */
    private <E extends Enum<E>> Row enumRow(EnumSetting<E> setting, SettingEntry<E> entry) {
        return new Row(entry, (name, onChange) -> {
            CycleButton<E> button = CycleButton.builder((E value) -> SettingValueTexts.of(setting, value), state.value(entry)).withValues(setting.type().getEnumConstants()).displayOnlyValue()
                    .create(0, 0, SettingsScreenLayout.CONTROL_WIDTH, SettingsScreenLayout.WIDGET_HEIGHT, name, (b, value) -> {
                        state.change(entry, value);
                        onChange.run();
                    });
            return new Control(button, () -> button.setValue(state.value(entry)));
        });
    }

    /**
     * The row of a whole-number setting: a slider that moves in the setting's steps.
     *
     * @param setting the setting's definition
     * @param entry the setting and its values
     * @return the row
     */
    private Row integerRow(IntegerSetting setting, SettingEntry<Integer> entry) {
        return new Row(entry, (name, onChange) -> {
            SettingSlider slider = new SettingSlider(setting, entry, name, onChange);
            return new Control(slider, slider::showValue);
        });
    }

    /**
     * A setting's default as the controls write it.
     *
     * @param setting the setting
     * @return "On" or "Off", the enum's choice, or the number with its unit
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static Component defaultText(Setting<?> setting) {
        return switch (setting) {
        case BooleanSetting booleanSetting -> CommonComponents.optionStatus(booleanSetting.defaultValue());
        // The raw type lets the enum's default pass as the type SettingValueTexts asks for, which Java cannot see through the wildcard
        case EnumSetting enumSetting -> SettingValueTexts.of(enumSetting, enumSetting.defaultValue());
        case IntegerSetting integerSetting -> SettingValueTexts.of(integerSetting, integerSetting.defaultValue());
        case UniqueStatListSetting statSetting -> throw new IllegalStateException("not on a tab: " + statSetting.key());
        };
    }

    /** The scrolling list of rows below the search field, its rows one inset inside the column and its scroll bar on the vertical line beside the panel. */
    private final class SettingsList extends ContainerObjectSelectionList<Row> {
        /**
         * Creates an empty list; {@link #repositionElements()} gives it its size.
         *
         * @param minecraft the game, which vanilla's lists need
         */
        SettingsList(Minecraft minecraft) {
            super(minecraft, SettingsScreen.this.width, 0, 0, SettingsScreenLayout.ROW_HEIGHT);
            centerListVertically = false;
        }

        /**
         * Replaces the rows. Only called when the tab or the search changes, never on a value change, which would end a slider drag and move the keyboard focus.
         *
         * @param entries the settings to show, in order
         */
        void showRows(List<SettingEntry<?>> entries) {
            replaceEntries(entries.stream().map(SettingsScreen.this::row).toList());
            setScrollAmount(0);
            applyTooltips();
        }

        /** Gives each row's name and control its description as a tooltip while the window has no room for the panel, and takes it away while it has. */
        void applyTooltips() {
            for (Row row : children()) {
                Tooltip description = bounds.hasPanel() ? null : Tooltip.create(Component.translatable(row.entry.setting().descriptionKey()));
                row.control.widget().setTooltip(description);
                row.nameTooltip.set(description);
            }
        }

        /**
         * The row the player points at.
         *
         * @return the row under the pointer, else the focused one while the list has the keyboard focus, else {@code null}; never a row the list no longer holds
         */
        @Nullable
        Row pointedRow() {
            // Vanilla keeps the row hovered in the last frame until this frame's drawing, also after the rows were replaced
            Row hovered = children().contains(getHovered()) ? getHovered() : null;
            if (hovered != null || !isFocused()) {
                return hovered;
            }
            return getFocused();
        }

        /**
         * Draws no background: the screen draws it across the content's column, behind the panel too.
         *
         * @param graphics where the list draws
         */
        @Override
        protected void extractListBackground(GuiGraphicsExtractor graphics) {}

        /**
         * Draws no separators: the screen draws them across the content's column.
         *
         * @param graphics where the list draws
         */
        @Override
        protected void extractListSeparators(GuiGraphicsExtractor graphics) {}

        /**
         * The width of a row, from the name to Reset, which ends one inset before the vertical line.
         *
         * @return the width in pixels
         */
        @Override
        public int getRowWidth() {
            return bounds.rowWidth();
        }

        /**
         * The left edge of the rows, one inset inside the column; vanilla centres the rows.
         *
         * @return the rows' x
         */
        @Override
        public int getRowLeft() {
            return bounds.rowLeft();
        }

        /**
         * The scroll bar's x, on the vertical line between the list and the panel, whose place it takes while the list scrolls.
         *
         * @return the x in pixels
         */
        @Override
        protected int scrollBarX() {
            return bounds.scrollBarX();
        }
    }

    /**
     * The widget that changes a setting's value, with a way to show the state's value in it again.
     *
     * @param widget the button or slider
     * @param showValue shows the state's value in the widget
     */
    private record Control(AbstractWidget widget, Runnable showValue) {}

    /** One setting's row: its name, its control and a Reset button. */
    private final class Row extends ContainerObjectSelectionList.Entry<Row> {
        /** The setting and its values. */
        private final SettingEntry<?> entry;
        /** The setting's name, as the control narrates it. */
        private final Component name;
        /** The widget that changes the value, with a way to show the state's value again. */
        private final Control control;
        /** Sets the value back to the default; active only when the value is not the default. */
        private final Button reset;
        /** The name as the row shows it, marked while the setting has a pending value. */
        private Component shownName;
        /** The description as the name's tooltip, while the window has no room for the panel; set by {@link SettingsList#applyTooltips()}. */
        private final WidgetTooltipHolder nameTooltip = new WidgetTooltipHolder();

        /**
         * Creates the row, its control and its Reset button.
         *
         * @param entry the setting and its values
         * @param createControl creates the control from the setting's name and what the control calls after each change, which updates this row and the screen's marks
         */
        Row(SettingEntry<?> entry, BiFunction<Component, Runnable, Control> createControl) {
            this.entry = entry;
            this.name = Component.translatable(entry.setting().nameKey());
            this.shownName = name;
            // The control calls changed only when the player changes it, after this constructor has set reset
            this.control = createControl.apply(name, this::changed);
            // An icon only; the text stays the button's narration and shows as its tooltip
            reset = SpriteIconButton.builder(Component.translatable("scoreline.settings.reset"), button -> {
                state.reset(entry);
                changed();
            }, true).sprite(RESET_SPRITES, ICON_SIZE, ICON_SIZE).size(SettingsScreenLayout.ICON_BUTTON_SIZE, SettingsScreenLayout.ICON_BUTTON_SIZE).withTootip().build();
            update();
        }

        /** Updates this row and the screen's marks after the value changed. */
        void changed() {
            update();
            updateMarks();
        }

        /** Shows the state's value, marks the name while the value is pending, and enables Reset exactly when the value is not the default. */
        void update() {
            shownName = marked(name, state.isChanged(entry));
            control.showValue().run();
            reset.active = !state.isDefault(entry);
        }

        /**
         * Places and draws the name, the control and Reset. A name wider than its room scrolls to and fro, as vanilla's button labels do; without the panel, the pointer on the name shows the
         * description.
         *
         * @param graphics where the widgets draw
         * @param mouseX the pointer's x
         * @param mouseY the pointer's y
         * @param hovered whether the pointer is over the row
         * @param a the partial tick
         */
        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            // Vanilla's content padding is left out, so the name keeps the same inset from the column's edge as the panel from the line
            int x = getX();
            int y = getContentY();
            int nameWidth = bounds.nameWidth();
            graphics.textRenderer().acceptScrolling(shownName, x, x, x + nameWidth, y, y + SettingsScreenLayout.WIDGET_HEIGHT);
            boolean isNameHovered = mouseX >= x && mouseX < x + nameWidth && mouseY >= y && mouseY < y + SettingsScreenLayout.WIDGET_HEIGHT;
            nameTooltip.refreshTooltipForNextRenderPass(graphics, mouseX, mouseY, isNameHovered, false, new ScreenRectangle(x, y, nameWidth, SettingsScreenLayout.WIDGET_HEIGHT));
            // The window may have changed size since the row was built
            control.widget().setWidth(SettingsScreenLayout.CONTROL_WIDTH);
            control.widget().setPosition(bounds.controlX(), y);
            control.widget().extractRenderState(graphics, mouseX, mouseY, a);
            reset.setPosition(bounds.resetX(), y);
            reset.extractRenderState(graphics, mouseX, mouseY, a);
        }

        /**
         * The row's widgets, which receive clicks and keys.
         *
         * @return the control and Reset
         */
        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(control.widget(), reset);
        }

        /**
         * The row's widgets, which the narrator reads.
         *
         * @return the control and Reset
         */
        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(control.widget(), reset);
        }
    }

    /** A slider over a whole-number setting, showing only the value, moving one of the setting's steps per arrow key and resting on steps when dragged. */
    private final class SettingSlider extends AbstractSliderButton {
        /** The setting's definition, for its range and steps. */
        private final IntegerSetting setting;
        /** The setting and its values. */
        private final SettingEntry<Integer> entry;
        /** The setting's name, which the narrator reads with the value, as the row shows it beside the slider. */
        private final Component name;
        /** Called after each change, so the row and the screen update. */
        private final Runnable onChange;

        /**
         * Creates the slider at the state's value.
         *
         * @param setting the setting's definition
         * @param entry the setting and its values
         * @param name the setting's name, for the narrator
         * @param onChange called after each change
         */
        SettingSlider(IntegerSetting setting, SettingEntry<Integer> entry, Component name, Runnable onChange) {
            super(0, 0, SettingsScreenLayout.CONTROL_WIDTH, SettingsScreenLayout.WIDGET_HEIGHT, Component.empty(), SliderPosition.fractionOf(setting, state.value(entry)));
            this.setting = setting;
            this.entry = entry;
            this.name = name;
            this.onChange = onChange;
            updateMessage();
        }

        /** Moves the handle to the state's value and writes the text again, after Reset or Save. */
        void showValue() {
            value = SliderPosition.fractionOf(setting, state.value(entry));
            updateMessage();
        }

        /** Shows the value in its unit; the row shows the name. */
        @Override
        protected void updateMessage() {
            setMessage(SettingValueTexts.of(setting, SliderPosition.valueAt(setting, value)));
        }

        /**
         * Narrates "Name: value", as the text shows only the value.
         *
         * @return the narration
         */
        @Override
        protected MutableComponent createNarrationMessage() {
            return Component.translatable("gui.narrate.slider", CommonComponents.optionNameValue(name, getMessage()));
        }

        /** Moves the handle onto the nearest step, so it rests where its text says, and makes that value pending. */
        @Override
        protected void applyValue() {
            value = SliderPosition.snapped(setting, value);
            state.change(entry, SliderPosition.valueAt(setting, value));
            onChange.run();
        }

        /**
         * Moves one of the setting's steps per arrow key; vanilla's slider moves one pixel, which skips steps on a wide range.
         *
         * @param event the key pressed
         * @return whether the slider handled the key
         */
        @Override
        public boolean keyPressed(KeyEvent event) {
            if (canChangeValue && (event.isLeft() || event.isRight())) {
                int stepped = SliderPosition.stepped(setting, SliderPosition.valueAt(setting, value), event.isLeft() ? -1 : 1);
                value = SliderPosition.fractionOf(setting, stepped);
                applyValue();
                updateMessage();
                return true;
            }
            return super.keyPressed(event);
        }
    }
}
