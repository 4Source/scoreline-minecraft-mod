package io.github.foursource.scoreline.client.ui.tabview;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.Blackhole;

/**
 * One player's hearts for one frame, as the painter asks for them: the layout, then for each heart its position, container and sprites. The inputs are fields, so the JIT cannot fold the arithmetic
 * into constants.
 */
@State(Scope.Thread)
public class HeartsLayoutBenchmark {
    /** Full health, not blinking: 10 hearts side by side. */
    private int typicalHealth;
    private boolean isTypicalBlinking;

    /** Health 40, blinking: 20 hearts, absorbing from the 11th, squeezed into the room of 10. */
    private int worstHealth;
    private boolean isWorstBlinking;

    private int width;

    @Setup
    public void setUp() {
        typicalHealth = 20;
        isTypicalBlinking = false;
        worstHealth = 40;
        isWorstBlinking = true;
        width = HeartsLayout.HEARTS_WIDTH;

        HeartsLayout worst = HeartsLayout.of(worstHealth, worstHealth, isWorstBlinking, width);
        if (worst.spacing() >= 9 || worst.isText()) {
            throw new IllegalStateException("health 40 should squeeze the hearts without turning into text");
        }
        if (worst.lostSprite(0) == null) {
            throw new IllegalStateException("blinking hearts should flash the lost health");
        }
    }

    // B-32: an object per heart or per call (a list of sprites, a boxed position)
    @Benchmark
    public void b32_typicalHearts(Blackhole blackhole) {
        paint(HeartsLayout.of(typicalHealth, typicalHealth, isTypicalBlinking, width), blackhole);
    }

    // B-33: a sprite chosen by searching or by string building, or the arithmetic repeated per heart
    @Benchmark
    public void b33_worstHearts(Blackhole blackhole) {
        paint(HeartsLayout.of(worstHealth, worstHealth, isWorstBlinking, width), blackhole);
    }

    /** What the painter asks a layout for, each answer consumed so none of the calls is dropped. */
    private static void paint(HeartsLayout layout, Blackhole blackhole) {
        blackhole.consume(layout.isEmpty());
        blackhole.consume(layout.isText());
        for (int heart = 0; heart < layout.slots(); heart++) {
            blackhole.consume(layout.heartX(heart));
            blackhole.consume(layout.container());
            blackhole.consume(layout.lostSprite(heart));
            blackhole.consume(layout.healthSprite(heart));
        }
    }
}
