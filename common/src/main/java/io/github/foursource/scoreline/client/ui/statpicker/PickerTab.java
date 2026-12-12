package io.github.foursource.scoreline.client.ui.statpicker;

/**
 * The stat picker's tabs, in the order they are shown; they are those of vanilla's statistics screen and carry its names.
 */
public enum PickerTab {
    /** The stats that count no object, such as the play time. */
    GENERAL("stat.generalButton"),
    /** The stats of items and blocks. */
    ITEMS("stat.itemsButton"),
    /** The stats of mobs. */
    MOBS("stat.mobsButton");

    /** The translation key of the tab's title, one of vanilla's. */
    private final String nameKey;

    /**
     * Creates a tab.
     *
     * @param nameKey the translation key of its title
     */
    PickerTab(String nameKey) {
        this.nameKey = nameKey;
    }

    /**
     * The tab's title.
     *
     * @return its translation key
     */
    public String nameKey() {
        return nameKey;
    }
}
