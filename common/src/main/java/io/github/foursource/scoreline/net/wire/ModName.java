package io.github.foursource.scoreline.net.wire;

import io.github.foursource.scoreline.net.Protocol;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * The display name of a mod that defines stats, for the stat picker on a client that does not have the mod.
 *
 * @param modId the mod's ID, the namespace of its definitions; at most {@link Protocol#MAX_DEFINITION_ID_LENGTH} characters when it travels
 * @param name the name the mod shows, else its ID; at most {@link Protocol#MAX_MOD_NAME_BYTES} UTF-8 bytes when it travels
 */
public record ModName(String modId, String name) {
    /** Turns a mod's ID into bytes and back. */
    private static final StreamCodec<ByteBuf, String> MOD_ID_CODEC = WireCodecs.utf8(Protocol.MAX_DEFINITION_ID_LENGTH);

    /** Turns a mod's display name into bytes and back. */
    private static final StreamCodec<ByteBuf, String> NAME_CODEC = WireCodecs.utf8(Protocol.MAX_MOD_NAME_BYTES);

    /**
     * Turns a mod's name into bytes and back: the ID, then the name. A text over its limit is a {@code DecoderException}.
     */
    public static final StreamCodec<ByteBuf, ModName> STREAM_CODEC = StreamCodec.of(ModName::encode, ModName::decode);

    /**
     * Writes a mod's name.
     *
     * @param buffer the buffer to write to
     * @param modName the mod's name
     */
    private static void encode(ByteBuf buffer, ModName modName) {
        MOD_ID_CODEC.encode(buffer, modName.modId);
        NAME_CODEC.encode(buffer, modName.name);
    }

    /**
     * Reads a mod's name.
     *
     * @param buffer the buffer to read from
     * @return the mod's name
     */
    private static ModName decode(ByteBuf buffer) {
        String modId = MOD_ID_CODEC.decode(buffer);
        String name = NAME_CODEC.decode(buffer);
        return new ModName(modId, name);
    }
}
