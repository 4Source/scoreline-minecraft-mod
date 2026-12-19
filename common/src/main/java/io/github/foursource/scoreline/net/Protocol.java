package io.github.foursource.scoreline.net;

/**
 * The fixed values of the Scoreline network protocol, shared by client and server.
 */
public final class Protocol {
    /** Never called: the class has only constants. */
    private Protocol() {}

    /**
     * The protocol version this code speaks; sent in the hello. Raised for each compatible change, such as a new payload type or a field appended to the hello; an incompatible change raises
     * NeoForge's channel version instead.
     */
    public static final int VERSION = 3;

    /**
     * The shortest refresh interval, in milliseconds: one game tick. Stats change at most once per tick and the client checks once per tick, so a shorter interval would ask for the same values again.
     * The lower bound of the server's setting, and the floor the client applies to any hello.
     */
    public static final int MIN_REFRESH_MILLIS = 50;

    /** Most stat IDs one request may carry; bounds what a client can make the server decode. */
    public static final int MAX_STAT_IDS = 16;

    /** Most characters one stat ID may have; bounds what a client can make the server decode. */
    public static final int MAX_STAT_ID_LENGTH = 256;

    /** Most stat definitions of other mods one server takes; those past it are left out, with a warning. Bounds what a client has to take in about them. */
    public static final int MAX_DEFINITIONS = 1000;

    /** Most UTF-8 bytes of a stat's name or type in the hello. In bytes, not characters, so a name in Chinese cannot take three times the room. */
    public static final int MAX_TEXT_BYTES = 80;

    /** Most UTF-8 bytes of a unit in the hello, such as {@code g} or {@code km/h}. */
    public static final int MAX_UNIT_BYTES = 16;

    /** Most UTF-8 bytes of a mod's display name in the hello. */
    public static final int MAX_MOD_NAME_BYTES = 64;

    /**
     * Most characters of a translation key in the hello. Repeats the API's limit on purpose: the API's may grow for mods one day, the wire's only with a protocol version.
     */
    public static final int MAX_KEY_LENGTH = 64;

    /**
     * Most characters of an ID in the hello: a definition's, an icon's, a target's, and a mod's ID. Repeats the API's limit on purpose, as {@link #MAX_KEY_LENGTH} does.
     */
    public static final int MAX_DEFINITION_ID_LENGTH = 64;
}
