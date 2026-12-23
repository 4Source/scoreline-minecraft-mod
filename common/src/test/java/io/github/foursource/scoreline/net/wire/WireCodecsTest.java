package io.github.foursource.scoreline.net.wire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HexFormat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public class WireCodecsTest {
    /** A part of one VarInt, so a part's length and its content are easy to tell apart. Made for each test, not once when the class loads, so a broken factory fails each test. */
    private final StreamCodec<ByteBuf, Integer> part = WireCodecs.lengthPrefixed(ByteBufCodecs.VAR_INT);

    /**
     * Writes VarInts one after the other.
     *
     * @param values the values
     * @return a buffer with them
     */
    private static ByteBuf varInts(int... values) {
        ByteBuf buffer = Unpooled.buffer();
        for (int value : values) {
            ByteBufCodecs.VAR_INT.encode(buffer, value);
        }
        return buffer;
    }

    /**
     * Bug: a part written without its length, or with the length of something else, so a reader cannot skip it
     */
    @Test
    void t683_partHasItsLengthInFront() {
        ByteBuf buffer = Unpooled.buffer();

        part.encode(buffer, 300);

        // 300 takes two bytes as a VarInt
        assertEquals(varInts(2, 300), buffer);
        assertEquals(300, part.decode(buffer));
    }

    /**
     * Bug: a part without content written, which every reader refuses, so the hello ends the connection of every player
     */
    @Test
    void t683_partRefusesToWriteNoContent() {
        StreamCodec<ByteBuf, Integer> nothing = WireCodecs.lengthPrefixed(StreamCodec.of((buffer, value) -> {
        }, buffer -> 0));

        assertThrows(EncoderException.class, () -> nothing.encode(Unpooled.buffer(), 1));
    }

    /**
     * Bug: a later version's field after the known ones read as the start of the next part
     */
    @Test
    void t686_partSkipsBytesLeftInIt() {
        ByteBuf buffer = varInts(4, 300, 7, 8, 5);

        assertEquals(300, part.decode(buffer));
        assertEquals(5, ByteBufCodecs.VAR_INT.decode(buffer), "the byte after the part");
    }

    /**
     * Bug: an empty part read with the bytes of the next one, a negative length or one past the end crashing the client with Netty's exception
     */
    @ParameterizedTest
    @ValueSource(ints = { 0, -1, 3 })
    void t688_partRefusesALengthOfZeroOrBeyondTheBuffer(int length) {
        // Two bytes follow the length
        assertThrows(DecoderException.class, () -> part.decode(varInts(length, 300)));
    }

    /**
     * Bug: a text over its limit written, which every reader refuses, so the hello ends the connection of every player
     */
    @Test
    void t683_textRefusesToWriteOverItsLimit() {
        StreamCodec<ByteBuf, String> text = WireCodecs.utf8(3);
        ByteBuf buffer = Unpooled.buffer();
        text.encode(buffer, "钻");

        assertEquals(varInts(3), buffer.readSlice(1), "3 bytes are within the limit");
        assertThrows(EncoderException.class, () -> text.encode(Unpooled.buffer(), "钻a"));
    }

    /**
     * Bug: a negative length, or one within the limit but past the end of the buffer, crashing the client with Netty's exception
     */
    @ParameterizedTest
    @ValueSource(ints = { -1, 3 })
    void t688_textRefusesANegativeLengthOrOneBeyondTheBuffer(int length) {
        ByteBuf buffer = varInts(length);
        buffer.writeBytes(new byte[] { 'a', 'b' });

        assertThrows(DecoderException.class, () -> WireCodecs.utf8(80).decode(buffer));
    }

    /**
     * Bug: broken UTF-8 read as replacement characters, which take more bytes than were sent, so the text no longer fits its limit
     */
    @ParameterizedTest
    @ValueSource(strings = { "ff", "c3", "eda080", "c080" })
    void t688_textRefusesBytesThatAreNoUtf8(String hex) {
        byte[] bytes = HexFormat.of().parseHex(hex);
        ByteBuf buffer = varInts(bytes.length);
        buffer.writeBytes(bytes);

        assertThrows(DecoderException.class, () -> WireCodecs.utf8(80).decode(buffer));
    }
}
