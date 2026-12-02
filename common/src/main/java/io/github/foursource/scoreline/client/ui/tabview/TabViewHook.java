package io.github.foursource.scoreline.client.ui.tabview;

import java.util.Optional;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.ScorelineCommon;

/**
 * Hands the {@link TabView} from the loader to the mixin that draws it. Other code cannot reference a mixin class, and the mixin cannot be given objects, so this one static holder connects them.
 * Until a view is installed, the mixin draws vanilla's list.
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
}
