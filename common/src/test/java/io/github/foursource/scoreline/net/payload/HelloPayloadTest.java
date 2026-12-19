package io.github.foursource.scoreline.net.payload;

import io.github.foursource.scoreline.net.wire.DefinitionBytes;
import io.github.foursource.scoreline.net.wire.ModName;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.github.foursource.scoreline.net.wire.StatTarget;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.foursource.scoreline.api.StatAbout.Scope;
import io.github.foursource.scoreline.api.StatAbout.Sort;
import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.api.StatKind;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;

public class HelloPayloadTest {
    /** The fields of a version-3 hello before the mods: the version, the seconds and the milliseconds. */
    private static final byte[] V3_START = varInts(3, 2, 2000);

    private static final ModName QUEST_MOD = new ModName("questmod", "Quest Mod");

    /** A general stat with a type, a unit and an icon. */
    private static final StatDescription GOLD = new StatDescription(Identifier.parse("questmod:gold_earned"), StatKind.GAUGE, new StatText("stat.questmod.gold", "Gold Earned"),
            new StatText("type.questmod.money", "Money"), new ValueFormat(Form.DECIMALS, 2, new StatText("unit.questmod.gold", "%s g")), null, Identifier.parse("minecraft:gold_ingot"));
    /** A stat about the items in a tag. */
    private static final StatDescription SOLD = new StatDescription(Identifier.parse("shopmod:times_sold"), StatKind.COUNTER, null, new StatText("type.shopmod.sold", "Times Sold"),
            ValueFormat.of(Form.NUMBER), new StatTarget(Sort.ITEM, Scope.TAG, Identifier.parse("minecraft:swords")), null);
    /** A stat about every mob. */
    private static final StatDescription RIDDEN = new StatDescription(Identifier.parse("questmod:time_ridden"), StatKind.COUNTER, null, new StatText("type.questmod.ridden", "Time Ridden"),
            new ValueFormat(Form.TIME, 0, null), new StatTarget(Sort.MOB, Scope.EVERY, null), null);

    /** The bytes of the given ints, each written as a VarInt, so a test can build a hello the encoder would never write. */
    private static byte[] varInts(int... values) {
        ByteBuf buffer = Unpooled.buffer();
        for (int value : values) {
            ByteBufCodecs.VAR_INT.encode(buffer, value);
        }
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.readBytes(bytes);
        return bytes;
    }

    /**
     * Bug: field order or width differs from the documented format; a type ID that matches neither the handler nor the golden file's name
     */
    @Test
    void t27_helloMatchesGoldenV1() throws IOException {
        HelloPayload hello = new HelloPayload(1, 2000, List.of(), List.of());
        byte[] golden = PayloadBytes.readGolden(1, "hello");

        // The encoder writes exactly the stored bytes ...
        assertArrayEquals(golden, PayloadBytes.encode(HelloPayload.STREAM_CODEC, hello));
        // ... and the stored bytes decode back to the same message
        assertEquals(hello, PayloadBytes.decode(HelloPayload.STREAM_CODEC, golden));
        // Compared with a literal, so a typo in the TYPE constant is caught too
        assertEquals("scoreline:hello", hello.type().id().toString());
    }

    /**
     * Bug: a newer server's longer hello makes older clients fail
     */
    @Test
    void t28_helloSkipsUnknownTrailingBytes() throws IOException {
        // A v1 hello followed by fields a newer server might append
        ByteBuf buffer = Unpooled.wrappedBuffer(PayloadBytes.readGolden(1, "hello"), new byte[] { 7, 8, 9 });

        assertEquals(new HelloPayload(1, 2000, List.of(), List.of()), HelloPayload.STREAM_CODEC.decode(buffer));
        // Minecraft drops the connection if a payload is not read to the end
        assertEquals(0, buffer.readableBytes());
    }

