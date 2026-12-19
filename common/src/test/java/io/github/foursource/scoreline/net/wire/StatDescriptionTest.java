package io.github.foursource.scoreline.net.wire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.foursource.scoreline.api.StatAbout.Scope;
import io.github.foursource.scoreline.api.StatAbout.Sort;
import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.api.StatKind;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;

public class StatDescriptionTest {
    private static final Identifier ID = Identifier.parse("questmod:gold_earned");
    private static final StatText NAME = new StatText("stat.questmod.gold", "Gold Earned");
    private static final StatText TYPE = new StatText("type.questmod.money", "Money");
    private static final StatText UNIT = new StatText("unit.questmod.gold", "%s Gold");
    private static final Identifier ICON = Identifier.parse("minecraft:gold_ingot");
    private static final StatTarget EVERY_MOB = new StatTarget(Sort.MOB, Scope.EVERY, null);
    private static final ValueFormat NUMBER = ValueFormat.of(Form.NUMBER);

    /** Stands behind the description under test, to show that the decoder stops where that one ends. */
    private static final StatDescription NEXT = new StatDescription(Identifier.parse("shopmod:times_sold"), StatKind.COUNTER, null, new StatText("type.shopmod.sold", "Times Sold"), NUMBER,
            new StatTarget(Sort.ITEM, Scope.TAG, Identifier.parse("minecraft:swords")), null);

    /**
     * Makes a general description with every field a general one can have.
     *
     * @param kind how its value changes
     * @param format how its values are written
     * @return the description
     */
    private static StatDescription general(StatKind kind, ValueFormat format) {
        return new StatDescription(ID, kind, NAME, TYPE, format, null, ICON);
    }

    /**
     * Makes a description about something with every field one can have.
     *
     * @param target what it is about
     * @return the description
     */
    private static StatDescription about(StatTarget target) {
        return new StatDescription(ID, StatKind.COUNTER, null, TYPE, new ValueFormat(Form.DECIMALS, 2, UNIT), target, ICON);
    }

    /**
     * Makes a format without a unit.
     *
     * @param form the basic form
     * @return the format, with nine decimal places if the form has any
     */
    private static ValueFormat format(Form form) {
        return new ValueFormat(form, form == Form.DECIMALS ? 9 : 0, null);
    }

    /**
     * Joins bytes.
     *
     * @param parts the parts, in order
     * @return all of them in one array
     */
    private static byte[] joined(byte[]... parts) {
        ByteBuf buffer = Unpooled.buffer();
        for (byte[] part : parts) {
            buffer.writeBytes(part);
        }
        return ByteBufUtil.getBytes(buffer);
    }

    /**
     * Asserts what the bytes of one description decode to, and that the decoder stops where they end.
     *
     * @param expected the description, or null when it is left out
     * @param bytes the description's bytes
     */
    private static void assertDecodesTo(@Nullable StatDescription expected, byte[] bytes) {
        ByteBuf buffer = Unpooled.wrappedBuffer(joined(bytes, DefinitionBytes.encode(NEXT)));

        assertEquals(Optional.ofNullable(expected), StatDescription.STREAM_CODEC.decode(buffer));
        assertEquals(Optional.of(NEXT), StatDescription.STREAM_CODEC.decode(buffer), "the next one");
        assertEquals(0, buffer.readableBytes(), "bytes left unread");
    }

    /**
     * Puts every number that stands for no constant in the place of an enum's number, and asserts what each description decodes to.
     *
     * @param expected the description, or null when it is left out
     * @param known the same description with each constant of the enum, so the numbers in use are found
     */
    private static void assertUnknownNumbersDecodeTo(@Nullable StatDescription expected, List<StatDescription> known) {
        int index = DefinitionBytes.differingByte(known.get(0), known.get(1));
        Set<Integer> used = new HashSet<>();
        for (StatDescription description : known) {
            used.add(Byte.toUnsignedInt(DefinitionBytes.contentOf(description)[index]));
        }
        assertEquals(known.size(), used.size(), "each constant has a number of its own");
        for (int number = 0; number < 256; number++) {
            if (!used.contains(number)) {
                assertDecodesTo(expected, DefinitionBytes.withByte(known.getFirst(), index, number));
            }
        }
    }

