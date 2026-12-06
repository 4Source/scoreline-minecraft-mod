package io.github.foursource.scoreline;

/**
 * Names that identify the mod, shared by all modules.
 */
public final class Constants {
    private Constants() {}

    /**
     * The mod ID; the namespace of all Scoreline identifiers.
     */
    public static final String MOD_ID = "scoreline";
    /**
     * The display name.
     */
    public static final String MOD_NAME = "Scoreline";
    /**
     * The mod ID of YACL (YetAnotherConfigLib), the optional mod that draws the settings screen; the same as {@code yacl_mod_id} in {@code gradle.properties}, which fills it into
     * {@code neoforge.mods.toml}.
     */
    public static final String YACL_MOD_ID = "yet_another_config_lib_v3";
}
