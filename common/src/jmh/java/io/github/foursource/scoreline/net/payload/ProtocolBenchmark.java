package io.github.foursource.scoreline.net.payload;

import io.github.foursource.scoreline.net.wire.PlayerStats;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

import io.github.foursource.scoreline.net.Protocol;
import io.github.foursource.scoreline.server.ServerSettings;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * The three payloads on the wire: typical messages, the most a client can make the server decode, the most a server can make a client decode, and a hello from a newer server.
 * <p>
 * Encode benchmarks write into a buffer from {@link ByteBufAllocator#DEFAULT}, as the game's network pipeline does: Minecraft's string writer takes a temporary buffer from the output buffer's
 * allocator for every string, and with Netty's unpooled allocator that is a slow native allocation the game never makes. Decode benchmarks read bytes written once in setup, into a buffer from the
 * same allocator because the game decodes from its pipeline's pooled buffers, and rewind them on every call.
 */
@State(Scope.Thread)
public class ProtocolBenchmark {
    /** Players in the largest response: the spec's largest server. */
    private static final int LARGEST_RESPONSE_PLAYERS = 50;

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

        hello = new HelloPayload(Protocol.VERSION, ServerSettings.REFRESH_INTERVAL.defaultValue());
        helloOut = ByteBufAllocator.DEFAULT.buffer();
        helloEncoded = encoded(HelloPayload.STREAM_CODEC, hello);

        // A hello as a later protocol version could send it: today's three fields (version, seconds, and milliseconds, which takes two bytes as a VarInt), then bytes the decoder must skip
        newerHelloEncoded = encoded(HelloPayload.STREAM_CODEC, hello);
        newerHelloEncoded.writeZero(NEWER_HELLO_EXTRA_BYTES);
        if (newerHelloEncoded.readableBytes() != 4 + NEWER_HELLO_EXTRA_BYTES) {
            throw new IllegalStateException("the newer hello should take today's 4 bytes and " + NEWER_HELLO_EXTRA_BYTES + " more, not " + newerHelloEncoded.readableBytes());
        }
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

    // B-20: a payload or buffer created per hello
    @Benchmark
    public int b20_encodeHello() {
        return send(helloOut, HelloPayload.STREAM_CODEC, hello);
    }

    // B-21: fields read through an intermediate buffer, or more than the one payload record created
    @Benchmark
    public HelloPayload b21_decodeHello() {
        return HelloPayload.STREAM_CODEC.decode(helloEncoded.readerIndex(0));
    }

    // B-22: appended bytes read one by one or copied instead of skipped
    @Benchmark
    public HelloPayload b22_decodeNewerHello() {
        return HelloPayload.STREAM_CODEC.decode(newerHelloEncoded.readerIndex(0));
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