    /**
     * Gives descriptions that together have each optional field alone, all of them, and each constant of every enum.
     *
     * @return the descriptions
     */
    static List<StatDescription> everyForm() {
        List<StatDescription> forms = new ArrayList<>();
        // None of the optional fields: a name only, or a target without an ID and its type
        forms.add(new StatDescription(ID, StatKind.COUNTER, NAME, null, NUMBER, null, null));
        forms.add(new StatDescription(ID, StatKind.COUNTER, null, TYPE, NUMBER, EVERY_MOB, null));
        // One optional field each, so two that are swapped cannot make up for each other
        forms.add(new StatDescription(ID, StatKind.COUNTER, NAME, TYPE, NUMBER, null, null));
        forms.add(new StatDescription(ID, StatKind.COUNTER, NAME, null, NUMBER, null, ICON));
        // A key the server has no text for
        forms.add(new StatDescription(ID, StatKind.COUNTER, new StatText(NAME.key(), null), null, NUMBER, null, null));
        forms.add(new StatDescription(ID, StatKind.COUNTER, NAME, null, new ValueFormat(Form.NUMBER, 0, UNIT), null, null));
        // All of them
        for (StatKind kind : StatKind.values()) {
            forms.add(general(kind, new ValueFormat(Form.DECIMALS, 1, UNIT)));
        }
        for (Form form : Form.values()) {
            forms.add(general(StatKind.GAUGE, format(form)));
        }
        for (Sort sort : Sort.values()) {
            for (Scope scope : Scope.values()) {
                forms.add(about(new StatTarget(sort, scope, scope == Scope.EVERY ? null : Identifier.parse("shopmod:gems/blue"))));
            }
        }
        return forms;
    }

    /**
     * Bug: a field read in another order than written, an enum constant with the number of another one, or a flag that stands for two fields
     */
    @ParameterizedTest
    @MethodSource("everyForm")
    void t683_roundTrip(StatDescription description) {
        assertDecodesTo(description, DefinitionBytes.encode(description));
    }

    /**
     * Bug: a format for Minecraft's stats that shows a unit or decimal places
     */
    @Test
    void t683_plainFormatHasOnlyAForm() {
        assertEquals(new ValueFormat(Form.DISTANCE, 0, null), ValueFormat.of(Form.DISTANCE));
    }

    /**
     * Bug: an empty description written as if it were one, so the hello's count and its definitions disagree
     */
    @Test
    void t683_refusesToEncodeAnEmptyDescription() {
        assertThrows(IllegalArgumentException.class, () -> StatDescription.STREAM_CODEC.encode(Unpooled.buffer(), Optional.empty()));
    }

    /**
     * Bug: an ID too long for the wire found only when the hello is sent, on the network thread, so no player gets one
     */
    @Test
    void t683_idsAreAtMost64Characters() {
        Identifier longest = Identifier.parse("a:" + "b".repeat(62));
        Identifier tooLong = Identifier.parse("a:" + "b".repeat(63));
        new StatDescription(longest, StatKind.COUNTER, null, TYPE, NUMBER, new StatTarget(Sort.ITEM, Scope.TAG, longest), longest);

        assertThrows(IllegalArgumentException.class, () -> new StatDescription(tooLong, StatKind.COUNTER, NAME, null, NUMBER, null, null));
        assertThrows(IllegalArgumentException.class, () -> new StatDescription(ID, StatKind.COUNTER, NAME, null, NUMBER, null, tooLong));
        assertThrows(IllegalArgumentException.class, () -> new StatDescription(ID, StatKind.COUNTER, null, TYPE, NUMBER, new StatTarget(Sort.ITEM, Scope.TAG, tooLong), null));
    }

