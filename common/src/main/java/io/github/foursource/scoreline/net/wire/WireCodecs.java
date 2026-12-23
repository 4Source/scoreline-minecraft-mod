package io.github.foursource.scoreline.net.wire;

import java.nio.charset.StandardCharsets;

import io.github.foursource.scoreline.net.Protocol;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * The codecs the parts of a payload share: texts limited in bytes, IDs, and parts with their length in front.
 */
final class WireCodecs {
    /** Never called: the class has only static members. */
    private WireCodecs() {}

    /**
     * Makes a codec for a text: its length in bytes as a VarInt, then its UTF-8 bytes. Minecraft's {@code ByteBufCodecs.stringUtf8} limits characters, which lets a text in Chinese take three times
     * the bytes.
     *
     * @param maxBytes the most bytes the text may take; more is an {@code EncoderException} when written and a {@code DecoderException} when read, as are bytes that are no valid UTF-8
     * @return the codec
     */
    public static StreamCodec<ByteBuf, String> utf8(int maxBytes) {
        return StreamCodec.of((ByteBuf buffer, String text) -> {
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > maxBytes) {
                throw new EncoderException("A text of " + bytes.length + " bytes is over its limit of " + maxBytes + ": " + text);
            }
            ByteBufCodecs.VAR_INT.encode(buffer, bytes.length);
            buffer.writeBytes(bytes);
        }, (ByteBuf buffer) -> {
            int length = ByteBufCodecs.VAR_INT.decode(buffer);
            // Checked before reading, so a length from a broken or hostile sender never decides how much is read
            if (length < 0 || length > maxBytes || length > buffer.readableBytes()) {
                throw new DecoderException("A text of " + length + " bytes, but the limit is " + maxBytes + " and " + buffer.readableBytes() + " bytes are left");
            }
            // Broken UTF-8 would be read as replacement characters of 3 bytes each, so the text could no longer be written within its limit
            if (!ByteBufUtil.isText(buffer, buffer.readerIndex(), length, StandardCharsets.UTF_8)) {
                throw new DecoderException("A text of " + length + " bytes that is no valid UTF-8");
            }
            return buffer.readCharSequence(length, StandardCharsets.UTF_8).toString();
        });
    }

    /**
     * Turns an ID into bytes and back: as a text of at most {@link Protocol#MAX_DEFINITION_ID_LENGTH} bytes. An ID with characters a resource cannot have, such as an upper-case letter, is a
     * {@code DecoderException}.
     */
    public static final StreamCodec<ByteBuf, Identifier> IDENTIFIER = utf8(Protocol.MAX_DEFINITION_ID_LENGTH).map(WireCodecs::toIdentifier, Identifier::toString);

    /**
     * Makes a codec for a part with its length in front: the length in bytes as a VarInt, then the content. The reader skips what is left of the part after the fields it knows, so a later version can
     * append a field. A length of 0, or one past the end of the buffer, is a {@code DecoderException}; every part has fields it cannot leave out.
     *
     * @param <T> what the part holds
     * @param content the codec of the content; it reads only from the part, never past it
     * @return the codec
     */
    public static <T> StreamCodec<ByteBuf, T> lengthPrefixed(StreamCodec<ByteBuf, T> content) {
        return StreamCodec.of((ByteBuf buffer, T value) -> {
            // The content is written to a buffer of its own first, as its length goes in front and is known only afterwards
            ByteBuf scratch = buffer.alloc().buffer();
            try {
                content.encode(scratch, value);
                int size = scratch.readableBytes();
                if (size <= 0) {
                    throw new EncoderException("A part without content, which the reader would refuse: " + value);
                }
                ByteBufCodecs.VAR_INT.encode(buffer, size);
                buffer.writeBytes(scratch);
            }
            finally {
                scratch.release();
            }
        }, (ByteBuf buffer) -> {
            int size = ByteBufCodecs.VAR_INT.decode(buffer);
            if (size <= 0 || size > buffer.readableBytes()) {
                throw new DecoderException("A part of " + size + " bytes, but only " + buffer.readableBytes() + " bytes are left");
            }
            // The slice moves the buffer past the whole part, whatever the content reads of it
            return content.decode(buffer.readSlice(size));
        });
    }

    /**
     * Reads an ID from a text that came over the network.
     *
     * @param text the text
     * @return the ID
     * @throws DecoderException if the text is no valid ID, so Minecraft's own exception for it does not reach the connection
     */
    private static Identifier toIdentifier(String text) {
        Identifier id = Identifier.tryParse(text);
        if (id == null) {
            throw new DecoderException("Not a valid ID: " + text);
        }
        return id;
    }
}
