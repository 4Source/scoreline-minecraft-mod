package io.github.foursource.scoreline.client.ui.statpicker;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.platform.InputConstants;

import io.github.foursource.scoreline.Constants;
import io.github.foursource.scoreline.client.ColumnHeaderStyle;
import io.github.foursource.scoreline.client.ui.settings.SettingsScreenLayout;
import io.github.foursource.scoreline.client.ui.statpicker.PickerRow.HeadingRow;
import io.github.foursource.scoreline.client.ui.statpicker.PickerRow.Opening;
import io.github.foursource.scoreline.client.ui.statpicker.PickerRow.StatRow;
import io.github.foursource.scoreline.client.ui.text.StatColumn;
import io.github.foursource.scoreline.net.wire.StatText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * The screen that chooses a stat, for one column or for a caller without columns: a tab bar and a search field above the stats, as on the settings screen. An item, block or mob with several stats is
 * a heading that opens to show them.
 * <p>
 * Only draws and passes input on; {@link StatPickerState} decides what is shown. Open it only while the player is in a world, as the game cannot make the items' icons before.
 */
public final class StatPickerScreen extends Screen {
    /** The width and height of the clear button's icon. */
    private static final int ICON_SIZE = 12;
    /** The search's clear button: a cross, white while there is text to clear and grey while not. */
    private static final WidgetSprites CLEAR_SPRITES = new WidgetSprites(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/clear"),
            Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/clear_disabled"), Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/clear"));
    /** The arrow of a closed heading, drawn after Lucide's chevron-right. */
    private static final Identifier CHEVRON_RIGHT = Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/chevron_right");
    /** The arrow of a heading that shows stats, drawn after Lucide's chevron-down. */
    private static final Identifier CHEVRON_DOWN = Identifier.fromNamespaceAndPath(Constants.MOD_ID, "settings/chevron_down");
    /** Vanilla's list background in the menus, outside a world. */
    private static final Identifier MENU_LIST_BACKGROUND = Identifier.withDefaultNamespace("textures/gui/menu_list_background.png");
    /** The most characters the search field takes; vanilla's default of 32 is shorter than the field. */
    private static final int SEARCH_MAX_LENGTH = 256;
    /** The color of the mod's name, of the bar that marks another column's stat and of the line shown without matches, as vanilla's grey text. */
    private static final int TEXT_COLOR = 0xFFA0A0A0;
    /** The color laid over the row under the pointer: white, an eighth opaque. */
    private static final int HOVER_COLOR = 0x20FFFFFF;
    /** The color of the bar that marks the edited column's stat, white. */
    private static final int CURRENT_COLOR = 0xFFFFFFFF;
    /** The width of the bar that marks a column's stat. */
    private static final int MARK_WIDTH = 2;

    /** The screen this one returns to. */
    private final Screen parent;
    /** Everything the screen shows. */
    private final StatPickerState state;
    /** Takes the chosen stat's ID, or an empty string when the column is cleared. */
    private final Consumer<String> onPick;
    /** Places the tab bar's space, the contents and the footer. */
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
    /** Adds the selected tab's widgets, none here, and reports which tab was selected. */
    private final TabManager tabManager = new TabManager(this::addRenderableWidget, this::removeWidget, this::onTabSelected, tab -> {
    });
    /** One tab per {@link PickerTab}, in their order; filled in {@link #init()}. */
    private final List<Tab> tabs = new ArrayList<>();
    /** The tab bar; set in {@link #init()}. */
    private @Nullable MenuTabBar tabBar;
    /** The search field; set in {@link #init()}. */
    private @Nullable EditBox searchBox;
    /** Empties the search field; active only while it holds text. Set in {@link #init()}. */
    private @Nullable Button clearButton;
    /** The rows; set in {@link #init()}. */
    private @Nullable StatList list;
    /** The tab whose rows the list shows. */
    private PickerTab selected = PickerTab.GENERAL;
    /** Where the parts go across the window; set in {@link #repositionElements()}. */
    private SettingsScreenLayout bounds = SettingsScreenLayout.withoutPanel(0, 0, 0);

    /**
     * Creates the screen; its widgets are created when it is first shown.
     *
     * @param parent the screen to return to after a choice, on Cancel and on Escape
     * @param state what the picker shows, built when it opens
     * @param onPick takes the chosen stat's ID, or an empty string when the column is cleared; called before the parent is shown again
     */
    public StatPickerScreen(Screen parent, StatPickerState state, Consumer<String> onPick) {
        super(Component.translatable("scoreline.picker.title"));
        this.parent = parent;
        this.state = state;
        this.onPick = onPick;
    }

    /** Creates the tab bar, the search field, the list and the footer, then opens the tab with the edited column's stat and scrolls to it. */
    @Override
    protected void init() {
        list = new StatList(minecraft);
        searchBox = new EditBox(font, SettingsScreenLayout.MAX_WIDTH, SettingsScreenLayout.WIDGET_HEIGHT, Component.translatable("scoreline.picker.search"));
        searchBox.setHint(Component.translatable("scoreline.picker.search"));
        searchBox.setMaxLength(SEARCH_MAX_LENGTH);
        searchBox.setResponder(text -> {
            state.search(text);
            updateTabTitles();
            list.showRows();
            list.setScrollAmount(0);
        });
        clearButton = SpriteIconButton.builder(Component.translatable("scoreline.settings.clear"), button -> {
            searchBox.setValue("");
            setFocused(searchBox);
        }, true).sprite(CLEAR_SPRITES, ICON_SIZE, ICON_SIZE).size(SettingsScreenLayout.ICON_BUTTON_SIZE, SettingsScreenLayout.ICON_BUTTON_SIZE).withTootip().build();

        tabs.clear();
        MenuTabBar.Builder tabBarBuilder = MenuTabBar.builder(tabManager, width);
        for (PickerTab pickerTab : PickerTab.values()) {
            Tab tab = new GridLayoutTab(Component.translatable(pickerTab.nameKey()));
            tabs.add(tab);
            tabBarBuilder.addTab(tab);
        }
        tabBar = tabBarBuilder.build();
        addRenderableWidget(tabBar);
        addRenderableWidget(searchBox);
        addRenderableWidget(clearButton);
        addRenderableWidget(list);

        LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        if (state.hasColumn()) {
            Button clearColumn = footer.addChild(Button.builder(Component.translatable("scoreline.picker.clear"), button -> pick("")).build());
            clearColumn.active = state.canClear();
        }
        footer.addChild(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose()).build());
        layout.visitWidgets(this::addRenderableWidget);

        tabBar.selectTab(state.initialTab().ordinal(), false);
        repositionElements();
        list.scrollToSelected();
    }

    /** Puts the cursor into the search field, so a player can type at once. */
    @Override
    protected void setInitialFocus() {
        if (searchBox != null) {
            setInitialFocus(searchBox);
        }
    }

    /** Places every widget for the current window size: the header ends where the tab bar ends, and {@link SettingsScreenLayout} places the search field and the list. */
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

        bounds = SettingsScreenLayout.withoutPanel(width, tabBarBottom, height - layout.getFooterHeight());
        searchBox.setPosition(bounds.left(), bounds.searchY());
        searchBox.setWidth(bounds.searchWidth());
        clearButton.setPosition(bounds.clearX(), bounds.searchY());
        list.updateSizeAndPosition(bounds.listWidth(), bounds.listHeight(), bounds.left(), bounds.listTop());
    }

    /**
     * Draws the menu background, then vanilla's list background and the separators above and below the list, as the settings screen does.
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
        // The texture's offset is the area's bottom right, as vanilla's list has it, so the tiles line up with the window
        graphics.blit(RenderPipelines.GUI_TEXTURED, background, left, listTop, bounds.right(), bounds.bottom(), bounds.width(), bounds.listHeight(), 32, 32);
        Identifier header = isInWorld ? Screen.INWORLD_HEADER_SEPARATOR : Screen.HEADER_SEPARATOR;
        Identifier footer = isInWorld ? Screen.INWORLD_FOOTER_SEPARATOR : Screen.FOOTER_SEPARATOR;
        graphics.blit(RenderPipelines.GUI_TEXTURED, header, left, listTop - SettingsScreenLayout.SEPARATOR_HEIGHT, 0, 0, bounds.width(), SettingsScreenLayout.SEPARATOR_HEIGHT, 32,
                SettingsScreenLayout.SEPARATOR_HEIGHT);
        graphics.blit(RenderPipelines.GUI_TEXTURED, footer, left, bounds.bottom(), 0, 0, bounds.width(), SettingsScreenLayout.SEPARATOR_HEIGHT, 32, SettingsScreenLayout.SEPARATOR_HEIGHT);
    }

    /**
     * Draws the widgets and, while the search finds nothing in the selected tab, a line saying so.
     *
     * @param graphics where the screen draws
     * @param mouseX the pointer's x
     * @param mouseY the pointer's y
     * @param a the partial tick
     */
    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        if (searchBox != null && clearButton != null) {
            clearButton.active = !searchBox.getValue().isEmpty();
        }
        super.extractRenderState(graphics, mouseX, mouseY, a);
        if (list != null && list.children().isEmpty()) {
            Component noMatches = Component.translatable("scoreline.picker.noMatches");
            graphics.text(font, noMatches, (width - font.width(noMatches)) / 2, bounds.panelTop(), TEXT_COLOR);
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

    /** Returns to the parent screen without a choice. Cancel and Escape both end here. */
    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    /**
     * Passes the choice on and returns to the parent screen.
     *
     * @param statId the chosen stat's ID, or an empty string to clear the column
     */
    private void pick(String statId) {
        onPick.accept(statId);
        onClose();
    }

    /**
     * Shows the rows of a tab from the top.
     *
     * @param tab the tab selected
     */
    private void onTabSelected(Tab tab) {
        selected = PickerTab.values()[tabs.indexOf(tab)];
        if (list != null) {
            list.showRows();
            list.setScrollAmount(0);
        }
    }

    /** Shows in each tab's title how many items, mobs or general stats the search finds there; without a search, the name alone. */
    private void updateTabTitles() {
        if (tabBar == null) {
            return;
        }
        List<? extends GuiEventListener> tabButtons = tabBar.children();
        for (PickerTab tab : PickerTab.values()) {
            Component name = Component.translatable(tab.nameKey());
            OptionalInt hits = state.hitCount(tab);
            ((AbstractWidget) tabButtons.get(tab.ordinal())).setMessage(hits.isPresent() ? Component.translatable("scoreline.settings.tabWithHits", name, hits.getAsInt()) : name);
        }
    }

    /** One row: a heading, whose click or Enter opens or closes it, or a stat, whose click or Enter picks it. */
    private final class Row extends ObjectSelectionList.Entry<Row> {
        /** What the row shows. */
        private final PickerRow row;
        /** The name of the object or stat; below a heading, the stat's type alone. */
        private final Component text;
        /** The item drawn before the name, if any. */
        private final @Nullable ItemStack icon;
        /** The sprite of the stat's type, drawn in the icon's place below a heading, if the type has one. */
        private final @Nullable Identifier typeSprite;
        /** The numbers of the other columns that show the stat or one of the heading's stats, for the narrator; empty for none. */
        private final String columns;
        /** The bar at the row's left end. */
        private final ColumnMark mark;
        /** The name of the mod drawn in grey at the row's right end; empty for none. */
        private final Component modName;

        /**
         * Creates the row with its texts and its icon, so drawing looks nothing up.
         *
         * @param row what to show
         */
        Row(PickerRow row) {
            this.row = row;
            switch (row) {
            case HeadingRow heading -> {
                text = heading.name().component();
                icon = iconOf(heading.iconItemId());
                typeSprite = null;
                columns = heading.columnNumbers().stream().map(String::valueOf).collect(Collectors.joining(", "));
                mark = heading.mark();
                modName = Component.literal(heading.modName()).withColor(TEXT_COLOR);
            }
            case StatRow statRow -> {
                StatColumn stat = statRow.stat();
                text = statRow.isUnderHeading() ? stat.type().component() : nameAndType(stat);
                icon = statRow.shouldShowIcon() ? iconOf(stat.iconItemId()) : null;
                String typeSpriteId = statRow.typeSpriteId();
                typeSprite = typeSpriteId == null ? null : Identifier.parse(typeSpriteId);
                columns = statRow.columnNumber() == 0 ? "" : String.valueOf(statRow.columnNumber());
                mark = statRow.mark();
                modName = Component.literal(statRow.modName()).withColor(TEXT_COLOR);
            }
            }
        }

        /**
         * Names a stat in full.
         *
         * @param stat the stat
         * @return its name, with its type where it has one
         */
        private static Component nameAndType(StatColumn stat) {
            return stat.header(ColumnHeaderStyle.NAME_AND_TYPE, StatText::component, (name, type) -> Component.translatable(StatColumn.NAME_AND_TYPE_KEY, name.component(), type.component()));
        }

        /**
         * Makes an icon's item.
         *
         * @param itemId the item's ID, or null for no icon
         * @return the item, or null without one
         */
        private static @Nullable ItemStack iconOf(@Nullable String itemId) {
            return itemId == null ? null : new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(itemId)));
        }

        /**
         * Draws the highlight below the pointer, the bar of the columns' stats, a heading's arrow, the icon, the name, which scrolls when it is too long, and, at the right end, the mod's name, which
         * scrolls too when it is wider than its room.
         *
         * @param graphics where the row draws
         * @param mouseX the pointer's x
         * @param mouseY the pointer's y
         * @param hovered whether the pointer is on the row
         * @param partialTick the partial tick
         */
        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
            if (hovered) {
                graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), HOVER_COLOR);
            }
            // Vanilla's outline is the keyboard's cursor and moves on, so the columns' stats have a mark of their own
            switch (mark) {
            case EDITED -> graphics.fill(getX(), getY(), getX() + MARK_WIDTH, getY() + getHeight(), CURRENT_COLOR);
            case OTHER -> graphics.fill(getX(), getY(), getX() + MARK_WIDTH, getY() + getHeight(), TEXT_COLOR);
            case NONE -> {
            }
            }
            PickerRowLayout places = new PickerRowLayout(getContentX(), getContentRight(), row instanceof StatRow statRow && statRow.isUnderHeading());
            int middle = getContentYMiddle();
            if (row instanceof HeadingRow heading) {
                Identifier arrow = heading.opening() == Opening.CLOSED ? CHEVRON_RIGHT : CHEVRON_DOWN;
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, arrow, places.arrowX(), middle - PickerRowLayout.ARROW_SIZE / 2, PickerRowLayout.ARROW_SIZE, PickerRowLayout.ARROW_SIZE);
            }
            if (icon != null) {
                graphics.fakeItem(icon, places.iconX(), middle - PickerRowLayout.ICON_SIZE / 2);
            }
            if (typeSprite != null) {
                int size = PickerRowLayout.TYPE_SPRITE_SIZE;
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, typeSprite, places.typeSpriteX(), middle - size / 2, size, size);
            }
            int labelWidth = places.labelWidth(font.width(modName));
            graphics.textRenderer().acceptScrolling(text, places.textX(), places.textX(), places.textRight(labelWidth), getY(), getY() + getHeight());
            int labelX = places.labelX(labelWidth);
            graphics.textRenderer().acceptScrolling(modName, labelX, labelX, labelX + labelWidth, getY(), getY() + getHeight());
        }

        /** Opens or closes a heading, or picks a stat. */
        private void activate() {
            switch (row) {
            case HeadingRow heading -> {
                state.toggle(heading);
                // NeoForge gives every entry a field named list, so the plain name would not mean the screen's
                StatPickerScreen.this.list.showRows();
                StatPickerScreen.this.list.focusHeading(heading);
            }
            case StatRow statRow -> pick(statRow.stat().statId());
            }
        }

        /**
         * Activates the row on a click with the left button, as vanilla's buttons do.
         *
         * @param event the click
         * @param doubleClick whether it is the second of a double click
         * @return whether it was the left button
         */
        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
                return false;
            }
            activate();
            return true;
        }

        /**
         * Keeps vanilla from focusing this row after a click. A click on a heading has just replaced all rows, so Enter would act on a row that is no longer shown.
         *
         * @return false
         */
        @Override
        public boolean shouldTakeFocusAfterInteraction() {
            return false;
        }

        /**
         * Activates the row on Enter and Space.
         *
         * @param event the key pressed
         * @return whether the row handled the key
         */
        @Override
        public boolean keyPressed(KeyEvent event) {
            if (event.isSelection()) {
                activate();
                return true;
            }
            return super.keyPressed(event);
        }

        /**
         * Names the row for the narrator.
         *
         * @return the name, a stat's always with its type, then the mod it comes from, then what the row shows besides it: whether the edited column has the stat and which others do; for a heading
         * also what activating it does
         */
        @Override
        public Component getNarration() {
            List<Component> parts = new ArrayList<>();
            switch (row) {
            case HeadingRow heading -> {
                parts.add(Component.translatable("narrator.select", text));
                addModName(parts);
                parts.add(Component.translatable(heading.opening() == Opening.ALL ? "scoreline.settings.collapse" : "scoreline.settings.expand"));
            }
            case StatRow statRow -> {
                parts.add(Component.translatable("narrator.select", nameAndType(statRow.stat())));
                addModName(parts);
                if (statRow.isSelected()) {
                    parts.add(Component.translatable("scoreline.picker.current"));
                }
            }
            }
            if (!columns.isEmpty()) {
                parts.add(Component.translatable("scoreline.picker.inColumns", columns));
            }
            return CommonComponents.joinForNarration(parts.toArray(Component[]::new));
        }

        /**
         * Adds the mod the row comes from to its narration.
         *
         * @param parts the narration's parts so far
         */
        private void addModName(List<Component> parts) {
            if (!modName.getString().isEmpty()) {
                parts.add(modName);
            }
        }
    }

    /** The rows of the selected tab. Every change replaces all rows, as that is fast enough for the thousands there are. */
    private final class StatList extends ObjectSelectionList<Row> {
        /**
         * Creates the empty list; {@link #repositionElements()} gives it its size.
         *
         * @param minecraft the game
         */
        StatList(Minecraft minecraft) {
            super(minecraft, StatPickerScreen.this.width, 0, 0, PickerRowLayout.ROW_HEIGHT);
            centerListVertically = false;
        }

        /** Replaces the rows with those of the selected tab and selects the edited column's stat. Keeps the scroll position, so a toggled heading stays in its place. */
        void showRows() {
            double scroll = scrollAmount();
            // clearEntries keeps the focused row, so Enter would act on one that is no longer shown
            setFocused(null);
            clearEntries();
            for (PickerRow pickerRow : state.rows(selected)) {
                Row row = new Row(pickerRow);
                addEntry(row);
                if (pickerRow instanceof StatRow statRow && statRow.isSelected()) {
                    setSelected(row);
                }
            }
            setScrollAmount(scroll);
        }

        /**
         * Gives the focus to the row that now stands for a heading, so the arrow keys go on from there after a toggle.
         *
         * @param heading the heading as it was before the toggle
         */
        void focusHeading(HeadingRow heading) {
            for (Row row : children()) {
                if (row.row instanceof HeadingRow other && other.isSameObject(heading)) {
                    setFocused(row);
                    return;
                }
            }
        }

        /** Scrolls to the edited column's stat, if the tab shows it. */
        void scrollToSelected() {
            Row row = getSelected();
            if (row != null) {
                centerScrollOn(row);
            }
        }

        /**
         * Calculates where the next row goes from the number of rows, as all have the same height. Vanilla sums the heights of all rows instead, and does so for every row added, which is slow for
         * thousands of stats.
         *
         * @return the y position below the last row
         */
        @Override
        public int getNextY() {
            return getY() + 2 - (int) scrollAmount() + getItemCount() * defaultEntryHeight;
        }

        /**
         * Takes the rows' width from the layout.
         *
         * @return the width in GUI pixels
         */
        @Override
        public int getRowWidth() {
            return bounds.rowWidth();
        }

        /**
         * Takes the rows' left edge from the layout.
         *
         * @return the first x of a row
         */
        @Override
        public int getRowLeft() {
            return bounds.rowLeft();
        }

        /**
         * Takes the scroll bar's place from the layout.
         *
         * @return the first x of the scroll bar
         */
        @Override
        protected int scrollBarX() {
            return bounds.scrollBarX();
        }

        /**
         * Draws nothing, as the screen draws the background across the whole column.
         *
         * @param graphics where the list draws
         */
        @Override
        protected void extractListBackground(GuiGraphicsExtractor graphics) {}

        /**
         * Draws nothing, as the screen draws the separators across the whole column.
         *
         * @param graphics where the list draws
         */
        @Override
        protected void extractListSeparators(GuiGraphicsExtractor graphics) {}
    }
}
