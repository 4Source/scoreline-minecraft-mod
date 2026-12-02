package io.github.foursource.scoreline.client.ui.tabview;

/**
 * One player's hearts in the TAB list over time, with vanilla's rules: the displayed value follows the health one second late and decides how many heart containers are drawn, and the hearts blink for
 * a while after the health changes.
 * <p>
 * Ticks are the HUD's tick counter, 20 per second. The view keeps one instance per player while the list is open and drops them when it closes.
 */
public class HealthBlink {
    /** Ticks after the last change before {@link #displayedValue()} takes the new value. */
    private static final long DISPLAY_DELAY_TICKS = 20;
    /** How long the hearts blink after the health rises. */
    private static final long BLINK_AFTER_RISE_TICKS = 10;
    /** How long the hearts blink after the health drops. */
    private static final long BLINK_AFTER_DROP_TICKS = 20;
    /** Ticks the blinking overlay is shown in each blink period. */
    private static final long BLINK_ON_TICKS = 3;
    /** Ticks the blinking overlay is hidden in each blink period. */
    private static final long BLINK_OFF_TICKS = 3;

    /** The value of the last change. */
    private int lastValue;
    /** The health the hearts are drawn for; follows {@link #lastValue} after the delay. */
    private int displayedValue;
    /** The first tick that no longer blinks; 0 before the first change. */
    private long blinkUntilTick;
    /** The tick of the last change; the delay of {@link #displayedValue} counts from here. */
    private long lastChangeTick;

    /**
     * Starts with the health the player has when the list opens.
     *
     * @param value the health when the list opens; shown at once, without blinking
     */
    public HealthBlink(int value) {
        this.lastValue = value;
        this.displayedValue = value;
    }

    /**
     * Takes this frame's health. A changed value starts the blinking and restarts the delay of the displayed value; the same value again changes neither.
     *
     * @param value the current health
     * @param tick the current tick
     */
    public void update(int value, long tick) {
        // Rise and drop are compared separately, so an equal value passes neither. A single "value != lastValue" with a ternary for the
        // duration would hold a comparison that never sees an equal value, and whether it is "<" or "<=" could not be tested.
        if (value > lastValue) {
            startBlinking(value, tick, BLINK_AFTER_RISE_TICKS);
        }
        else if (value < lastValue) {
            startBlinking(value, tick, BLINK_AFTER_DROP_TICKS);
        }

        if (tick - lastChangeTick > DISPLAY_DELAY_TICKS) {
            displayedValue = value;
        }
    }

    /**
     * The health the hearts are drawn for. It decides how many heart containers are drawn and which hearts get the blinking overlay.
     *
     * @return the value of the last change once more than {@value #DISPLAY_DELAY_TICKS} ticks have passed since it, the one before until then
     */
    public int displayedValue() {
        return displayedValue;
    }

    /**
     * Whether the blinking overlay is drawn at this tick: until the blinking ends, {@value #BLINK_ON_TICKS} ticks on and {@value #BLINK_OFF_TICKS} off, counted back from its end.
     *
     * @param tick the current tick
     * @return true while blinking and in an "on" part
     */
    public boolean isBlinking(long tick) {
        // Ticks left until the blinking ends. Once it has ended they are 0 or negative, and so is the remainder (Java's % keeps the sign),
        // which is never an "on" part.
        return (blinkUntilTick - tick) % (BLINK_ON_TICKS + BLINK_OFF_TICKS) >= BLINK_OFF_TICKS;
    }

    /**
     * Records a change: the hearts blink from this tick on, and the delay of the displayed value starts again.
     *
     * @param value the new health
     * @param tick the tick of the change
     * @param durationTicks how long the hearts blink
     */
    private void startBlinking(int value, long tick, long durationTicks) {
        blinkUntilTick = tick + durationTicks;
        lastValue = value;
        lastChangeTick = tick;
    }
}
