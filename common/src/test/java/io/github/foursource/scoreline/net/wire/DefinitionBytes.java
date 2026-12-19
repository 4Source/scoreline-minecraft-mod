package io.github.foursource.scoreline.net.wire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.minecraft.network.codec.ByteBufCodecs;

/**
 * Test helper: builds the bytes of stat descriptions no encoder would write, such as those of a newer server or a broken one.
 * <p>
 * A description's bytes are its length, then its content. The methods change the content of a correct one, and {@link #withLength} puts a fitting length in front again. No method knows where a field
 * stands or which number an enum constant has: {@link #differingByte} finds the byte from two descriptions that differ only in that field.
 */
public final class DefinitionBytes {
    /** Never called: the class has only static methods. */
    private DefinitionBytes() {}

    /**
     * Encodes a description.
     *
     * @param description the description
     * @return its length and its content
     */
    public static byte[] encode(StatDescription description) {
        ByteBuf buffer = Unpooled.buffer();
        StatDescription.STREAM_CODEC.encode(buffer, Optional.of(description));
        return ByteBufUtil.getBytes(buffer);
    }

    /**
     * Encodes a description without the length in front, and checks that the length is that of the content.
     *
     * @param description the description
     * @return its content
     */
    public static byte[] contentOf(StatDescription description) {
        ByteBuf buffer = Unpooled.wrappedBuffer(encode(description));
        int length = ByteBufCodecs.VAR_INT.decode(buffer);
        assertEquals(buffer.readableBytes(), length, () -> "the length in front of " + description);
        return ByteBufUtil.getBytes(buffer);
    }

    /**
     * Puts the length in front of a content.
     *
     * @param content the content
     * @return the description's bytes
     */
    public static byte[] withLength(byte[] content) {
        ByteBuf buffer = Unpooled.buffer();
        ByteBufCodecs.VAR_INT.encode(buffer, content.length);
        buffer.writeBytes(content);
        return ByteBufUtil.getBytes(buffer);
    }

    /**
     * Finds the one byte in which the contents of two descriptions differ, so the byte of the field the two differ in.
     *
     * @param one a description
     * @param other the same one with another value in one field that takes one byte
     * @return the byte's index in the content
     */
    public static int differingByte(StatDescription one, StatDescription other) {
        byte[] a = contentOf(one);
        byte[] b = contentOf(other);
        assertEquals(a.length, b.length, "the two should differ only in a field of one byte");
        List<Integer> differing = new ArrayList<>();
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) {
                differing.add(i);
            }
        }
        assertEquals(1, differing.size(), () -> "the two should differ in one byte, not in those at " + differing);
        return differing.getFirst();
    }

    /**
     * Encodes a description with one byte of its content changed.
     *
     * @param description the description
     * @param index the byte's index in the content, see {@link #differingByte}
     * @param value the new value, from 0 to 255
     * @return the description's bytes, with a fitting length
     */
    public static byte[] withByte(StatDescription description, int index, int value) {
        byte[] content = contentOf(description);
        content[index] = (byte) value;
        return withLength(content);
    }

    /**
     * Encodes a description with one of its texts replaced, whatever the new one's length.
     *
     * @param description the description
     * @param text the text to replace; must occur once, as a whole field, and have at most 127 bytes
     * @param replacement the text to put there; at most 127 bytes, so its length takes one byte too
     * @return the description's bytes, with a fitting length
     */
    public static byte[] withText(StatDescription description, String text, String replacement) {
        String content = latin1(contentOf(description));
        String field = field(text);
        int index = content.indexOf(field);
        assertTrue(index >= 0 && content.indexOf(field, index + 1) < 0, () -> "'" + text + "' should be one field of " + description);
        if (formatContentOf(description).contains(field)) {
            // The format has a length of its own, which has to fit the new text too
            return withFormatContent(description, formatContentOf(description).replace(field, field(replacement)).getBytes(StandardCharsets.ISO_8859_1));
        }
        return withLength(content.replace(field, field(replacement)).getBytes(StandardCharsets.ISO_8859_1));
    }

    /**
     * Encodes a description with the content of its format replaced, and a fitting length in front of the format.
     *
     * @param description the description
     * @param formatContent the format's new content, at most 127 bytes, so its length takes one byte too
     * @return the description's bytes, with a fitting length
     */
    public static byte[] withFormatContent(StatDescription description, byte[] formatContent) {
        assertTrue(formatContent.length <= 127, "the format's length takes more than one byte");
        String content = latin1(contentOf(description));
        String format = (char) formatContentOf(description).length() + formatContentOf(description);
        int index = content.indexOf(format);
        assertTrue(index >= 0 && content.indexOf(format, index + 1) < 0, () -> "the format should occur once in " + description);
        String changed = (char) formatContent.length + latin1(formatContent);
        return withLength(content.replace(format, changed).getBytes(StandardCharsets.ISO_8859_1));
    }

    /**
     * Encodes a description's format without the length in front, and checks that the length is that of the content and takes one byte.
     *
     * @param description the description
     * @return the format's content, one character per byte
     */
    private static String formatContentOf(StatDescription description) {
        ByteBuf buffer = Unpooled.buffer();
        ValueFormat.STREAM_CODEC.encode(buffer, description.format());
        int length = buffer.readUnsignedByte();
        assertEquals(buffer.readableBytes(), length, () -> "the one byte of length in front of the format of " + description);
        return latin1(ByteBufUtil.getBytes(buffer));
    }

    /**
     * Turns bytes into a text of one character per byte, so String's search works on bytes.
     *
     * @param bytes the bytes
     * @return the text
     */
    private static String latin1(byte[] bytes) {
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    /**
     * Turns a text into a field: its length in bytes, then its UTF-8 bytes.
     *
     * @param text the text, at most 127 bytes
     * @return the field, one character per byte
     */
    private static String field(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        assertTrue(bytes.length <= 127, () -> "the length of '" + text + "' takes more than one byte");
        return (char) bytes.length + new String(bytes, StandardCharsets.ISO_8859_1);
    }
}