    /**
     * Bug: a description the client cannot name, found only when a column is drawn
     */
    @Test
    void t683_hasEitherANameOrATargetWithAType() {
        assertThrows(IllegalArgumentException.class, () -> new StatDescription(ID, StatKind.COUNTER, null, null, NUMBER, null, null), "neither");
        assertThrows(IllegalArgumentException.class, () -> new StatDescription(ID, StatKind.COUNTER, null, TYPE, NUMBER, null, null), "only a type");
        assertThrows(IllegalArgumentException.class, () -> new StatDescription(ID, StatKind.COUNTER, null, null, NUMBER, EVERY_MOB, null), "a target without a type");
        assertThrows(IllegalArgumentException.class, () -> new StatDescription(ID, StatKind.COUNTER, NAME, TYPE, NUMBER, EVERY_MOB, null), "both");
    }

    /**
     * Bug: the length written in one byte where it needs two, so a description of 128 bytes is read as one of 0 and the rest as the next ones
     */
    @ParameterizedTest
    @ValueSource(ints = { 127, 128 })
    void t683_lengthTakesASecondByteFrom128(int contentBytes) {
        int withoutName = DefinitionBytes.contentOf(namedWith(0)).length;
        StatDescription description = namedWith(contentBytes - withoutName);
        byte[] bytes = DefinitionBytes.encode(description);

        assertEquals(contentBytes < 128 ? 1 : 2, bytes.length - contentBytes, "bytes of the length");
        assertDecodesTo(description, bytes);
    }

    /**
     * Makes a general description whose name is a given number of letters long.
     *
     * @param letters the length of the name's text
     * @return the description, with a type and an icon
     */
    private static StatDescription namedWith(int letters) {
        return new StatDescription(ID, StatKind.COUNTER, new StatText(NAME.key(), "n".repeat(letters)), TYPE, NUMBER, null, ICON);
    }

    /**
     * Bug: a later version's field after the known ones ends the connection, or is read as the start of the next description
     */
    @Test
    void t686_skipsBytesLeftInThePart() {
        for (StatDescription description : List.of(general(StatKind.GAUGE, NUMBER), about(EVERY_MOB))) {
            byte[] content = DefinitionBytes.contentOf(description);

            assertDecodesTo(description, DefinitionBytes.withLength(joined(content, new byte[] { 7, 8, 9 })));
        }
    }

    /**
     * Bug: a later version's field at the end of a format ends the connection, or is read as the target or the icon
     */
    @Test
    void t686_skipsBytesLeftInTheFormat() {
        StatDescription description = new StatDescription(ID, StatKind.COUNTER, null, TYPE, new ValueFormat(Form.DECIMALS, 2, UNIT), new StatTarget(Sort.ITEM, Scope.ONE, ICON), ICON);
        ByteBuf format = Unpooled.buffer();
        ValueFormat.STREAM_CODEC.encode(format, description.format());
        format.skipBytes(1);

        assertDecodesTo(description, DefinitionBytes.withFormatContent(description, joined(ByteBufUtil.getBytes(format), new byte[] { 7, 8, 9 })));
    }

    /**
     * Bug: a newer server's hello ending the connection: an unknown number used as an array index, also one that is negative as a byte, or refused
     */
    @Test
    void t687_unknownFormatIsAPlainNumber() {
        // With a unit: one that belongs to a format the client does not know says nothing about the plain number
        assertUnknownNumbersDecodeTo(general(StatKind.GAUGE, NUMBER), Arrays.stream(Form.values()).map(form -> general(StatKind.GAUGE, new ValueFormat(form, 1, UNIT))).toList());
        // Without decimal places, which only a number with places must have
        ValueFormat time = new ValueFormat(Form.TIME, 0, UNIT);
        ValueFormat distance = new ValueFormat(Form.DISTANCE, 0, UNIT);
        int formByte = DefinitionBytes.differingByte(general(StatKind.GAUGE, time), general(StatKind.GAUGE, distance));
        assertDecodesTo(general(StatKind.GAUGE, NUMBER), DefinitionBytes.withByte(general(StatKind.GAUGE, time), formByte, 99));
    }

