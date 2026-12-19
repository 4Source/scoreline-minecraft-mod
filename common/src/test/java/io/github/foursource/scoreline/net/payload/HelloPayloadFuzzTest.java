package io.github.foursource.scoreline.net.payload;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.code_intelligence.jazzer.junit.FuzzTest;

/** Fuzzes the hello, whose hand-written decoder skips the bytes it does not know and reads the stat definitions of other mods. */
public class HelloPayloadFuzzTest {
    /**
     * Gives the fuzzer a real hello with every kind of field to change, which it would hardly find by itself. Read from the golden file, so there is no second copy of it.
     *
     * @return the hello of protocol version 3
     * @throws IOException if the golden file cannot be read
     */
    static List<Arguments> goldenHello() throws IOException {
        // The cast keeps the array one argument instead of one per byte
        return List.of(Arguments.of((Object) PayloadBytes.readGolden(3, "hello")));
    }

    /**
     * Bug: skipping the bytes a newer hello appends fails for some lengths; a broken definition ends in another exception than the ones for malformed input
     */
    @MethodSource("goldenHello")
    @FuzzTest(maxDuration = "120s")
    void t113_helloDecoder(byte[] data) {
        FuzzAssertions.assertDecodesSafely(HelloPayload.STREAM_CODEC, data);
    }
}
