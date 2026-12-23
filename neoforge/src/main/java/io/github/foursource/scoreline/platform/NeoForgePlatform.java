package io.github.foursource.scoreline.platform;

import java.util.Optional;

import io.github.foursource.scoreline.platform.services.Platform;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLLoader;

/**
 * The NeoForge implementation of {@link Platform}, registered in {@code META-INF/services}.
 */
public class NeoForgePlatform implements Platform {

    /**
     * Called by {@link java.util.ServiceLoader}, which needs a public no-arg constructor.
     */
    public NeoForgePlatform() {}

    @Override
    public String getName() {
        return "NeoForge";
    }

    @Override
    public boolean isDevelopmentEnvironment() {

        return !FMLLoader.getCurrent().isProduction();
    }

    @Override
    public Optional<String> modNameOf(String modId) {
        return ModList.get().getModContainerById(modId).map(c -> c.getModInfo().getDisplayName());
    }
}