    /**
     * Bug: the hand-written codec writes one byte per field; T-27's 01 02 reads the same as a byte or a VarInt
     */
    @Test
    void t59_helloWritesFieldsAsVarInts() {
        HelloPayload hello = new HelloPayload(300, 200, List.of(), List.of());
        // VarInt: 7 bits per byte, low bits first, top bit set while more bytes follow.
        // 300 = 0b10_0101100 → 0x2C | 0x80, then 0x02. Seconds: 200 ms rounded up is 1 → 0x01. 200 = 0b1_1001000 → 0x48 | 0x80, then 0x01.
        // From version 3 on the two counts follow, here of no mods and no definitions.
        byte[] expected = { (byte) (0x2C | 0x80), 0x02, 0x01, (byte) (0x48 | 0x80), 0x01, 0x00, 0x00 };

        assertArrayEquals(expected, PayloadBytes.encode(HelloPayload.STREAM_CODEC, hello));
        assertEquals(hello, PayloadBytes.decode(HelloPayload.STREAM_CODEC, expected));
    }

    /**
     * Bug: the golden hello built from a setting, so a later default change alters a released example (spec: they never change)
     */
    @ParameterizedTest(name = "v{0}/hello.bin is ({0}, {1})")
    @CsvSource({ "1, 2000", //
            "2, 2000" //
    })
    void t372_goldenHellosOfEachVersion(int version, int refreshMillis) throws IOException {
        HelloPayload hello = new HelloPayload(version, refreshMillis, List.of(), List.of());
        byte[] golden = PayloadBytes.readGolden(version, "hello");

        assertEquals(hello, PayloadBytes.decode(HelloPayload.STREAM_CODEC, golden));
        assertArrayEquals(golden, PayloadBytes.encode(HelloPayload.STREAM_CODEC, hello));
    }

    /**
     * Bug: the seconds cut instead of rounded up, so an old client asks faster than announced, or rounded to 0
     */
    @ParameterizedTest(name = "(2, {0}) carries {1} s")
    @CsvSource({ "1500, 2", //
            "100, 1", //
            "2000, 2" //
    })
    void t405_secondsAreRoundedUp(int refreshMillis, int expectedSeconds) {
        HelloPayload hello = new HelloPayload(2, refreshMillis, List.of(), List.of());
        byte[] expected = varInts(2, expectedSeconds, refreshMillis);

        assertArrayEquals(expected, PayloadBytes.encode(HelloPayload.STREAM_CODEC, hello));
        assertEquals(hello, PayloadBytes.decode(HelloPayload.STREAM_CODEC, expected));
    }

    /**
     * Bug: a version-1 hello read as having milliseconds
     */
    @Test
    void t406_versionOneHelloHasNoMilliseconds() {
        byte[] bytes = varInts(1, 3);
        HelloPayload hello = PayloadBytes.decode(HelloPayload.STREAM_CODEC, bytes);

        assertEquals(3000, hello.refreshMillis());
        assertArrayEquals(bytes, PayloadBytes.encode(HelloPayload.STREAM_CODEC, hello));
    }

    /**
     * Bug: an int overflow turning a huge interval negative or a negative one into a large positive interval
     */
    @ParameterizedTest(name = "(1, {0} s) -> {1} ms")
    @CsvSource({ "2147483647, 2147483647", //
            "-5, 0", //
            "-2147483648, 0" //
    })
    void t406_versionOneSecondsAreClamped(int refreshSeconds, int expectedMillis) {
        HelloPayload hello = PayloadBytes.decode(HelloPayload.STREAM_CODEC, varInts(1, refreshSeconds));

        assertEquals(new HelloPayload(1, expectedMillis, List.of(), List.of()), hello);
    }

    /**
     * Bug: a newer server's field after the milliseconds breaks the decoder
     */
    @Test
    void t406_versionTwoSkipsAppendedField() {
        ByteBuf buffer = Unpooled.wrappedBuffer(varInts(2, 2, 2000, 7));

        assertEquals(new HelloPayload(2, 2000, List.of(), List.of()), HelloPayload.STREAM_CODEC.decode(buffer));
        assertEquals(0, buffer.readableBytes());
    }

    /**
     * Joins bytes to a hello.
     *
     * @param parts the parts, in order
     * @return all of them in one array
     */
    private static byte[] joined(byte[]... parts) {
        int length = Arrays.stream(parts).mapToInt(part -> part.length).sum();
        ByteBuf buffer = Unpooled.buffer(length, length);
        for (byte[] part : parts) {
            buffer.writeBytes(part);
        }
        return buffer.array();
    }

    /**
     * Repeats bytes.
     *
     * @param bytes the bytes
     * @param times how often
     * @return all of them in one array
     */
    private static byte[] repeated(byte[] bytes, int times) {
        byte[][] parts = new byte[times][];
        Arrays.fill(parts, bytes);
        return joined(parts);
    }

