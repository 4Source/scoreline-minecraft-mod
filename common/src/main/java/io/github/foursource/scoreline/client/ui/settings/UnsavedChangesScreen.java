package io.github.foursource.scoreline.client.ui.settings;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;

/**
 * Asks, when the settings screen is left with changes pending, whether to save them: Save, Discard or Keep editing. Escape keeps editing.
 */
public final class UnsavedChangesScreen extends ConfirmScreen {
    /** The width of each of the three buttons, narrower than vanilla's 150 so three fit a small window. */
    private static final int BUTTON_WIDTH = 100;

    /** Saves the pending changes and leaves the settings screen. */
    private final Runnable save;
    /** Leaves the settings screen without saving. */
    private final Runnable discard;

    /**
     * Creates the question.
     *
     * @param save saves the pending changes and leaves the settings screen
     * @param discard leaves the settings screen without saving
     * @param keepEditing returns to the settings screen with its changes still pending; also run on Escape
     */
    public UnsavedChangesScreen(Runnable save, Runnable discard, Runnable keepEditing) {
        // ConfirmScreen calls its callback with false on Escape, and this screen has no button that calls it with true
        super(confirmed -> keepEditing.run(), Component.translatable("scoreline.settings.unsaved.title"), Component.translatable("scoreline.settings.unsaved.message"));
        this.save = save;
        this.discard = discard;
    }

    /**
     * Adds Save, Discard and Keep editing in place of vanilla's two buttons.
     *
     * @param buttonLayout the row the buttons go into
     */
    @Override
    protected void addButtons(LinearLayout buttonLayout) {
        buttonLayout.addChild(Button.builder(Component.translatable("scoreline.settings.save"), button -> save.run()).width(BUTTON_WIDTH).build());
        buttonLayout.addChild(Button.builder(Component.translatable("scoreline.settings.discard"), button -> discard.run()).width(BUTTON_WIDTH).build());
        buttonLayout.addChild(Button.builder(Component.translatable("scoreline.settings.keepEditing"), button -> callback.accept(false)).width(BUTTON_WIDTH).build());
    }
}
