package io.github.foursource.scoreline.net.wire;

import java.util.Optional;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.net.Protocol;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * A definition of another mod's stat as the client sees it: everything it needs to offer and show the stat, also without that mod.
 *
 * @param id the stat's ID, at most {@link Protocol#MAX_DEFINITION_ID_LENGTH} characters
 * @param kind how the value changes
 * @param name the stat's name, for a stat about nothing in particular; {@code null} for one with a target
 * @param type the stat type, named together with the object in a header, as in "Diamond Ore: Times Mined"; required with a target, optional with a name
 * @param format how the values are written
 * @param target what the stat is about, or {@code null} for a stat with a name
 * @param iconItemId the item shown next to the stat in the picker, or {@code null} for none
 */
public record StatDescription(Identifier id, StatKind kind, @Nullable StatText name, @Nullable StatText type, ValueFormat format, @Nullable StatTarget target, @Nullable Identifier iconItemId) {
    /** The flag that a name follows. */
    private static final int HAS_NAME = 1 << 0;

    /** The flag that a type follows. */
    private static final int HAS_TYPE = 1 << 1;

    /** The flag that a target follows. */
    private static final int HAS_TARGET = 1 << 2;

    /** The flag that an icon follows. */
    private static final int HAS_ICON = 1 << 3;

    /**
     * Checks that a description names its stat and that its IDs fit the wire.
     *
     * @throws IllegalArgumentException if it has neither a name nor a target with a type, or both a name and a target, or an ID longer than {@link Protocol#MAX_DEFINITION_ID_LENGTH} characters
     */
    public StatDescription {
        if (!(name != null && target == null || name == null && type != null && target != null)) {
            throw new IllegalArgumentException("A stat description needs a name or a target with a type: " + id);
        }

        checkIdLength("the ID", id, id);
        checkIdLength("the icon's ID", id, iconItemId);
        checkIdLength("the target's ID", id, target == null ? null : target.id());
    }

    /**
     * Turns a description into bytes and back: its length, a VarInt of flags for the optional fields (1 name, 2 type, 4 target, 8 icon), the ID, the kind, the name, the type, the format, the target
     * and the icon. The length lets a later version append a field.
     * <p>
     * Empty when read means the client cannot show the stat: its target is of a sort or scope a newer version added. Optional, so a caller cannot forget that case; an empty one cannot be written. An
     * unknown kind is read as {@link StatKind#COUNTER}. A value outside its limits is a {@code DecoderException}; content that ends too early can also be Netty's {@code IndexOutOfBoundsException}.
     * Either way the connection ends cleanly.
     */
    public static final StreamCodec<ByteBuf, Optional<StatDescription>> STREAM_CODEC = WireCodecs.lengthPrefixed(StreamCodec.of(StatDescription::encode, StatDescription::decode));
    /** Turns a name or a type into bytes and back. */
    private static final StreamCodec<ByteBuf, StatText> TEXT_CODEC = StatText.streamCodec(Protocol.MAX_TEXT_BYTES);

    /**
     * Writes a description's content, without the length in front.
     *
     * @param buffer the buffer to write to
     * @param statDescription the description
     * @throws IllegalArgumentException if the description is empty: the reader would take what is written for a stat
     */
    private static void encode(ByteBuf buffer, Optional<StatDescription> statDescription) {
        StatDescription description = statDescription.orElseThrow(() -> new IllegalArgumentException("Only a description that is there can be written"));
        int flags = 0;
        if (description.name != null) {
            flags |= HAS_NAME;
        }
        if (description.type != null) {
            flags |= HAS_TYPE;
        }
        if (description.target != null) {
            flags |= HAS_TARGET;
        }
        if (description.iconItemId != null) {
            flags |= HAS_ICON;
        }
        ByteBufCodecs.VAR_INT.encode(buffer, flags);
        WireCodecs.IDENTIFIER.encode(buffer, description.id);
        buffer.writeByte(numberOf(description.kind));
        if (description.name != null) {
            TEXT_CODEC.encode(buffer, description.name);
        }
        if (description.type != null) {
            TEXT_CODEC.encode(buffer, description.type);
        }
        ValueFormat.STREAM_CODEC.encode(buffer, description.format);
        if (description.target != null) {
            StatTarget.STREAM_CODEC.encode(buffer, Optional.of(description.target));
        }
        if (description.iconItemId != null) {
            WireCodecs.IDENTIFIER.encode(buffer, description.iconItemId);
        }
    }