    /**
     * Bug: a newer server's hello ending the connection because of a new way a value can change
     */
    @Test
    void t687_unknownKindIsACounter() {
        assertUnknownNumbersDecodeTo(general(StatKind.COUNTER, NUMBER), Arrays.stream(StatKind.values()).map(kind -> general(kind, NUMBER)).toList());
    }

    /**
     * Bug: a stat about a sort of thing the client does not know shown as one about items, or the rest of its bytes read as the next description
     */
    @Test
    void t687_unknownTargetIsLeftOut() {
        Identifier id = Identifier.parse("minecraft:bat");
        assertUnknownNumbersDecodeTo(null, Arrays.stream(Sort.values()).map(sort -> about(new StatTarget(sort, Scope.EVERY, null))).toList());

        StatDescription one = about(new StatTarget(Sort.MOB, Scope.ONE, id));
        int scope = DefinitionBytes.differingByte(one, about(new StatTarget(Sort.MOB, Scope.TAG, id)));
        int leftOut = 0;
        for (int number = 0; number < 256; number++) {
            try {
                leftOut += StatDescription.STREAM_CODEC.decode(Unpooled.wrappedBuffer(DefinitionBytes.withByte(one, scope, number))).isEmpty() ? 1 : 0;
            }
            catch (RuntimeException e) {
                // Only for "every one", which has no ID, so the ID here is read as what comes next; any other exception makes the count below too small
            }
        }
        assertEquals(256 - Scope.values().length, leftOut, "unknown scopes left out");
        assertDecodesTo(null, DefinitionBytes.withByte(one, scope, 99));
    }

    /**
     * Bug: what an unknown scope is followed by read as the icon's ID, so a newer server's hello ends the connection if it is none
     */
    @Test
    void t687_iconAfterAnUnknownScopeIsNotRead() {
        Identifier id = Identifier.parse("minecraft:bat");
        StatDescription one = about(new StatTarget(Sort.MOB, Scope.ONE, id));
        int scope = DefinitionBytes.differingByte(one, about(new StatTarget(Sort.MOB, Scope.TAG, id)));
        ByteBuf content = Unpooled.wrappedBuffer(DefinitionBytes.withText(one, id.toString(), "Not an ID"));
        ByteBufCodecs.VAR_INT.decode(content);
        content.setByte(content.readerIndex() + scope, 99);

        assertDecodesTo(null, DefinitionBytes.withLength(ByteBufUtil.getBytes(content)));
    }

    /**
     * Gives every text field of a description.
     *
     * @return for each field its name, a description that has it, the text it holds there, and the longest text it may hold
     */
    static Stream<Arguments> textsAtAndOverTheirLimit() {
        StatDescription general = general(StatKind.COUNTER, new ValueFormat(Form.NUMBER, 0, UNIT));
        StatDescription about = about(new StatTarget(Sort.ITEM, Scope.ONE, Identifier.parse("shopmod:gem")));
        String longest = "a".repeat(64);
        String longestId = "a:" + "b".repeat(62);
        return Stream.of(Arguments.of("name key", general, NAME.key(), longest), //
                Arguments.of("type key", general, TYPE.key(), longest), //
                Arguments.of("unit key", general, UNIT.key(), longest), //
                Arguments.of("ID", general, ID.toString(), longestId), //
                Arguments.of("icon's ID", general, ICON.toString(), longestId), //
                Arguments.of("target's ID", about, "shopmod:gem", longestId), //
                Arguments.of("name", general, NAME.fallback(), "a".repeat(80)), //
                // 80 bytes, but only 28 characters: a limit counted in characters would let three times as many bytes in
                Arguments.of("Chinese name", general, NAME.fallback(), "aa" + "钻".repeat(26)), //
                Arguments.of("type", general, TYPE.fallback(), "a".repeat(80)), //
                Arguments.of("unit", general, UNIT.fallback(), "a".repeat(16)));
    }

