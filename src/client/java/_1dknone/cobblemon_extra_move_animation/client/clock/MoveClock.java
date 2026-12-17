package _1dknone.cobblemon_extra_move_animation.client.clock;

/**
 * A move's time on the client, kept the way Cobblemon keeps the time of the move's animations, so what Java draws and
 * sets off stays on the frames the Pokemon move on. Each effect that the server starts along with the animations keeps
 * one, from the moment its packet arrives.
 *
 * <p>Cobblemon starts an animation at the Pokemon's age plus the partial tick of the last frame drawn, and the server
 * sends a move's animations and its Java effects in the same tick. So this clock starts where that frame left off, which
 * is mostly somewhere inside a tick. Counting from the tick itself ran the effects up to 0.05 s ahead of the animations
 * (0.043 s, measured in singleplayer).
 *
 * <p>Particles can only be set off on a tick, and they show up a little later ({@link #SNOWSTORM}, {@link #VANILLA}). So
 * one that belongs to a moment is set off on the tick that {@link #reached} picks for the moment less that delay.
 */
public final class MoveClock {
    public static final double SECONDS_PER_TICK = 0.05;
    /**
     * How much later a Cobblemon particle effect set off now shows: its emitter only joins the game's particles on the
     * next tick and emits on the one after. What it emits then stays where it was born for a tick before it moves.
     */
    public static final double SNOWSTORM = 0.1;
    /** How much later one of Minecraft's own particles added now shows: it only joins the game's particles on the next tick. */
    public static final double VANILLA = 0.05;

    /** The partial tick of the last frame drawn. */
    private static float lastFrame;

    private final float started = lastFrame;
    private int ticks;

    /** Runs every frame, before anything that frame's packets start: remembers how far into its tick the frame was. */
    public static void frame(float tickDelta) {
        lastFrame = tickDelta;
    }

    /** Runs once per client tick, before the time is read. */
    public void tick() {
        ticks++;
    }

    /** Seconds since the move started, this far into the current tick. */
    public double seconds(float tickDelta) {
        return (ticks + tickDelta - started) * SECONDS_PER_TICK;
    }

    /** Seconds since the move started, at the start of the frames that follow this tick. */
    public double now() {
        return seconds(0);
    }

    /**
     * Whether something that can only happen on a tick is due: this tick is the one closest to the moment, or a later
     * one.
     */
    public boolean reached(double moment) {
        return seconds(0.5F) >= moment;
    }

    /**
     * For what can start between two ticks (a camera shake): the seconds from the end of this tick until the moment,
     * once it comes before the next tick, or -1 while it is further off.
     */
    public double until(double moment) {
        double now = now();
        return now + SECONDS_PER_TICK > moment ? Math.max(0, moment - now) : -1;
    }
}
