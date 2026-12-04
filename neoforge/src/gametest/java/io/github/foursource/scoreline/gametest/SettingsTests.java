package io.github.foursource.scoreline.gametest;

import java.util.List;
import java.util.Optional;

import io.github.foursource.scoreline.Constants;
import io.github.foursource.scoreline.ScorelineNeoForge;
import io.github.foursource.scoreline.net.payload.HelloPayload;
import io.github.foursource.scoreline.server.ServerSettings;
import io.github.foursource.scoreline.settings.Setting.IntegerSetting;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Game tests of the server settings on a running server.
 * <p>
 * They run in an environment of their own, so in a batch of their own: a change sends a hello to every modded player online, which would break the hello count of the join tests. The settings outlive
 * the batch, so each test sets back what it changed.
 */
public final class SettingsTests {
    private SettingsTests() {}

    /**
     * Lists this group's tests for {@link GameTestRegistration}.
     *
     * @return the tests of this group
     */
    static List<GameTestCase> tests() {
        return List.of(new GameTestCase("t371_change_sends_hello_again", SettingsTests::t371_changeSendsHelloAgain, 20, "settings"));
    }

    // Bug: the loader not wiring onRefreshIntervalChanged, or NeoForge refusing to send on a channel the vanilla client lacks
    private static void t371_changeSendsHelloAgain(GameTestHelper helper) {
        MockClient modded = MockClient.connect(helper, MockClient.Kind.MODDED);
        MockClient vanilla = MockClient.connect(helper, MockClient.Kind.VANILLA);
        Optional<ServerSettings> running = ScorelineNeoForge.runningServerSettings();
        helper.assertTrue(running.isPresent(), "no server settings while the server runs");
        ServerSettings settings = running.orElseThrow();

        // One step up, or down at the maximum: an allowed value other than the current one, whatever the file held, so the setter changes it as given.
        // Game tests run on the server thread, as the setter requires
        IntegerSetting interval = ServerSettings.REFRESH_INTERVAL;
        int original = settings.get(interval);
        int changed = original + interval.step() <= interval.max() ? original + interval.step() : original - interval.step();
        settings.set(interval, changed);
        List<HelloPayload> hellos;
        List<CustomPacketPayload> modPayloads;
        try {
            hellos = modded.receivedPayloads(HelloPayload.class);
            // Any Scoreline payload counts, not only the hello
            modPayloads = vanilla.receivedPayloads(CustomPacketPayload.class).stream().filter(payload -> payload.type().id().getNamespace().equals(Constants.MOD_ID)).toList();
        }
        finally {
            // The server and its settings outlive this batch: later tests expect the value the run started with, also when this test fails
            settings.set(interval, original);
        }

        helper.assertTrue(hellos.size() == 2, "expected 2 hellos, got " + hellos.size());
        helper.assertTrue(hellos.getLast().refreshMillis() == changed, "expected the second hello with " + changed + " ms, got " + hellos.getLast());
        helper.assertTrue(modPayloads.isEmpty(), "expected 0 scoreline payloads for the vanilla client, got " + modPayloads.size());
        helper.assertTrue(vanilla.isConnected(), "expected the vanilla client to stay connected");
        helper.succeed();
    }
}