    /**
     * Takes the bytes of one mod out of a hello, so the test does not write them by itself.
     *
     * @param mod the mod
     * @return its bytes
     */
    private static byte[] bytesOf(ModName mod) {
        byte[] hello = PayloadBytes.encode(HelloPayload.STREAM_CODEC, new HelloPayload(3, 2000, List.of(mod), List.of()));
        // Before it the start and the count of mods, behind it the count of definitions
        return Arrays.copyOfRange(hello, V3_START.length + 1, hello.length - 1);
    }

    /**
     * Writes a text of ASCII characters as a field.
     *
     * @param text the text, at most 127 characters
     * @return its length, then its characters
     */
    private static byte[] field(String text) {
        ByteBuf buffer = Unpooled.buffer();
        ByteBufCodecs.STRING_UTF8.encode(buffer, text);
        return Arrays.copyOf(buffer.array(), buffer.readableBytes());
    }

    /**
     * Decodes a hello and checks that every byte of it was read: Minecraft drops the connection otherwise.
     *
     * @param bytes the hello's bytes
     * @return the hello
     */
    private static HelloPayload decodeWhole(byte[] bytes) {
        ByteBuf buffer = Unpooled.wrappedBuffer(bytes);
        HelloPayload hello = HelloPayload.STREAM_CODEC.decode(buffer);
        assertEquals(0, buffer.readableBytes(), "bytes left unread");
        return hello;
    }

    /**
     * Bug: a wire change nobody noticed: another order of the fields, or another number for an enum constant
     */
    @Test
    void t684_helloMatchesGoldenV3() throws IOException {
        HelloPayload hello = new HelloPayload(3, 2000, List.of(QUEST_MOD, new ModName("shopmod", "Händler")), List.of(GOLD, SOLD, RIDDEN));
        byte[] golden = PayloadBytes.readGolden(3, "hello");

        assertEquals(hello, decodeWhole(golden));
        assertArrayEquals(golden, PayloadBytes.encode(HelloPayload.STREAM_CODEC, hello));
    }

    /**
     * Bug: the lists written for a version without them, so an example of an old version does not encode to its golden file
     */
    @Test
    void t684_versionTwoHasNoLists() {
        assertArrayEquals(varInts(2, 2, 2000), PayloadBytes.encode(HelloPayload.STREAM_CODEC, new HelloPayload(2, 2000, List.of(QUEST_MOD), List.of(GOLD))));
    }

    /**
     * Bug: a hello that changes after it was made, because it holds the caller's lists
     */
    @Test
    void t684_listsAreCopied() {
        List<ModName> mods = new ArrayList<>(List.of(QUEST_MOD));
        List<StatDescription> definitions = new ArrayList<>(List.of(GOLD));
        HelloPayload hello = new HelloPayload(3, 2000, mods, definitions);

        mods.clear();
        definitions.clear();

        assertEquals(new HelloPayload(3, 2000, List.of(QUEST_MOD), List.of(GOLD)), hello);
    }

    /**
     * Makes a text of ASCII characters that differs for each number.
     *
     * @param start how it starts
     * @param length how long it is
     * @param number the number it ends with
     * @return the text
     */
    private static String longText(String start, int length, int number) {
        String end = String.format("%03d", number);
        return start + "x".repeat(length - start.length() - end.length()) + end;
    }

    /**
     * Makes a description with every field at its limit. The limits are written out, so a constant that grows is noticed.
     *
     * @param number makes its ID differ from the others'
     * @param isGeneral whether it has a name; otherwise it is about a tag
     * @return the description
     */
    private static StatDescription largest(int number, boolean isGeneral) {
        StatText text = new StatText("k".repeat(64), "t".repeat(80));
        ValueFormat format = new ValueFormat(Form.DECIMALS, 9, new StatText("k".repeat(64), "u".repeat(16)));
        Identifier longestId = Identifier.parse(longText("m:", 64, number));
        return new StatDescription(longestId, StatKind.GAUGE, isGeneral ? text : null, text, format, isGeneral ? null : new StatTarget(Sort.MOB, Scope.TAG, longestId), longestId);
    }

