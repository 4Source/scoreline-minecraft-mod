package io.github.foursource.scoreline.net.wire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;

public class StatTextTest {
    /**
     * Bug: the key shown in place of the name on a client without the mod, or the fallback shown although the client has its own translation
     */
    @Test
    void t710_componentFallsBackToTheText() {
        assertEquals(Component.translatableWithFallback("stat.questmod.done", "Quests Done"), new StatText("stat.questmod.done", "Quests Done").component());
        assertEquals(Component.translatable("stat.minecraft.jump"), new StatText("stat.minecraft.jump", null).component());
        assertEquals("Quests Done", new StatText("stat.questmod.done", "Quests Done").component().getString(), "a key no language has");
        assertEquals("stat.questmod.done", new StatText("stat.questmod.done", null).component().getString(), "a key no language has, without a fallback");
    }

    /**
     * Bug: a text the server lacks refused when the hello is written, or read back as an empty name in place of the key
     */
    @Test
    void t683_textWithoutFallbackTravelsAsAnEmptyOne() {
        StreamCodec<ByteBuf, StatText> codec = StatText.streamCodec(80);
        ByteBuf buffer = Unpooled.buffer();
        codec.encode(buffer, new StatText("stat.questmod.done", null));
        codec.encode(buffer, new StatText("stat.questmod.done", ""));
        int keyBytes = 1 + "stat.questmod.done".length();

        assertEquals(2 * (keyBytes + 1), buffer.readableBytes(), "the key, then a length of 0, each time");
        assertEquals(0, buffer.getByte(keyBytes));
        assertEquals(new StatText("stat.questmod.done", null), codec.decode(buffer));
        assertEquals(new StatText("stat.questmod.done", null), codec.decode(buffer));
    }

    /**
     * Bug: the limit given to the factory ignored, so a unit may take as many bytes as a name
     */
    @Test
    void t688_codecTakesTheTextUpToTheLimitItWasMadeWith() {
        StreamCodec<ByteBuf, StatText> codec = StatText.streamCodec(3);
        ByteBuf buffer = Unpooled.buffer();
        codec.encode(buffer, new StatText("unit.questmod.gold", "abc"));
        assertEquals(new StatText("unit.questmod.gold", "abc"), codec.decode(buffer));

        ByteBuf tooLong = Unpooled.buffer();
        StatText.streamCodec(4).encode(tooLong, new StatText("unit.questmod.gold", "abcd"));
        assertThrows(DecoderException.class, () -> codec.decode(tooLong));
    }
}
