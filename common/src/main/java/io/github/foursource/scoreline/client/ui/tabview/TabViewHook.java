package io.github.foursource.scoreline.client.ui.tabview;

import java.util.Optional;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.ScorelineCommon;

/**
 * Hands the {@link TabView} from the loader to the mixins that decide whether it shows, draw it and pass it the mouse wheel. Other code cannot reference a mixin class, and a mixin cannot be given
 * objects, so this one static holder connects them. Until a view is installed, the game shows and draws vanilla's list by its own rules and keeps the wheel.
 */
public class TabViewHook {
    private static @Nullable TabView view;

    /** Not created: the holder has only static members. */
    private TabViewHook() {}

    /**
     * Makes TAB show this view from the next frame on. Called once by the loader when the client has started.
     *
     * @param view the view to draw; replaces one installed before, with a warning
     */
    public static void install(TabView view) {
        if (TabViewHook.view != null) {
            ScorelineCommon.LOG.warn("Tab list view installed twice; the second one replaces the first");
        }
        TabViewHook.view = view;
        ScorelineCommon.LOG.debug("Tab list view installed: TAB now shows Scoreline's list instead of vanilla's");
    }

    /**
     * The view the mixin draws.
     *
     * @return the installed view, or empty before {@link #install}
     */
    public static Optional<TabView> installed() {
        return Optional.ofNullable(view);
    }

    /**
     * Hands the mouse wheel from the mixin to the installed view.
     *
     * @param wheel the wheel's steps; positive for up
     * @return {@code true} if the view took the wheel; {@code false} when the list is not shown or no view is installed, so the game uses the wheel as usual
     */
    public static boolean onScroll(int wheel) {
        if (view != null) {
            return view.onScroll(wheel);
        }
        return false;
    }

    /**
     * Asks the installed view whether it has a stat column to show.
     *
     * @return {@code true} if it has at least one; {@code false} also when no view is installed, so vanilla's rule for showing the list stays
     */
    public static boolean hasStatColumns() {
        Optional<TabView> view = TabViewHook.installed();
        if (view.isPresent()) {
            return view.get().hasStatColumns();
        }
        return false;
    }
}