    /**
     * Bug: a limit off by one or counted in characters, or a text over its limit crashing the client with another exception
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("textsAtAndOverTheirLimit")
    void t688_refusesATextOverItsLimit(String field, StatDescription description, String text, String longest) {
        // The longest one is read, so the refusal below comes from the one byte more
        assertEquals(1, StatDescription.STREAM_CODEC.decode(Unpooled.wrappedBuffer(DefinitionBytes.withText(description, text, longest))).stream().count());

        byte[] tooLong = DefinitionBytes.withText(description, text, longest + "c");
        assertThrows(DecoderException.class, () -> StatDescription.STREAM_CODEC.decode(Unpooled.wrappedBuffer(tooLong)));
    }

    /**
     * Bug: an ID a resource could not have crashing the client with Minecraft's own exception for it
     */
    @Test
    void t688_refusesAnIdWithAnUpperCaseLetter() {
        StatDescription description = general(StatKind.COUNTER, NUMBER);

        for (Identifier id : List.of(ID, ICON)) {
            byte[] bytes = DefinitionBytes.withText(description, id.toString(), "questmod:Gold");
            assertThrows(DecoderException.class, () -> StatDescription.STREAM_CODEC.decode(Unpooled.wrappedBuffer(bytes)), id::toString);
        }
    }

    /**
     * Bug: a number of decimal places the client cannot write found only when the value is drawn. 255 is negative as a byte
     */
    @ParameterizedTest
    @ValueSource(ints = { 0, 10, 255 })
    void t688_refusesDecimalPlacesOutsideOneToNine(int places) {
        StatDescription one = general(StatKind.COUNTER, new ValueFormat(Form.DECIMALS, 1, null));
        StatDescription nine = general(StatKind.COUNTER, new ValueFormat(Form.DECIMALS, 9, null));
        byte[] bytes = DefinitionBytes.withByte(one, DefinitionBytes.differingByte(one, nine), places);

        assertThrows(DecoderException.class, () -> StatDescription.STREAM_CODEC.decode(Unpooled.wrappedBuffer(bytes)));
    }

    /**
     * Bug: a description that names nothing crashing the client with the constructor's exception
     */
    @Test
    void t688_refusesADescriptionWithoutNameAndTarget() {
        // The flags come first. Those of the second say "a name and a type", the first's say "a name": what is left says "a type" only, so the text is read as the type and nothing names the stat
        byte[] named = DefinitionBytes.contentOf(new StatDescription(ID, StatKind.COUNTER, TYPE, null, NUMBER, null, null));
        byte[] namedAndTyped = DefinitionBytes.contentOf(new StatDescription(ID, StatKind.COUNTER, NAME, TYPE, NUMBER, null, null));
        named[0] = (byte) (namedAndTyped[0] & ~named[0]);
        byte[] bytes = DefinitionBytes.withLength(named);

        assertThrows(DecoderException.class, () -> StatDescription.STREAM_CODEC.decode(Unpooled.wrappedBuffer(bytes)));
    }

    /**
     * Bug: a length longer than the bytes there are crashing the client with Netty's exception
     */
    @Test
    void t688_refusesALengthLongerThanTheBuffer() {
        byte[] bytes = DefinitionBytes.encode(NEXT);

        assertThrows(DecoderException.class, () -> StatDescription.STREAM_CODEC.decode(Unpooled.wrappedBuffer(Arrays.copyOf(bytes, bytes.length - 1))));
    }

    /**
     * Bug: an empty part read as a description, with the flags and the ID taken from the next one
     */
    @Test
    void t688_refusesALengthOfZero() {
        assertThrows(DecoderException.class, () -> StatDescription.STREAM_CODEC.decode(Unpooled.wrappedBuffer(joined(new byte[] { 0 }, DefinitionBytes.encode(NEXT)))));
    }
}
