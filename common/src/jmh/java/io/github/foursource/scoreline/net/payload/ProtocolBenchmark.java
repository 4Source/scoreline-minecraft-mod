package io.github.foursource.scoreline.net.payload;

import io.github.foursource.scoreline.net.wire.ModName;
import io.github.foursource.scoreline.net.wire.PlayerStats;
import io.github.foursource.scoreline.net.wire.StatDescription;
import io.github.foursource.scoreline.net.wire.StatTarget;
import io.github.foursource.scoreline.net.wire.StatText;
import io.github.foursource.scoreline.net.wire.ValueFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import io.github.foursource.scoreline.api.StatAbout;
import io.github.foursource.scoreline.api.StatAbout.Sort;
import io.github.foursource.scoreline.api.StatFormat.Form;
import io.github.foursource.scoreline.api.StatKind;
import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.server.ServerSettings;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The three payloads on the wire: typical messages, the most a client can make the server decode, the most a server can make a client decode, the largest hello, and a hello from a newer server.
 * <p>
 * Encode benchmarks write into a buffer from {@link ByteBufAllocator#DEFAULT}, as the game's network pipeline does: Minecraft's string writer takes a temporary buffer from the output buffer's
 * allocator for every string, and with Netty's unpooled allocator that is a slow native allocation the game never makes. Decode benchmarks read bytes written once in setup, into a buffer from the
 * same allocator because the game decodes from its pipeline's pooled buffers, and rewind them on every call.
 */
@State(Scope.Thread)
public class ProtocolBenchmark {
    /** Players in the largest response: the spec's largest server. */
    private static final int LARGEST_RESPONSE_PLAYERS = 50;

    /** Stat definitions in the typical hello: those of a server with two mods that define stats. */
    private static final int TYPICAL_DEFINITIONS = 30;

    /** Bytes a later protocol version could append to the hello. */
    private static final int NEWER_HELLO_EXTRA_BYTES = 1024;

    private StatsRequestPayload request;
    private ByteBuf requestOut;
    private ByteBuf requestEncoded;
    private ByteBuf largestRequestEncoded;
    private StatsResponsePayload largestResponse;
    private ByteBuf largestResponseEncoded;
    private ByteBuf largestResponseOut;
    private HelloPayload hello;
    private ByteBuf helloOut;
    private ByteBuf helloEncoded;
    private ByteBuf newerHelloEncoded;
    private HelloPayload largestHello;
    private ByteBuf largestHelloOut;
    private ByteBuf largestHelloEncoded;

    @Setup
    public void setUp() {
        request = new StatsRequestPayload(List.of("minecraft.custom:minecraft.play_time", "minecraft.custom:minecraft.deaths"));
        requestOut = ByteBufAllocator.DEFAULT.buffer();
        requestEncoded = encoded(StatsRequestPayload.STREAM_CODEC, request);

        // The largest request the decoder accepts
        List<String> largestIds = largestStatIds();
        largestRequestEncoded = encoded(StatsRequestPayload.STREAM_CODEC, new StatsRequestPayload(largestIds));

        // The largest response a server can make a client decode: the same IDs, 50 players, and values that each take a VarLong's 10 bytes. Negative values do; values outside -128 to 127 are
        // also not taken from Java's Long cache, so boxing them while decoding allocates as a real response does
        List<PlayerStats> rows = new ArrayList<>(LARGEST_RESPONSE_PLAYERS);
        long value = Long.MIN_VALUE;
        for (int i = 0; i < LARGEST_RESPONSE_PLAYERS; i++) {
            List<Long> values = new ArrayList<>(Protocol.MAX_STAT_IDS);
            for (int s = 0; s < Protocol.MAX_STAT_IDS; s++) {
                values.add(value++);
            }
            rows.add(new PlayerStats(new UUID(0, i), values));
        }
        largestResponse = new StatsResponsePayload(largestIds, rows);
        largestResponseOut = ByteBufAllocator.DEFAULT.buffer();
        largestResponseEncoded = encoded(StatsResponsePayload.STREAM_CODEC, largestResponse);
        // ID count, then per ID a 2-byte length and its characters of 3 bytes; player count, then per player the UUID, the value count and one 10-byte value per ID.
        // Checked, so a change to the input cannot quietly make IDs or values shorter
        int largestResponseBytes = 1 + Protocol.MAX_STAT_IDS * (2 + 3 * Protocol.MAX_STAT_ID_LENGTH) + 1 + LARGEST_RESPONSE_PLAYERS * (16 + 1 + Protocol.MAX_STAT_IDS * 10);
        if (largestResponseEncoded.readableBytes() != largestResponseBytes) {
            throw new IllegalStateException("the largest response should take " + largestResponseBytes + " bytes, not " + largestResponseEncoded.readableBytes());
        }

        hello = typicalHello(Protocol.VERSION);
        helloOut = ByteBufAllocator.DEFAULT.buffer();
        helloEncoded = encoded(HelloPayload.STREAM_CODEC, hello);

        // A hello as a later protocol version could send it: today's fields with the same definitions, then bytes the decoder must skip
        newerHelloEncoded = encoded(HelloPayload.STREAM_CODEC, typicalHello(Protocol.VERSION + 1));
        newerHelloEncoded.writeZero(NEWER_HELLO_EXTRA_BYTES);
        if (newerHelloEncoded.readableBytes() != helloEncoded.readableBytes() + NEWER_HELLO_EXTRA_BYTES) {
            throw new IllegalStateException(
                    "the newer hello should take today's " + helloEncoded.readableBytes() + " bytes and " + NEWER_HELLO_EXTRA_BYTES + " more, not " + newerHelloEncoded.readableBytes());
        }

        largestHello = largestHello();
        largestHelloOut = ByteBufAllocator.DEFAULT.buffer();
        largestHelloEncoded = encoded(HelloPayload.STREAM_CODEC, largestHello);
        // Per mod its ID and name, per definition two IDs, three keys, two texts and the unit: their characters alone, without lengths and numbers.
        // Checked, so a change to the input cannot quietly make them shorter
        int largestHelloTextBytes = Protocol.MAX_DEFINITIONS * (Protocol.MAX_DEFINITION_ID_LENGTH - 2 + Protocol.MAX_MOD_NAME_BYTES)
                + Protocol.MAX_DEFINITIONS * (2 * Protocol.MAX_DEFINITION_ID_LENGTH + 3 * Protocol.MAX_KEY_LENGTH + 2 * Protocol.MAX_TEXT_BYTES + Protocol.MAX_UNIT_BYTES);
        if (largestHelloEncoded.readableBytes() <= largestHelloTextBytes) {
            throw new IllegalStateException("the largest hello should take more than the " + largestHelloTextBytes + " bytes of its texts, not " + largestHelloEncoded.readableBytes());
        }
    }

    /**
     * A hello of a server with two mods: of three definitions each, one is a plain general stat, one a general stat with every optional field, and one about items, which come in a tag or all together
     * in turn.
     *
     * @param protocolVersion the protocol version it names
     * @return the hello
     */
    private static HelloPayload typicalHello(int protocolVersion) {
        List<StatDescription> definitions = new ArrayList<>(TYPICAL_DEFINITIONS);
        for (int i = 0; i < TYPICAL_DEFINITIONS; i++) {
            StatText name = new StatText("stat.questmod.quest_line_" + i, "Quest Line " + i + " Completed");
            StatText type = new StatText("stat_type.shopmod.sold_" + i, "Times Sold in Shop " + i);
            definitions.add(switch (i % 3) {
            case 0 -> new StatDescription(Identifier.parse("questmod:quest_line_" + i), StatKind.COUNTER, name, null, ValueFormat.of(Form.NUMBER), null, null);
            case 1 -> new StatDescription(Identifier.parse("questmod:gold_" + i), StatKind.GAUGE, name, type, new ValueFormat(Form.DECIMALS, 2, new StatText("unit.questmod.gold", "%s Gold")), null,
                    Identifier.parse("minecraft:gold_ingot"));
            default -> new StatDescription(Identifier.parse("shopmod:sold_" + i), StatKind.COUNTER, null, type, ValueFormat.of(Form.NUMBER),
                    i % 2 == 0 ? new StatTarget(Sort.ITEM, StatAbout.Scope.TAG, Identifier.parse("minecraft:swords")) : new StatTarget(Sort.ITEM, StatAbout.Scope.EVERY, null), null);
            });
        }
        return new HelloPayload(protocolVersion, ServerSettings.REFRESH_INTERVAL.defaultValue(), List.of(new ModName("questmod", "Quest Mod"), new ModName("shopmod", "The Shop")), definitions);
    }

    /**
     * The largest hello a server can send: the most mods and definitions, each definition a general one, the form that takes the most bytes, with every field at its limit. The names are CJK
     * ideographs of 3 bytes each, filled up with letters, as they are in a hello for a player who reads them.
     *
     * @return the hello
     */
    private static HelloPayload largestHello() {
        String key = "k".repeat(Protocol.MAX_KEY_LENGTH);
        StatText text = new StatText(key, textOf(Protocol.MAX_TEXT_BYTES));
        ValueFormat format = new ValueFormat(Form.DECIMALS, 9, new StatText(key, textOf(Protocol.MAX_UNIT_BYTES)));
        List<ModName> mods = new ArrayList<>(Protocol.MAX_DEFINITIONS);
        List<StatDescription> definitions = new ArrayList<>(Protocol.MAX_DEFINITIONS);
        for (int i = 0; i < Protocol.MAX_DEFINITIONS; i++) {
            // All different: a three-digit number, then the same character up to the limit. A namespace leaves room for the colon and a path of one character
            String number = String.format("%03d", i);
            mods.add(new ModName(number + "m".repeat(Protocol.MAX_DEFINITION_ID_LENGTH - 2 - number.length()), textOf(Protocol.MAX_MOD_NAME_BYTES)));
            Identifier id = Identifier.parse("m:" + number + "s".repeat(Protocol.MAX_DEFINITION_ID_LENGTH - 2 - number.length()));
            definitions.add(new StatDescription(id, StatKind.GAUGE, text, text, format, null, id));
        }
        return new HelloPayload(Protocol.VERSION, ServerSettings.REFRESH_INTERVAL.defaultValue(), mods, definitions);
    }

    /**
     * A text of exactly the given length in UTF-8, as many ideographs as fit and then letters.
     *
     * @param bytes the length in bytes
     * @return the text
     */
    private static String textOf(int bytes) {
        return "\u4E00".repeat(bytes / 3) + "a".repeat(bytes % 3);
    }

    /**
     * The most IDs, each as long as allowed, all different. The limit counts characters, so each one takes 3 bytes in UTF-8 (CJK ideographs from U+4E00), the most bytes a peer can send; ASCII digits
     * would be the cheapest case.
     */
    private static List<String> largestStatIds() {
        List<String> ids = new ArrayList<>(Protocol.MAX_STAT_IDS);
        for (int i = 0; i < Protocol.MAX_STAT_IDS; i++) {
            ids.add(String.valueOf((char) (0x4E00 + i)).repeat(Protocol.MAX_STAT_ID_LENGTH));
        }
        return ids;
    }

    /** The response's input depends on the player count; only the typical response benchmarks take this state. */
    @State(Scope.Thread)
    public static class StatsResponseInput {
        @Param({ "1", "10", "50" })
        public int players;

        StatsResponsePayload payload;
        ByteBuf out;
        ByteBuf encoded;

        @Setup
        public void setUp() {
            List<PlayerStats> rows = new ArrayList<>();
            for (int i = 0; i < players; i++) {
                // Fixed UUIDs and values: the same input in every run and in both versions of a comparison
                rows.add(new PlayerStats(new UUID(0, i), List.of(72_000L + i, (long) i)));
            }
            payload = new StatsResponsePayload(List.of("minecraft.custom:minecraft.play_time", "minecraft.custom:minecraft.deaths"), rows);
            out = ByteBufAllocator.DEFAULT.buffer();
            encoded = encoded(StatsResponsePayload.STREAM_CODEC, payload);
        }
    }

    // B-13: the ID list copied, or a buffer per string beyond Minecraft's own
    @Benchmark
    public int b13_encodeStatsRequest() {
        return send(requestOut, StatsRequestPayload.STREAM_CODEC, request);
    }

    // B-14: the duplicate check building more than one set, or the list copied twice
    @Benchmark
    public StatsRequestPayload b14_decodeStatsRequest() {
        return StatsRequestPayload.STREAM_CODEC.decode(requestEncoded.readerIndex(0));
    }

    // B-15: the duplicate check done pairwise (quadratic in the IDs), or the codec switched to a string codec without a length bound
    @Benchmark
    public StatsRequestPayload b15_decodeLargestStatsRequest() {
        return StatsRequestPayload.STREAM_CODEC.decode(largestRequestEncoded.readerIndex(0));
    }

    // B-16: a copy per player row, or cost growing faster than the players
    @Benchmark
    public int b16_encodeStatsResponse(StatsResponseInput input) {
        return send(input.out, StatsResponsePayload.STREAM_CODEC, input.payload);
    }

    // B-17: boxing or copying per value beyond the payload's one immutable list per row
    @Benchmark
    public StatsResponsePayload b17_decodeStatsResponse(StatsResponseInput input) {
        return StatsResponsePayload.STREAM_CODEC.decode(input.encoded.readerIndex(0));
    }

    // B-18: values or IDs decoded through an extra buffer or list, or each value boxed twice; both grow with players × stats
    @Benchmark
    public StatsResponsePayload b18_decodeLargestStatsResponse() {
        return StatsResponsePayload.STREAM_CODEC.decode(largestResponseEncoded.readerIndex(0));
    }

    // B-19: the same for encoding, which later versions with more stat columns pay on the server
    @Benchmark
    public int b19_encodeLargestStatsResponse() {
        return send(largestResponseOut, StatsResponsePayload.STREAM_CODEC, largestResponse);
    }

    // B-20: a payload created per hello, or more buffers than the one each definition and each format needs to find its length
    @Benchmark
    public int b20_encodeHello() {
        return send(helloOut, HelloPayload.STREAM_CODEC, hello);
    }

    // B-21: fields read through an intermediate buffer, a string decoded twice, or more than the hello's records and lists created
    @Benchmark
    public HelloPayload b21_decodeHello() {
        return HelloPayload.STREAM_CODEC.decode(helloEncoded.readerIndex(0));
    }

    // B-22: appended bytes read one by one or copied instead of skipped
    @Benchmark
    public HelloPayload b22_decodeNewerHello() {
        return HelloPayload.STREAM_CODEC.decode(newerHelloEncoded.readerIndex(0));
    }

    // B-44: the length of a definition found by encoding it twice, or a buffer per definition that is allocated instead of taken from the pool; every join of a player pays it
    @Benchmark
    public int b44_encodeLargestHello() {
        return send(largestHelloOut, HelloPayload.STREAM_CODEC, largestHello);
    }

    // B-45: a list that grows step by step although the count is known, or a definition's bytes copied before they are read
    @Benchmark
    public HelloPayload b45_decodeLargestHello() {
        return HelloPayload.STREAM_CODEC.decode(largestHelloEncoded.readerIndex(0));
    }

    /**
     * Writes the payload as Minecraft sends it: the type's identifier, then the payload's own bytes. Returns the byte count, so the JIT cannot drop the work.
     */
    private static <T extends CustomPacketPayload> int send(ByteBuf out, StreamCodec<ByteBuf, T> codec, T payload) {
        out.clear();
        Identifier.STREAM_CODEC.encode(out, payload.type().id());
        codec.encode(out, payload);
        return out.writerIndex();
    }

    /** The payload's bytes, written once; decoding only moves the reader index, so a benchmark rewinds them. */
    private static <T> ByteBuf encoded(StreamCodec<ByteBuf, T> codec, T payload) {
        ByteBuf buffer = ByteBufAllocator.DEFAULT.buffer();
        codec.encode(buffer, payload);
        return buffer;
    }
}
