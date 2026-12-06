package io.github.foursource.scoreline.client.ui.settings;

import java.util.function.Function;

import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.ControllerBuilder;
import dev.isxander.yacl3.api.controller.EnumControllerBuilder;
import dev.isxander.yacl3.api.controller.IntegerSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.TickBoxControllerBuilder;
import io.github.foursource.scoreline.settings.Setting;
import io.github.foursource.scoreline.settings.Setting.BooleanSetting;
import io.github.foursource.scoreline.settings.Setting.EnumSetting;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Builds the settings screen with YACL from a {@link SettingsScreenContent}; decides nothing itself.
 * <p>
 * The only class that names YACL's types. YACL is an optional mod, so this class may only be loaded when YACL is installed.
 */
public final class YaclSettingsScreenFactory {
    private YaclSettingsScreenFactory() {}

    /**
     * Builds the screen: one tab per category, one option per entry.
     *
     * @param content what the screen holds
     * @param parent the screen to return to when this one closes, normally the mod list
     * @return the settings screen
     */
    public static Screen create(SettingsScreenContent content, Screen parent) {
        YetAnotherConfigLib.Builder screen = YetAnotherConfigLib.createBuilder().title(Component.translatable("scoreline.settings.title"));
        for (SettingsCategory category : content.categories()) {
            ConfigCategory.Builder tab = ConfigCategory.createBuilder().name(Component.translatable(category.nameKey()));
            for (SettingEntry<?> entry : category.entries()) {
                tab.option(option(entry));
            }
            screen.category(tab.build());
        }
        // Nothing to do on save: YACL calls each changed option's setter first, and every setter has saved already
        return screen.save(() -> {
        }).build().generateScreen(parent);
    }

    /**
     * One option, bound to the entry's functions; YACL's reset button goes back to the setting's default.
     *
     * @param entry the setting and its functions
     * @param <T> the setting's value type
     * @return the option
     */
    private static <T> Option<T> option(SettingEntry<T> entry) {
        Setting<T> setting = entry.setting();
        Option.Builder<T> builder = Option.<T>createBuilder().name(Component.translatable(setting.nameKey())).description(OptionDescription.of(Component.translatable(setting.descriptionKey())))
                .binding(setting.defaultValue(), entry.current(), entry.change());
        return builder.controller(controller(setting)).build();
    }

    /**
     * The control for a setting: a tick box, a slider or a button that cycles through the choices.
     *
     * @param setting the setting
     * @param <T> the setting's value type
     * @return a function that builds the control for the option
     */
    private static <T> Function<Option<T>, ControllerBuilder<T>> controller(Setting<T> setting) {
        return switch (setting) {
        case BooleanSetting b -> cast(booleanController());
        case IntegerSetting i -> cast(integerController(i));
        case EnumSetting<?> e -> cast(enumController(e));
        };
    }

    /**
     * Gives a control function the option's own type. Safe, because each kind of setting fixes {@code T}: a {@code BooleanSetting} is a {@code Setting<Boolean>}, and so on. Java cannot see that
     * through the {@code switch}, and refuses a direct cast between two different type arguments, so the cast goes through wildcards.
     *
     * @param controller the control function of one kind of setting
     * @param <T> the setting's value type
     * @return the same function
     */
    @SuppressWarnings("unchecked")
    private static <T> Function<Option<T>, ControllerBuilder<T>> cast(Function<? extends Option<?>, ? extends ControllerBuilder<?>> controller) {
        return (Function<Option<T>, ControllerBuilder<T>>) controller;
    }

    /**
     * A tick box.
     *
     * @return the control function
     */
    private static Function<Option<Boolean>, ControllerBuilder<Boolean>> booleanController() {
        return TickBoxControllerBuilder::create;
    }

    /**
     * A slider over the setting's range in its steps, with the value and its unit.
     *
     * @param setting the setting
     * @return the control function
     */
    private static Function<Option<Integer>, ControllerBuilder<Integer>> integerController(IntegerSetting setting) {
        return opt -> IntegerSliderControllerBuilder.create(opt).range(setting.min(), setting.max()).step(setting.step()).formatValue(v -> SettingValueTexts.of(setting, v));
    }

    /**
     * A button that cycles through the enum's choices, each shown with its translated name.
     *
     * @param setting the setting
     * @param <E> the enum
     * @return the control function
     */
    private static <E extends Enum<E>> Function<Option<E>, ControllerBuilder<E>> enumController(EnumSetting<E> setting) {
        return opt -> EnumControllerBuilder.create(opt).enumClass(setting.type()).formatValue(value -> SettingValueTexts.of(setting, value));
    }
}