    /**
     * Bug: a new field that makes the hello too large for one payload: this does not compile until it fills that field too
     */
    @Test
    void t685_largestHelloFitsOnePayload() {
        // A description has either a name or a target; the form that takes more bytes counts
        boolean isGeneralLarger = DefinitionBytes.encode(largest(0, true)).length >= DefinitionBytes.encode(largest(0, false)).length;
        List<ModName> mods = new ArrayList<>();
        List<StatDescription> definitions = new ArrayList<>();
        int definitionBytes = 0;
        for (int i = 0; i < 1000; i++) {
            // A namespace is at most two characters shorter than an ID, which also has the colon and a path
            mods.add(new ModName(longText("m", 62, i), longText("n", 64, i)));
            StatDescription definition = largest(i, isGeneralLarger);
            definitions.add(definition);
            definitionBytes += DefinitionBytes.encode(definition).length;
        }
        HelloPayload hello = new HelloPayload(3, Integer.MAX_VALUE, mods, definitions);

        byte[] bytes = PayloadBytes.encode(HelloPayload.STREAM_CODEC, hello);

        int wholeDefinitionBytes = definitionBytes;
        assertTrue(definitionBytes <= 524_288, () -> "the definitions take " + wholeDefinitionBytes + " bytes");
        assertTrue(bytes.length < 1_048_576, () -> "the hello takes " + bytes.length + " bytes");
        assertEquals(hello, decodeWhole(bytes));
    }

    /**
     * Bug: v0.8's server disconnecting v0.6's clients
     */
    @Test
    void t686_skipsBytesAfterTheLists() {
        HelloPayload hello = new HelloPayload(4, 2000, List.of(QUEST_MOD), List.of(GOLD, SOLD));
        byte[] bytes = PayloadBytes.encode(HelloPayload.STREAM_CODEC, hello);

        assertEquals(hello, decodeWhole(joined(bytes, new byte[] { 7, 8, 9 })));
    }

    /**
     * Bug: a definition the client cannot show ending the connection, or taking the ones after it along
     */
    @Test
    void t687_leavesOutADefinitionItDoesNotKnow() {
        int sort = DefinitionBytes.differingByte(RIDDEN, new StatDescription(RIDDEN.id(), RIDDEN.kind(), null, RIDDEN.type(), RIDDEN.format(), new StatTarget(Sort.ITEM, Scope.EVERY, null), null));
        byte[] definitions = joined(DefinitionBytes.encode(GOLD), DefinitionBytes.withByte(RIDDEN, sort, 99), DefinitionBytes.encode(SOLD));

        assertEquals(new HelloPayload(3, 2000, List.of(), List.of(GOLD, SOLD)), decodeWhole(joined(V3_START, varInts(0, 3), definitions)));
    }

    /**
     * Gives hellos no correct server sends.
     *
     * @return for each a name that says what is broken, and its bytes
     */
    static Stream<Arguments> brokenHellos() {
        byte[] mod = bytesOf(QUEST_MOD);
        byte[] definition = DefinitionBytes.encode(SOLD);
        return Stream.of(
                // Complete but for the limit, so only the limit can refuse them
                Arguments.of("1,001 mods", joined(V3_START, varInts(1001), repeated(mod, 1001), varInts(0))), //
                Arguments.of("1,001 definitions", joined(V3_START, varInts(0, 1001), repeated(definition, 1001))), //
                // Nothing behind the count: a list made for it would end in an OutOfMemoryError
                Arguments.of("2,147,483,647 mods", joined(V3_START, varInts(Integer.MAX_VALUE))), //
                Arguments.of("2,147,483,647 definitions", joined(V3_START, varInts(0, Integer.MAX_VALUE))), //
                Arguments.of("a definition longer than the hello", joined(V3_START, varInts(0, 1), Arrays.copyOf(definition, definition.length - 1))), //
                Arguments.of("a mod's name of 65 bytes", joined(V3_START, varInts(1), field("questmod"), field("n".repeat(65)), varInts(0))), //
                Arguments.of("a mod's ID of 65 characters", joined(V3_START, varInts(1), field("m".repeat(65)), field("Quest Mod"), varInts(0))));
    }

    /**
     * Bug: a broken hello crashing the client with another exception, or making it reserve memory for a count nobody sent
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("brokenHellos")
    void t688_refusesABrokenHello(String name, byte[] bytes) {
        assertThrows(DecoderException.class, () -> PayloadBytes.decode(HelloPayload.STREAM_CODEC, bytes));
    }
}
