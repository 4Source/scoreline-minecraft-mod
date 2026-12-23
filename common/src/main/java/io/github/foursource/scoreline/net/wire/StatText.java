package io.github.foursource.scoreline.net.wire;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.net.Protocol;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;

/**
 * A text of a stat: a translation key, and the text for a client that has no translation of it.
 *
 * @param key the translation key, at most {@link Protocol#MAX_KEY_LENGTH} characters when it travels
 * @param fallback the text in the language the server picked for the player; {@code null} for Minecraft's own stats, which every client can translate, and for a key the server has no text for
 */
public record StatText(String key, @Nullable String fallback) {
    /** Turns a key into bytes and back; a key has the same limit wherever the text is used. */
    private static final StreamCodec<ByteBuf, String> KEY_CODEC = WireCodecs.utf8(Protocol.MAX_KEY_LENGTH);

    /**
     * Makes the text to show: the client's own translation of the key if it has one, else the fallback, else the key.
     *
     * @return the text as a component
     */
    public Component component() {
        if (fallback != null) {
            return Component.translatableWithFallback(key, fallback);
        }
        else {
            return Component.translatable(key);
        }
    }

    /**
     * Makes a codec for a text that travels: the key, then the fallback. An empty fallback stands for none, so a text without one costs a single byte and needs no flag. A factory, because names and
     * units have different limits.
     *
     * @param maxTextBytes the most UTF-8 bytes of the fallback, such as {@link Protocol#MAX_TEXT_BYTES} or {@link Protocol#MAX_UNIT_BYTES}
     * @return the codec
     */
    public static StreamCodec<ByteBuf, StatText> streamCodec(int maxTextBytes) {
        StreamCodec<ByteBuf, String> fallbackCodec = WireCodecs.utf8(maxTextBytes);
        return StreamCodec.of((ByteBuf buffer, StatText text) -> {
            KEY_CODEC.encode(buffer, text.key);
            fallbackCodec.encode(buffer, text.fallback == null ? "" : text.fallback);
        }, (ByteBuf buffer) -> {
            // The key first, as it was written
            String key = KEY_CODEC.decode(buffer);
            String fallback = fallbackCodec.decode(buffer);
            // Empty is read as none, also where a server sent an empty text: the key then stands in its place
            return new StatText(key, fallback.isEmpty() ? null : fallback);
        });
    }
}
