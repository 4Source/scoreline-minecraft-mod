package io.github.foursource.scoreline.server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import org.jspecify.annotations.Nullable;

import io.github.foursource.scoreline.api.StatDefinition;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.stats.Stat;

/**
 * A game server for tests: its players are {@link FakePlayer}s, and it records every payload sent instead of sending it.
 */
class FakeGameServer implements GameServer<FakePlayer> {
    /** A payload {@link #sendTo} was asked to send, and to whom. */
    record Sent(FakePlayer player, CustomPacketPayload payload) {}

    /**
     * A value of an API stat that was asked for.
     *
     * @param player the player
     * @param definition the stat's definition; two definitions are equal only if they are the same object
     * @param object the item, block or entity type, or null for a general stat
     */
    record ApiRead(FakePlayer player, StatDefinition definition, @Nullable Object object) {}

    /** What {@link #apiValues} is looked up by: the player by UUID, as a test may change a player's channels. */
    private record ApiKey(UUID player, StatDefinition definition) {}

    /** The players online, in the server's order; tests change it. */
    final List<FakePlayer> online = new ArrayList<>();

    /** Every payload sent so far, in order. */
    final List<Sent> sent = new ArrayList<>();

    /** Runs for each payload as it is sent, after it is recorded; a test sets it to act at that moment, as a client answering at once would. */
    Consumer<Sent> onSend = payload -> {
    };

    /** Every value of an API stat asked for so far, in order, also where the answer was an error. */
    final List<ApiRead> apiReads = new ArrayList<>();

    /** The language each player's client reports, by the player's UUID; tests change it. A player without an entry plays in {@code en_us}. */
    final Map<UUID, String> languages = new HashMap<>();

    /** What the mods' value functions do, per player and definition. */
    private final Map<ApiKey, LongSupplier> apiValues = new HashMap<>();

    /**
     * Sets what a mod's value function does for a player, whatever object it is asked about. A stat without it fails the test, so a test states every value it reads.
     *
     * @param player the player
     * @param definition the stat's definition
     * @param value gives the value; it may throw, or move the test's clock, as a slow function would
     */
    void setApiValue(FakePlayer player, StatDefinition definition, LongSupplier value) {
        apiValues.put(new ApiKey(player.uuid(), definition), value);
    }

    @Override
    public List<FakePlayer> getOnlinePlayers() {
        return online;
    }

    @Override
    public UUID getUUIDOf(FakePlayer player) {
        return player.uuid();
    }

    @Override
    public String getLanguageOf(FakePlayer player) {
        return languages.getOrDefault(player.uuid(), "en_us");
    }

    @Override
    public boolean checkPlayerHasChannel(FakePlayer player, CustomPacketPayload.Type<?> type) {
        return player.channels().contains(type);
    }

    @Override
    public void sendTo(FakePlayer player, CustomPacketPayload payload) {
        Sent sending = new Sent(player, payload);
        sent.add(sending);
        onSend.accept(sending);
    }

    @Override
    public int getStatValueOf(FakePlayer player, Stat<?> stat) {
        Integer value = player.values().get(stat);
        if (value == null) {
            throw new IllegalStateException("no value of " + stat.getName() + " for " + player.uuid());
        }
        return value;
    }

    @Override
    public long getApiValueOf(FakePlayer player, StatDefinition definition, @Nullable Object object) {
        apiReads.add(new ApiRead(player, definition, object));
        LongSupplier value = apiValues.get(new ApiKey(player.uuid(), definition));
        if (value == null) {
            // Not an exception or an AssertionError: the server takes those for the mod's own and answers without a value, which would hide the mistake in the test
            throw new Error("no value of " + definition.id() + " for " + player.uuid());
        }
        return value.getAsLong();
    }
}
