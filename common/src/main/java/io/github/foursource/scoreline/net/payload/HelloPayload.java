package io.github.foursource.scoreline.net.payload;

import java.util.List;
import java.util.Optional;

import io.github.foursource.scoreline.Constants;
import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.net.wire.ModName;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The first message of the protocol: the server sends it to a client that has Scoreline when the player joins, and again when the refresh interval or the texts in the player's language change.
 * <p>
 * It tells the client which protocol version the server speaks and how often to ask for stats. A client that never gets a hello assumes the server lacks Scoreline and sends nothing.
 * <p>
 * Wire format of protocol version 1 (fixed by {@code protocol/v1/hello.bin}): VarInt protocol version, VarInt refresh seconds. Protocol version 2 ({@code protocol/v2/hello.bin}) appends VarInt
 * refresh milliseconds; the seconds stay, rounded up, so a client before v0.4 never asks faster than announced. Later versions may append more fields; this decoder skips them, so older clients keep
 * working. Whether the milliseconds are there is read from the version, not from the bytes left: those could be a newer version's other field.
 * <p>
 * Protocol version 3 ({@code protocol/v3/hello.bin}) appends the mods and the descriptions of other mods' stats, each list as its count and then its entries, at most {@link Protocol#MAX_DEFINITIONS}
 * each. A description the client cannot show is left out when read.
 *
 * @param protocolVersion the protocol version the server speaks, see {@link Protocol#VERSION}
 * @param refreshMillis how many milliseconds the client waits between two requests while TAB is held
 * @param mods the mods that define stats, with their display names; empty below version 3
 * @param descriptions the stats other mods define, in the player's language; empty below version 3
 */
public record HelloPayload(int protocolVersion, int refreshMillis, List<ModName> mods, List<StatDescription> descriptions) implements CustomPacketPayload {
    /**
     * The payload type {@code scoreline:hello}; the receiver uses it to pick the handler.
     */
    public static final CustomPacketPayload.Type<HelloPayload> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "hello"));

    /**
     * Turns a hello into bytes and back. Written by hand rather than with {@code StreamCodec.composite}, because the decoder must skip fields it does not know.
     */
    public static final StreamCodec<ByteBuf, HelloPayload> STREAM_CODEC = StreamCodec.of(HelloPayload::encode, HelloPayload::decode);
    /** Turns the descriptions into bytes and back; those the client cannot show are left out when read. */
    private static final StreamCodec<ByteBuf, List<StatDescription>> DESCRIPTIONS_CODEC = StatDescription.STREAM_CODEC.apply(ByteBufCodecs.list(Protocol.MAX_DEFINITIONS))
            .map(read -> read.stream().flatMap(Optional::stream).toList(), written -> written.stream().map(Optional::of).toList());
    /** Turns the mods into bytes and back. */
    private static final StreamCodec<ByteBuf, List<ModName>> MODS_CODEC = ModName.STREAM_CODEC.apply(ByteBufCodecs.list(Protocol.MAX_DEFINITIONS));

    /**
     * Copies the lists, so the hello does not change with the caller's.
     */
    public HelloPayload {
        mods = List.copyOf(mods);
        descriptions = List.copyOf(descriptions);
    }

    /**
     * Writes a hello: only the fields its protocol version has.
     *
     * @param buffer the buffer to write to
     * @param value the hello
     */
    private static void encode(ByteBuf buffer, HelloPayload value) {
        ByteBufCodecs.VAR_INT.encode(buffer, value.protocolVersion());
        ByteBufCodecs.VAR_INT.encode(buffer, Math.ceilDiv(value.refreshMillis(), 1000));
        // A version-1 hello has no milliseconds, so a version-1 example still encodes to its golden file
        if (value.protocolVersion() >= 2) {
            ByteBufCodecs.VAR_INT.encode(buffer, value.refreshMillis());
        }
        if (value.protocolVersion() >= 3) {
            MODS_CODEC.encode(buffer, value.mods);
            DESCRIPTIONS_CODEC.encode(buffer, value.descriptions);
        }
    }

    /**
     * Reads a hello, and skips the fields of a newer version.
     *
     * @param buffer the buffer to read from
     * @return the hello
     */
    private static HelloPayload decode(ByteBuf buffer) {
        int protocolVersion = ByteBufCodecs.VAR_INT.decode(buffer);
        int refreshSeconds = ByteBufCodecs.VAR_INT.decode(buffer);
        // The long product cannot overflow; the clamp keeps a huge interval huge and turns a negative one into 0, which the client raises to its floor
        int refreshMillis = protocolVersion >= 2 ? ByteBufCodecs.VAR_INT.decode(buffer) : (int) Math.clamp(refreshSeconds * 1000L, 0, Integer.MAX_VALUE);

        List<ModName> mods = protocolVersion >= 3 ? MODS_CODEC.decode(buffer) : List.of();
        List<StatDescription> descriptions = protocolVersion >= 3 ? DESCRIPTIONS_CODEC.decode(buffer) : List.of();

        // A newer server may append fields after these. Minecraft drops the connection if a payload is not read to the end, so skip the rest instead of failing on it.
        buffer.skipBytes(buffer.readableBytes());

        return new HelloPayload(protocolVersion, refreshMillis, mods, descriptions);
    }

    /**
     * Returns the payload type {@code scoreline:hello}, which tells the receiver which handler gets this payload.
     *
     * @return {@link #TYPE}
     */
    @Override
    public CustomPacketPayload.Type<HelloPayload> type() {
        return TYPE;
    }
}
