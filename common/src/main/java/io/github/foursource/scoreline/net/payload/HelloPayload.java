package io.github.foursource.scoreline.net.payload;

import io.github.foursource.scoreline.Constants;
import io.github.foursource.scoreline.net.Protocol;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The first message of the protocol: the server sends it to a client that has Scoreline when the player joins.
 * <p>
 * It tells the client which protocol version the server speaks and how often to ask for stats. A client that never gets a hello assumes the server lacks Scoreline and sends nothing.
 * <p>
 * Wire format of protocol version 1 (fixed by {@code protocol/v1/hello.bin}): VarInt protocol version, VarInt refresh seconds. Protocol version 2 ({@code protocol/v2/hello.bin}) appends VarInt
 * refresh milliseconds; the seconds stay, rounded up, so a client before v0.4 never asks faster than announced. Later versions may append more fields; this decoder skips them, so older clients keep
 * working. Whether the milliseconds are there is read from the version, not from the bytes left: those could be a newer version's other field.
 *
 * @param protocolVersion the protocol version the server speaks, see {@link Protocol#VERSION}
 * @param refreshMillis how many milliseconds the client waits between two requests while TAB is held
 */
public record HelloPayload(int protocolVersion, int refreshMillis) implements CustomPacketPayload {
    /**
     * The payload type {@code scoreline:hello}; the receiver uses it to pick the handler.
     */
    public static final CustomPacketPayload.Type<HelloPayload> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Constants.MOD_ID, "hello"));

    /**
     * Turns a hello into bytes and back. Written by hand rather than with {@code StreamCodec.composite}, because the decoder must skip fields it does not know.
     */
    public static final StreamCodec<ByteBuf, HelloPayload> STREAM_CODEC = StreamCodec.of(HelloPayload::encode, HelloPayload::decode);

    private static void encode(ByteBuf buffer, HelloPayload value) {
        ByteBufCodecs.VAR_INT.encode(buffer, value.protocolVersion());
        ByteBufCodecs.VAR_INT.encode(buffer, Math.ceilDiv(value.refreshMillis(), 1000));
        // A version-1 hello has no milliseconds, so a version-1 example still encodes to its golden file
        if (value.protocolVersion() >= 2) {
            ByteBufCodecs.VAR_INT.encode(buffer, value.refreshMillis());
        }
    }

    private static HelloPayload decode(ByteBuf buffer) {
        int protocolVersion = ByteBufCodecs.VAR_INT.decode(buffer);
        int refreshSeconds = ByteBufCodecs.VAR_INT.decode(buffer);
        // The long product cannot overflow; the clamp keeps a huge interval huge and turns a negative one into 0, which the client raises to its floor
        int refreshMillis = protocolVersion >= 2 ? ByteBufCodecs.VAR_INT.decode(buffer) : (int) Math.clamp(refreshSeconds * 1000L, 0, Integer.MAX_VALUE);

        // A newer server may append fields after these. Minecraft drops the connection if a payload is not read to the end, so skip the rest instead of failing on it.
        buffer.skipBytes(buffer.readableBytes());

        return new HelloPayload(protocolVersion, refreshMillis);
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
