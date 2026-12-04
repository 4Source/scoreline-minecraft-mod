package io.github.foursource.scoreline.net;

/**
 * The fixed values of the Scoreline network protocol, shared by client and server.
 */
public final class Protocol {
    private Protocol() {}

    /**
     * The protocol version this code speaks; sent in the hello. Raised for each compatible change, such as a new payload type or a field appended to the hello; an incompatible change raises
     * NeoForge's channel version instead.
     */
    public static final int VERSION = 2;

    /**
     * The shortest refresh interval, in milliseconds: one game tick. Stats change at most once per tick and the client checks once per tick, so a shorter interval would ask for the same values again.
     * The lower bound of the server's setting, and the floor the client applies to any hello.
     */
    public static final int MIN_REFRESH_MILLIS = 50;

    /** Most stat IDs one request may carry; bounds what a client can make the server decode. */
    public static final int MAX_STAT_IDS = 16;

    /** Most characters one stat ID may have; bounds what a client can make the server decode. */
    public static final int MAX_STAT_ID_LENGTH = 256;

    /** Vanilla's stat name for play time, in ticks (20 per second). */
    public static final String PLAY_TIME = "minecraft.custom:minecraft.play_time";

    /** Vanilla's stat name for the number of deaths. */
    public static final String DEATHS = "minecraft.custom:minecraft.deaths";
}