    /**
     * Reads a description's content.
     *
     * @param buffer the description's part, without the length in front
     * @return the description, or empty if its target is of a sort or scope this version does not know
     * @throws DecoderException if a text or an ID is broken or over its limit, or the description names nothing
     * @throws IndexOutOfBoundsException if the part ends before its fields do
     */
    private static Optional<StatDescription> decode(ByteBuf buffer) {
        int flags = ByteBufCodecs.VAR_INT.decode(buffer);
        Identifier id = WireCodecs.IDENTIFIER.decode(buffer);
        StatKind kind = kindOf(buffer.readUnsignedByte());
        if (kind == null) {
            // A newer server's kind: a counter is drawn as a plain value, which suits any kind
            kind = StatKind.COUNTER;
        }
        StatText name = (flags & HAS_NAME) == HAS_NAME ? TEXT_CODEC.decode(buffer) : null;
        StatText type = (flags & HAS_TYPE) == HAS_TYPE ? TEXT_CODEC.decode(buffer) : null;
        ValueFormat format = ValueFormat.STREAM_CODEC.decode(buffer);
        boolean hasTarget = (flags & HAS_TARGET) == HAS_TARGET;
        Optional<StatTarget> target = hasTarget ? StatTarget.STREAM_CODEC.decode(buffer) : Optional.empty();
        // Before the icon: what an unknown scope is followed by is still unread, and would be taken for the icon's ID
        if (hasTarget && target.isEmpty()) {
            // The client cannot say what the stat is about, so it cannot offer it
            return Optional.empty();
        }
        Identifier iconId = (flags & HAS_ICON) == HAS_ICON ? WireCodecs.IDENTIFIER.decode(buffer) : null;

        // The constructor's exception would reach the connection as an unexpected one
        try {
            return Optional.of(new StatDescription(id, kind, name, type, format, target.orElse(null), iconId));
        }
        catch (IllegalArgumentException e) {
            throw new DecoderException(e);
        }
    }

    /**
     * Checks that an ID of the description fits the wire.
     *
     * @param field what the ID is, for the message, such as "the icon's ID"
     * @param statId the stat's ID, for the message
     * @param checked the ID to check, or {@code null} for a field the description does not have
     * @throws IllegalArgumentException if the ID is longer than {@link Protocol#MAX_DEFINITION_ID_LENGTH} characters
     */
    private static void checkIdLength(String field, Identifier statId, @Nullable Identifier checked) {
        if (checked != null) {
            int length = checked.toString().length();
            if (length > Protocol.MAX_DEFINITION_ID_LENGTH) {
                throw new IllegalArgumentException(field + " of " + statId + " must be at most " + Protocol.MAX_DEFINITION_ID_LENGTH + " characters, was " + length + ": " + checked);
            }
        }
    }

    /**
     * Gives a kind's number on the wire. Fixed for each constant, so the order of the API's constants never changes the bytes.
     *
     * @param kind the kind
     * @return its number, from 0 to 255
     */
    private static int numberOf(StatKind kind) {
        return switch (kind) {
        case COUNTER -> 0;
        case GAUGE -> 1;
        };
    }

    /**
     * Finds the kind a number on the wire stands for.
     *
     * @param number the number, from 0 to 255
     * @return the kind, or {@code null} for a number that a newer version gave to a kind of its own
     */
    private static @Nullable StatKind kindOf(int number) {
        return switch (number) {
        case 0 -> StatKind.COUNTER;
        case 1 -> StatKind.GAUGE;
        default -> null;
        };
    }
}
