package io.github.foursource.scoreline.net.wire;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.net.Protocol;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * How the client writes a stat's values.
 *
 * @param form the basic form, such as a plain number or a time
 * @param decimalPlaces the places after the point, 1 to 9 for {@link Form#DECIMALS}; 0 for the other forms, which have none
 * @param unit the unit written around the number, its text as {@link UnitText} reads it; {@code null} for none
 */
public record ValueFormat(Form form, int decimalPlaces, @Nullable StatText unit) {
    /** The flag that a unit follows. */
    private static final int HAS_UNIT = 1 << 0;

    /**
     * Makes a format without places and unit, as Minecraft's own stats have.
     *
     * @param form the basic form
     * @return the format
     */
    public static ValueFormat of(Form form) {
        return new ValueFormat(form, 0, null);
    }

    /**
     * Turns a format into bytes and back: its length, a VarInt of flags (1: a unit follows), the form, the places, and the unit. The length lets a later version append a field. An unknown form is
     * read as a plain number; places outside 1 to 9 for {@link Form#DECIMALS} are a {@code DecoderException}.
     */
    public static final StreamCodec<ByteBuf, ValueFormat> STREAM_CODEC = WireCodecs.lengthPrefixed(StreamCodec.of(ValueFormat::encode, ValueFormat::decode));
    /** Turns a unit into bytes and back. */
    private static final StreamCodec<ByteBuf, StatText> UNIT_CODEC = StatText.streamCodec(Protocol.MAX_UNIT_BYTES);

    /**
     * Writes a format's content, without the length in front.
     *
     * @param buffer the buffer to write to
     * @param valueFormat the format
     */
    private static void encode(ByteBuf buffer, ValueFormat valueFormat) {
        int flags = 0;
        if (valueFormat.unit != null) {
            flags |= HAS_UNIT;
        }
        ByteBufCodecs.VAR_INT.encode(buffer, flags);
        buffer.writeByte(numberOf(valueFormat.form));
        buffer.writeByte(valueFormat.decimalPlaces);
        if (valueFormat.unit != null) {
            UNIT_CODEC.encode(buffer, valueFormat.unit);
        }
    }

    /**
     * Reads a format's content.
     *
     * @param buffer the format's part, without the length in front
     * @return the format
     * @throws DecoderException for {@link Form#DECIMALS} with places outside 1 to 9, or for a unit over its limit
     */
    private static ValueFormat decode(ByteBuf buffer) {
        int flags = ByteBufCodecs.VAR_INT.decode(buffer);
        Form form = formOf(buffer.readUnsignedByte());
        if (form == null) {
            // A newer server's form: its places and unit belong to it and say nothing about a plain number. The rest of the part is skipped with the length.
            return ValueFormat.of(Form.NUMBER);
        }
        int places = buffer.readUnsignedByte();
        if (form == Form.DECIMALS) {
            if (places < 1 || places > 9) {
                throw new DecoderException("A number with decimal places needs 1 to 9 of them, not " + places);
            }
        }
        StatText unit = (flags & HAS_UNIT) == HAS_UNIT ? UNIT_CODEC.decode(buffer) : null;
        return new ValueFormat(form, places, unit);
    }

    /**
     * Gives a form's number on the wire. Fixed for each constant, so the order of the API's constants never changes the bytes.
     *
     * @param form the form
     * @return its number, from 0 to 255
     */
    private static int numberOf(Form form) {
        return switch (form) {
        case NUMBER -> 0;
        case DECIMALS -> 1;
        case TIME -> 2;
        case DISTANCE -> 3;
        };
    }

    /**
     * Finds the form a number on the wire stands for.
     *
     * @param number the number, from 0 to 255
     * @return the form, or {@code null} for a number that a newer version gave to a form of its own
     */
    private static @Nullable Form formOf(int number) {
        return switch (number) {
        case 0 -> Form.NUMBER;
        case 1 -> Form.DECIMALS;
        case 2 -> Form.TIME;
        case 3 -> Form.DISTANCE;
        default -> null;
        };
    }
}
