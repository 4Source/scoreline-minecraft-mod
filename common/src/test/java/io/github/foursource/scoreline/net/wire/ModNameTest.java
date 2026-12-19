package io.github.foursource.scoreline.net.wire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;

public class ModNameTest {
    /**
     * Writes two texts as a mod's name travels, without the codec's limits.
     *
     * @param modId the mod's ID
     * @param name the mod's display name
     * @return the bytes
     */
    private static ByteBuf bytesOf(String modId, String name) {
        ByteBuf buffer = Unpooled.buffer();
        WireCodecs.utf8(100).encode(buffer, modId);
        WireCodecs.utf8(100).encode(buffer, name);
        return buffer;
    }

    /**
     * Bug: the name written before the ID, or read in another order than written
     */
    @Test
    void t683_idTravelsBeforeTheName() {
        ModName mod = new ModName("shopmod", "Händler");
        ByteBuf buffer = Unpooled.buffer();

        ModName.STREAM_CODEC.encode(buffer, mod);

        assertArrayEquals(ByteBufUtil.getBytes(bytesOf("shopmod", "Händler")), ByteBufUtil.getBytes(buffer));
        assertEquals(mod, ModName.STREAM_CODEC.decode(buffer));
        assertEquals(0, buffer.readableBytes());
    }

    /**
     * Bug: an ID or a name at its limit refused, or one a byte over it read, so the mods take more of the hello than planned
     */
    @Test
    void t688_refusesAnIdOrANameOverItsLimit() {
        // 64 bytes each; the name has two bytes per character, so a limit in characters would not refuse the longer one below
        String longestId = "m".repeat(64);
        String longestName = "ä".repeat(32);
        assertEquals(new ModName(longestId, longestName), ModName.STREAM_CODEC.decode(bytesOf(longestId, longestName)));

        assertThrows(DecoderException.class, () -> ModName.STREAM_CODEC.decode(bytesOf(longestId + "m", longestName)), "an ID of 65 bytes");
        assertThrows(DecoderException.class, () -> ModName.STREAM_CODEC.decode(bytesOf(longestId, longestName + "n")), "a name of 65 bytes");
    }
}
