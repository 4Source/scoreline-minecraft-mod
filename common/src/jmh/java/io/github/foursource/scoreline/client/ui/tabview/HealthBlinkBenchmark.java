package io.github.foursource.scoreline.client.ui.tabview;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.Blackhole;

/**
 * One player's hearts for one frame, which the TAB view updates for every player while a health objective is shown: the frame's health goes in, then the blinking is asked for. Each call is one tick
 * later, as if every frame were a new tick.
 */
@State(Scope.Thread)
public class HealthBlinkBenchmark {
    /** The highest health, in half hearts. */
    private static final int FULL_HEALTH = 20;

    /** Hearts that have not changed for a long time. */
    private HealthBlink steady;
    private long steadyTick;

    /** Hearts that lose half a heart on every call. */
    private HealthBlink dropping;
    private long droppingTick;
    private int droppingHealth;

    @Setup
    public void setUp() {
        steady = new HealthBlink(FULL_HEALTH);
        // Long after the last change, so neither the delay nor the blinking is running
        steadyTick = 1_000;
        steady.update(FULL_HEALTH, steadyTick);
        if (steady.isBlinking(steadyTick) || steady.isBlinking(steadyTick + 3)) {
            throw new IllegalStateException("unchanged hearts should not blink");
        }

        dropping = new HealthBlink(FULL_HEALTH);
        droppingHealth = FULL_HEALTH;
        drop();
        // The overlay is on for 3 ticks in every 6; after a drop it is on 3 ticks later
        if (!dropping.isBlinking(droppingTick + 3)) {
            throw new IllegalStateException("hearts that drop should blink");
        }
    }

    // B-11: work done for an unchanged value: the blinking restarted, or the displayed value recomputed through more than one comparison
    @Benchmark
    public boolean b11_updateSteady() {
        steadyTick++;
        steady.update(FULL_HEALTH, steadyTick);
        return steady.isBlinking(steadyTick);
    }

    // B-12: an object per change, or the blink state computed from more than the last change
    @Benchmark
    public boolean b12_updateDropping(Blackhole blackhole) {
        boolean isBlinking = drop();
        // The displayed value is what the view draws the containers for; consumed so its update is not dropped
        blackhole.consume(dropping.displayedValue());
        return isBlinking;
    }

    /** One tick later, half a heart less (full again after the last), then the blinking at that tick. */
    private boolean drop() {
        droppingTick++;
        droppingHealth = droppingHealth > 1 ? droppingHealth - 1 : FULL_HEALTH;
        dropping.update(droppingHealth, droppingTick);
        return dropping.isBlinking(droppingTick);
    }
}
