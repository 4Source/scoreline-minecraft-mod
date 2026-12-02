package io.github.foursource.scoreline.client;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

/**
 * A connection that allocates nothing, so a benchmark measures only {@link ScorelineClient}: the server has every channel, and sending only counts the payload and keeps the last one.
 */
public class BenchmarkServerConnection implements ServerConnection {
    /** How many payloads were sent, so a setup can check how often its scenario sends. */
    public int sentCount;

    /** The last payload sent; kept so the JIT cannot drop the request the client builds. */
    public CustomPacketPayload lastSent;

    @Override
    public boolean checkServerHasChannel(Type<?> type) {
        return true;
    }

    @Override
    public void sendToServer(CustomPacketPayload payload) {
        sentCount++;
        lastSent = payload;
    }
}
