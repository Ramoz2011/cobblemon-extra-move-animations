package _1dknone.cobblemon_extra_move_animation.client.pulse;

import _1dknone.cobblemon_extra_move_animation.battle.MoveOutcome;
import _1dknone.cobblemon_extra_move_animation.client.pulse.PulseShapes.Strip;
import _1dknone.cobblemon_extra_move_animation.client.render.Body;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * What one pulse looks like at any moment: give it a {@link PulseStage} and a time, and it draws
 * <ol>
 *   <li>the gathering: an aura of dark flames round the user's body, dark rings closing in over the ground,
 *       strands of black and violet energy winding up the body and into the sphere;</li>
 *   <li>the sphere: a churning black ball veined with violet, ringed by crescents and torn wisps, growing
 *       with a jolt and a ring at each pulse;</li>
 *   <li>the flight: the sphere drawn out by its speed, a trail of smoke with strands wound round it, and the
 *       rings it leaves standing in its wake;</li>
 *   <li>the burst: a flash, a dark ball swelling out, black and violet shockwaves in every plane and one over
 *       the ground, streaks of darkness flung out;</li>
 *   <li>the fading: the rings break up, the last strands curl upwards and go out.</li>
 * </ol>
 * It holds no state between frames: everything follows from the time, the stage and the seed, so every
 * player sees the same pulse.
 */
final class PulseScene {
    private static final float[] PLAIN = {1F, 1F, 1F};
    /** Takes the glare off the violet, for parts that sit behind others. */
    private static final float[] MUTED = {0.72F, 0.62F, 0.86F};
    /** So dark that only a breath of violet is left: for shadows on the ground. */
    private static final float[] SHADOW = {0.2F, 0.1F, 0.32F};
    /** A little lighter, because against the sky a see-through shadow looks grey. */
    private static final float[] VEIL = {0.42F, 0.26F, 0.68F};
    private static final double TURN = 2 * Math.PI;

    private static final int ORBIT_RINGS = 3;
    private static final int LICKS = 7;
    private static final int INFLOWS = 11;
    private static final int COILS = 3;
    private static final int BLAST_RINGS = 3;
    private static final int RAYS = 14;

    private final PulseStyle style;
    private final PulseShapes shapes = new PulseShapes();

    // laid out once from the seed
    private final double[] strandTurn;
    private final double[] strandVary;
    private final double[] orbitTilt = new double[ORBIT_RINGS];
    private final double[] lickTurn = new double[LICKS];
    private final double[] inflowTurn = new double[INFLOWS];
    private final double[] inflowRise = new double[INFLOWS];
    private final double[] wakeTilt = new double[24];
    private final double[] wakeThick = new double[24];
    private final double[] blastTilt = new double[BLAST_RINGS];
    private final double[] blastThick = new double[BLAST_RINGS + 2];
    private final double[][] streak;
    private final double[] streakVary;
    private final double[] flameTurn;
    private final double[] flameVary;
    private final double[] wispTurn;
    private final double[] wispVary;

    private PulseStage stage;
    private PulseShapes.Ground userGround;
    private PulseShapes.Ground burstGround;

    PulseScene(PulseStyle style, int seed) {
        this.style = style;
        RandomSource random = RandomSource.create(seed);
        strandTurn = spread(random, style.strands, 2.4);   // the golden angle keeps each one clear of the last
        strandVary = vary(random, style.strands);
        for (int i = 0; i < ORBIT_RINGS; i++) {
            orbitTilt[i] = TURN * (i + 0.6 * random.nextDouble()) / ORBIT_RINGS;
        }
        fill(lickTurn, spread(random, LICKS, TURN / LICKS));
        fill(inflowTurn, spread(random, INFLOWS, 2.4));
        fill(inflowRise, vary(random, INFLOWS));
        for (int i = 0; i < wakeTilt.length; i++) {
            wakeTilt[i] = random.nextDouble() * TURN;
            wakeThick[i] = random.nextDouble() * TURN;
        }
        for (int i = 0; i < BLAST_RINGS; i++) {
            blastTilt[i] = TURN * (i + 0.5 * random.nextDouble()) / BLAST_RINGS;
        }
        for (int i = 0; i < blastThick.length; i++) {
            blastThick[i] = random.nextDouble() * TURN;
        }
        // evenly over a ball, less what would go straight into the ground
        streak = new double[style.streaks][];
        streakVary = vary(random, style.streaks);
        double turn = random.nextDouble() * TURN;
        for (int i = 0; i < style.streaks; i++) {
            double y = 0.98 - 1.4 * (i + 0.5 + 0.5 * (random.nextDouble() - 0.5)) / style.streaks;
            double flat = Math.sqrt(Math.max(0, 1 - y * y));
            double angle = turn + 2.4 * i + 0.4 * (random.nextDouble() - 0.5);
            streak[i] = new double[]{flat * Math.cos(angle), y, flat * Math.sin(angle)};
        }
        flameTurn = spread(random, style.flames, 2.4);
        flameVary = vary(random, style.flames);
        wispTurn = spread(random, style.wisps, 2.4);
        wispVary = vary(random, style.wisps);
    }

    /** Sets the scene; {@code userGround} and {@code burstGround} are the ground round the user and round the burst. */
    void place(PulseStage stage, PulseShapes.Ground userGround, PulseShapes.Ground burstGround) {
        this.stage = stage;
        this.userGround = userGround;
        this.burstGround = burstGround;
    }

    PulseShapes shapes() {
        return shapes;
    }

    // ================================================================= the sphere's place and size
    /** 0 as the sphere leaves the user's hands, 1 as it reaches the end of its flight. */
    double flown(double t) {
        if (t <= style.launch) {
            return 0;
        }
        // heavy off the mark, then fast: the target is reached at `impact` however far the flight goes on
        double u = (t - style.launch) / (style.impact - style.launch);
        double share = u <= 1 ? 0.3 * u + 0.7 * u * u : 1 + 1.7 * (u - 1);
        return Math.min(1, share * stage.arrival);
    }

    /** When the sphere passes the point {@code share} of the way along its flight. */
    private double passes(double share) {
        double s = share / stage.arrival;
        double u = s <= 1 ? (-0.3 + Math.sqrt(0.09 + 2.8 * s)) / 1.4 : 1 + (s - 1) / 1.7;
        return style.launch + u * (style.impact - style.launch);
    }

    /** When the flight is over. */
    double landed() {
        return passes(1);
    }

    Vec3 sphereAt(double t) {
        if (t >= style.launch) {
            return stage.along(flown(t));
        }
        // drawn back to be thrown
        double back = smooth((t - style.windup) / (style.launch - style.windup)) * stage.radius * 0.55;
        return stage.hold.subtract(stage.forward.scale(back));
    }

    /** The sphere's size as a share of its full radius; 0 when there is none. */
    double sphereSize(double t) {
        if (t < style.form || t >= landed()) {
            return 0;
        }
        double grown = smooth((t - style.form) / (style.full - style.form));
        double size = 0.1 + 0.9 * Math.pow(grown, 0.85);
        size += 0.17 * jolt(t);
        // squeezed as it is drawn back, and a missed one comes apart past the target
        size *= 1 - 0.12 * bump((t - style.windup) / (style.launch - style.windup + 0.04));
        if (stage.outcome == MoveOutcome.MISSED) {
            double past = (flown(t) - stage.arrival) / Math.max(0.05, 1 - stage.arrival);
            size *= 1 - Math.pow(clamp(past), 1.6);
        }
        return size;
    }

    /** 1 right after a pulse, dying away before the next. */
    private double jolt(double t) {
        double sum = 0;
        for (float pulse : style.pulses) {
            double since = t - pulse;
            if (since >= 0) {
                sum += Math.min(1, since / 0.03) * Math.exp(-since * 13);
            }
        }
        return Math.min(1, sum);
    }

    /** How strong the sphere has become, 0..1. */
    private double power(double t) {
        return smooth((t - style.form) / (style.full - style.form));
    }

    // ================================================================= what is solid
    /** The sphere itself is the one solid thing here: it hides what is behind it. */
    void drawSolid(double t) {
        double size = sphereSize(t);
        if (size <= 0) {
            return;
        }
        Vec3 at = sphereAt(t);
        Vec3 f = stage.forward;
        shapes.ball(at.x, at.y, at.z, f.x, f.y, f.z, stage.radius * size, unrest(t), t, stretch(t),
                style.sphereSpin * t * (1 + speed(t)), 0.35 * Math.sin(2.3 * t) + 0.3, PLAIN, 0.6 + 0.3 * jolt(t), 1, 1);
    }

    /** How fast the sphere flies, 0..1: it is drawn out along its way as it speeds up. */
    private double speed(double t) {
        return t > style.launch ? 0.35 + 0.65 * clamp((t - style.launch) / 0.2) : 0;
    }

    private double stretch(double t) {
        return 1 + 0.3 * speed(t);
    }

    /** The sphere heaves hardest while it is young. */
    private double unrest(double t) {
        return style.sphereUnrest * (1.6 - 0.6 * power(t) + 0.8 * jolt(t));
    }

    // ================================================================= what glows
    void drawGlow(double t) {
        gathering(t);
        sphere(t);
        pulses(t);
        flight(t);
        burst(t);
        fading(t);
    }

    // ----------------------------------------------------------------- 1. gathering
    private void gathering(double t) {
        Body user = stage.user;
        double body = user.width() * 0.5;
        // a pool of shadow spreads under the user while it gathers its power, and drains once it is thrown
        double pool = smooth((t - style.gather) / 0.5) * (1 - smooth((t - style.launch) / 0.35));
        if (pool > 0) {
            double size = (body + style.rippleReach * 0.75) * (0.55 + 0.45 * pool) * (1 + 0.04 * Math.sin(9 * t));
            shapes.pool(user.feet().x, user.ground() + 0.02, user.feet().z, size, SHADOW, 0.85 * pool * userGround.open(0, 0));
        }
        // rings of dark energy closing in over the ground
        for (int i = 0; i < style.ripples; i++) {
            double k = (t - style.gather - i * style.rippleEvery) / style.rippleTime;
            if (k <= 0 || k >= 1) {
                continue;
            }
            double inner = body * 0.7 + 0.1;
            double radius = inner + (body + style.rippleReach - inner) * (1 - Math.pow(k, 1.5));
            double alpha = smooth(k / 0.3) * (1 - smooth((k - 0.8) / 0.2));
            shapes.ring.at(user.feet().x, user.ground() + 0.03, user.feet().z).onGround(userGround)
                    .size(radius, style.rippleWidth * (0.6 + 0.6 * k)).crescent(0.3, 2.1 * i + 5 * t).wobble(0.035, 7 * t + i)
                    .draw(Strip.DARK, PLAIN, 0.95 * alpha);
        }
        aura(t);
        // strands winding up round the body and into the sphere
        for (int i = 0; i < style.strands; i++) {
            strand(t, i);
        }
    }

    /**
     * The dark aura: tongues of black flame licking up round the body, thicker and taller as its power
     * builds. The ones between it and the camera stay thin, so it is never hidden.
     */
    private void aura(double t) {
        double lit = smooth((t - style.gather) / 0.25) * (1 - smooth((t - style.launch) / 0.22));
        if (lit <= 0) {
            return;
        }
        Body user = stage.user;
        double power = smooth((t - style.gather) / (style.full - style.gather));
        double strength = lit * (0.4 + 0.6 * power);
        Vec3 eye = shapes.camera();
        double ex = eye.x - user.feet().x, ez = eye.z - user.feet().z;
        double flat = Math.max(1.0E-4, Math.sqrt(ex * ex + ez * ez));
        for (int i = 0; i < style.flames; i++) {
            // each one burns out and starts again somewhere else
            double clock = (t - style.gather) / (style.flameTime * (0.85 + 0.3 * flameVary[i])) + 0.618 * i;
            double round = Math.floor(clock), k = clock - round;
            double vary = fraction(flameVary[i] + 0.37 * round), angle = flameTurn[i] + 2.4 * round;
            double front = clamp(1.3 * (Math.cos(angle) * ex + Math.sin(angle) * ez) / flat);
            double bottom = user.ground() + 0.04 + user.height() * 0.4 * fraction(7.3 * vary);
            double tall = (0.3 + user.height() * (0.35 + 0.4 * power)) * (0.65 + 0.5 * vary);
            double head = Math.min(1, 1.7 * k), tail = Math.max(0, 1.6 * k - 0.6);
            double width = style.flameWidth * Mth.clamp(0.55 + 0.4 * user.height(), 0.7, 1.9) * (0.7 + 0.5 * vary) * (1 - 0.5 * front);
            shapes.ribbon.start();
            for (int p = 0; p < 9; p++) {
                double s = p / 8.0;
                double h = tail + (head - tail) * s;
                double a = angle + 0.45 * h + 0.3 * h * Math.sin(5 * h - 9 * t + 2.3 * i);
                double out = user.width() * 0.5 * (1.12 - 0.2 * h) + 0.1;
                // round at the bottom, drawn out to a point at the top
                shapes.ribbon.add(user.feet().x + Math.cos(a) * out, bottom + tall * h, user.feet().z + Math.sin(a) * out,
                        width * Math.min(0.25 + 3.2 * s, Math.pow(1 - s, 0.75) * 1.15), strength * (1 - 0.35 * front));
            }
            shapes.ribbon.draw(i % 4 == 3 ? Strip.BRIGHT : Strip.DARK, i % 4 == 3 ? MUTED : PLAIN, 0.29 * i - 1.8 * t);
        }
    }

    private void strand(double t, int i) {
        double head = (t - style.gather - i * style.strandEvery) / style.strandTime;
        double length = 0.42;
        if (head <= 0 || head - length >= 1) {
            return;
        }
        double vary = strandVary[i];
        double from = Math.max(0, head - length), to = Math.min(1, head);
        int points = 18;
        shapes.ribbon.start();
        for (int p = 0; p < points; p++) {
            double s = p / (points - 1.0);          // 0 at its tail, 1 at its head
            double k = from + (to - from) * s;
            Vec3 at = strandPath(k, strandTurn[i], vary);
            double taper = Math.pow(Math.sin(Math.PI * (0.06 + 0.9 * s)), 0.8);
            shapes.ribbon.add(at.x, at.y, at.z, style.strandWidth * (0.75 + 0.5 * vary) * taper, smooth(k / 0.12) * Math.min(1, 1.6 * s + 0.1));
        }
        shapes.ribbon.draw(i % 3 == 1 ? Strip.BRIGHT : Strip.DARK, i % 3 == 1 ? MUTED : PLAIN, -1.5 * t + i * 0.37);
    }

    /** The way a strand goes: round and up the body from the ground, closing in, then across into the sphere. */
    private Vec3 strandPath(double k, double turn, double vary) {
        Body user = stage.user;
        double out = user.width() * 0.5 + style.strandGap * (0.7 + 0.6 * vary);
        double angle = turn + TURN * style.strandTurns * Math.pow(k, 1.1);
        double radius = out * (1.15 - 0.4 * k);
        double bottom = user.ground() + 0.08;
        double y = bottom + (stage.hold.y + stage.radius * 0.4 - bottom) * Math.pow(k, 0.8) * (0.85 + 0.3 * vary);
        double x = user.feet().x + Math.cos(angle) * radius, z = user.feet().z + Math.sin(angle) * radius;
        double in = smooth((k - 0.58) / 0.42);
        Vec3 hold = stage.hold;
        return new Vec3(x + (hold.x - x) * in, y + (hold.y - y) * in, z + (hold.z - z) * in);
    }

    // ----------------------------------------------------------------- 2. the sphere
    private void sphere(double t) {
        double size = sphereSize(t);
        if (size <= 0) {
            return;
        }
        Vec3 at = sphereAt(t);
        double radius = stage.radius * size;
        double power = power(t);
        double jolt = jolt(t);
        Vec3 right = stage.right, up = stage.up, forward = stage.forward;
        // a veil of darkness round it, then the violet light at its edge
        shapes.ring.at(at.x, at.y, at.z).facingCamera().size(radius * 0.9, radius * (0.95 + 0.25 * jolt)).wobble(0.3, 6 * t)
                .drawHalo(VEIL, 0.85 * power);
        shapes.ring.at(at.x, at.y, at.z).facingCamera().size(radius * 0.95, radius * (0.42 + 0.3 * jolt)).wobble(0.34, 9 * t + 2)
                .drawHalo(PLAIN, 0.6 + 0.4 * power);
        shapes.rim(at.x, at.y, at.z, forward.x, forward.y, forward.z, radius, unrest(t), t, stretch(t), PLAIN, 0.7 + 0.3 * power);
        // crescents circling it, each in its own plane, none of them quite round
        for (int i = 0; i < ORBIT_RINGS; i++) {
            double spin = (i % 2 == 0 ? 1 : -1) * (2.3 + 0.5 * i) * t + orbitTilt[i];
            double tilt = 0.55 + 0.35 * i;
            Vec3 axis = tilted(forward, right, up, tilt, spin);
            shapes.ring.at(at.x, at.y, at.z).facing(axis.x, axis.y, axis.z)
                    .size(radius * (1.4 + 0.24 * i + 0.2 * jolt), radius * (i == 1 ? 0.11 : 0.17))
                    .crescent(0.08, (i % 2 == 0 ? -1 : 1) * 10 * t + 2 * i).wobble(0.09, 11 * t + i)
                    .draw(i == 1 ? Strip.BRIGHT : Strip.DARK, PLAIN, (0.35 + 0.65 * power) * smooth((t - style.form - 0.08 * i) / 0.15));
        }
        // torn wisps licking off its surface, trailing the way it turns (and streaming back once it flies)
        double flying = smooth((t - style.launch) / 0.1);
        for (int i = 0; i < LICKS; i++) {
            double turn = lickTurn[i] + 4.2 * t;
            double tall = 0.5 + 0.28 * Math.sin(9 * t + 2.1 * i) + 0.3 * jolt;
            double tilt = 0.5 * Math.sin(2.4 * i + 3 * t);
            shapes.ribbon.start();
            for (int p = 0; p < 8; p++) {
                double s = p / 7.0;
                double a = turn - 1.25 * s;
                double out = radius * (0.9 + tall * s);
                double back = radius * (tilt * s - flying * 1.5 * s);
                double cx = Math.cos(a) * out, cy = Math.sin(a) * out;
                shapes.ribbon.add(at.x + right.x * cx + up.x * cy + forward.x * back, at.y + right.y * cx + up.y * cy + forward.y * back,
                        at.z + right.z * cx + up.z * cy + forward.z * back, radius * 0.2 * Math.pow(1 - s, 0.7), (1 - 0.5 * s) * (0.4 + 0.6 * power));
            }
            shapes.ribbon.draw(Strip.DARK, PLAIN, i * 0.31 + t);
        }
        // darts of darkness drawn in from all sides while it grows
        double room = style.full - style.form;
        for (int i = 0; i < INFLOWS; i++) {
            double time = 0.26;
            double k = (t - style.form - 0.02 - (room - time + 0.08) * i / INFLOWS) / time;
            if (k <= 0 || k >= 1.35) {
                continue;
            }
            double far = stage.radius * (3.4 + 1.4 * inflowRise[(i + 3) % INFLOWS]);
            double rise = 1.7 * inflowRise[i] - 0.6;
            shapes.ribbon.start();
            for (int p = 0; p < 9; p++) {
                double s = p / 8.0;
                double q = clamp(k - 0.35 * (1 - s));
                double out = far + (radius * 0.6 - far) * Math.pow(q, 1.5);
                double a = inflowTurn[i] + 1.9 * Math.pow(q, 1.3);
                double flat = Math.cos(rise * (1 - 0.5 * q)) * out, high = Math.sin(rise * (1 - 0.5 * q)) * out;
                double cx = Math.cos(a) * flat, cz = Math.sin(a) * flat;
                Vec3 hold = stage.hold;
                shapes.ribbon.add(hold.x + cx, Math.max(hold.y + high, stage.user.ground() + 0.06), hold.z + cz,
                        stage.radius * 0.15 * Math.sin(Math.PI * (0.04 + 0.92 * s)), smooth(k / 0.2) * Math.min(1, 1.5 * s));
            }
            shapes.ribbon.draw(i % 3 == 2 ? Strip.BRIGHT : Strip.DARK, PLAIN, 0.4 * i - 2 * t);
        }
    }

    /** A ring thrown off at every pulse, and two at the launch. */
    private void pulses(double t) {
        for (int i = 0; i < style.pulses.length; i++) {
            wave(t, style.pulses[i], 0.38, stage.hold, i % 2 == 0 ? 0.35 : -0.4, 1.9 * i, 1.05, 2.5 + 0.35 * i, 0.24);
        }
        wave(t, style.launch, 0.34, stage.hold, 0.05, 0.7, 0.9, 3.5, 0.3);
        wave(t, style.launch + 0.05, 0.36, stage.hold.subtract(stage.forward.scale(stage.radius * 0.6)), -0.12, 3.6, 0.7, 2.6, 0.22);
    }

    /**
     * One distorted ring running out from a point, square to the flight but for a tilt: a black band with a
     * thin violet echo inside it that bends its own way.
     */
    private void wave(double t, double start, double time, Vec3 at, double tilt, double turn, double from, double to, double width) {
        double k = (t - start) / time;
        if (k <= 0 || k >= 1) {
            return;
        }
        Vec3 axis = tilted(stage.forward, stage.right, stage.up, tilt, turn);
        double out = 1 - Math.pow(1 - k, 2.4);
        double radius = stage.radius * (from + (to - from) * out);
        double band = stage.radius * width * (1 - 0.55 * k);
        shapes.ring.at(at.x, at.y, at.z).facing(axis.x, axis.y, axis.z).size(radius, band).crescent(0.22, turn * 2 + 3 * t)
                .wobble(0.08, 8 * t + turn).broken(Math.pow(k, 1.8)).draw(Strip.DARK, PLAIN, 0.95);
        shapes.ring.at(at.x, at.y, at.z).facing(axis.x, axis.y, axis.z).size(radius * 0.86, band * 0.5).crescent(0.5, turn)
                .wobble(0.12, -9 * t + turn).broken(Math.pow(k, 1.3)).draw(Strip.BRIGHT, PLAIN, 0.8);
    }

    // ----------------------------------------------------------------- 3. the flight
    private void flight(double t) {
        double over = landed();
        if (t <= style.launch || t >= over + Math.max(style.trailTime, style.wakeTime)) {
            return;
        }
        // the trail: smoke with a violet heart, and strands wound round it that spread as they age
        double newest = Math.min(t, over), oldest = Math.max(style.launch, t - style.trailTime);
        if (newest > oldest) {
            trail(t, newest, oldest, Strip.SMOKE, PLAIN, 1.15, 1);
            trail(t, newest, oldest, Strip.BRIGHT, MUTED, 0.55, 0.9);
            for (int i = 0; i < COILS; i++) {
                coil(t, newest, oldest, i);
            }
        }
        // rings left standing in its wake, spreading and breaking up one after another
        int rings = Math.min(wakeTilt.length, (int) (stage.distance * 0.97 / style.wakeSpacing));
        for (int i = 0; i < rings; i++) {
            double share = (i + 0.8) * style.wakeSpacing / stage.distance;
            if (share > 0.97) {
                break;
            }
            double k = (t - passes(share)) / style.wakeTime;
            if (k <= 0 || k >= 1) {
                continue;
            }
            Vec3 at = stage.along(share);
            Vec3 axis = tilted(stage.forward, stage.right, stage.up, 0.24, wakeTilt[i]);
            double out = 1 - Math.pow(1 - k, 2);
            double thick = wakeThick[i] + 1.5 * k;
            shapes.ring.at(at.x, at.y, at.z).facing(axis.x, axis.y, axis.z).size(stage.radius * (1.05 + 0.95 * out), stage.radius * 0.3 * (1 - 0.5 * k))
                    .crescent(0.16, thick).wobble(0.07, 8 * t + i).broken(Math.pow(k, 1.7)).draw(Strip.DARK, PLAIN, 0.95);
            if (i % 2 == 0) {
                shapes.ring.at(at.x, at.y, at.z).facing(axis.x, axis.y, axis.z).size(stage.radius * (0.9 + 0.75 * out), stage.radius * 0.12)
                        .crescent(0.3, thick + 2.4).wobble(0.12, -9 * t + i).broken(Math.pow(k, 1.2)).draw(Strip.BRIGHT, PLAIN, 0.75);
            }
        }
    }

    private void trail(double t, double newest, double oldest, Strip strip, float[] tint, double width, double alpha) {
        int points = 14;
        shapes.ribbon.start();
        for (int p = 0; p < points; p++) {
            double when = newest + (oldest - newest) * p / (points - 1.0);
            double left = clamp(1 - (t - when) / style.trailTime);   // 1 fresh, 0 gone
            Vec3 at = sphereAt(Math.max(when, style.launch));
            // it closes to a point where it left the user's hands
            double taper = Math.min(1, 0.25 + 6 * flown(when));
            shapes.ribbon.add(at.x, at.y, at.z, stage.radius * width * Math.pow(left, 0.75) * taper, alpha * Math.min(1, 1.7 * left));
        }
        shapes.ribbon.draw(strip, tint, 2.6 * t);
    }

    private void coil(double t, double newest, double oldest, int i) {
        int points = PulseShapes.RIBBON;
        Vec3 right = stage.right, up = stage.up;
        shapes.ribbon.start();
        for (int p = 0; p < points; p++) {
            double when = newest + (oldest - newest) * p / (points - 1.0);
            double left = clamp(1 - (t - when) / style.trailTime);
            Vec3 at = sphereAt(Math.max(when, style.launch));
            double angle = TURN * i / COILS + 2.1 * flown(when) * stage.distance / (stage.radius * 2) + 6 * t;
            double out = stage.radius * (0.75 + 0.5 * (1 - left)) * Math.min(1, 0.2 + 5 * flown(when));
            double cos = Math.cos(angle) * out, sin = Math.sin(angle) * out;
            shapes.ribbon.add(at.x + right.x * cos + up.x * sin, at.y + right.y * cos + up.y * sin, at.z + right.z * cos + up.z * sin,
                    stage.radius * 0.17 * Math.pow(left, 0.6), Math.min(1, 1.8 * left));
        }
        shapes.ribbon.draw(i == 1 ? Strip.BRIGHT : Strip.DARK, PLAIN, 0.3 * i);
    }

    // ----------------------------------------------------------------- 4. the burst
    private void burst(double t) {
        double since = t - style.impact;
        if (since <= 0 || stage.outcome == MoveOutcome.MISSED) {
            return;
        }
        Vec3 at = stage.burst;
        double blast = stage.blast;
        // the dark ball swelling out, see-through in the middle so the fight stays in sight
        double k = since / style.ballTime;
        if (k < 1) {
            double out = 1 - Math.pow(1 - k, 3);
            double away = shapes.camera().distanceTo(at);
            double radius = blast * (0.3 + 0.58 * out);
            double clear = smooth((away - radius) / (0.4 * radius));   // never shuts the camera in
            double fade = 1 - smooth((k - 0.25) / 0.75);
            Vec3 f = stage.forward;
            shapes.ball(at.x, at.y, at.z, f.x, f.y, f.z, radius, 0.13, t, 1, style.sphereSpin * t, 0.5 * k, PLAIN, 0.75,
                    0.95 * fade * clear, 0.16 * fade * clear);
            shapes.rim(at.x, at.y, at.z, f.x, f.y, f.z, radius, 0.13, t, 1, PLAIN, 0.8 * fade * clear);
        }
        flash(since, at, blast);
        blastRings(t, since, at, blast);
        groundWave(since, blast);
        // streaks of darkness flung out, thinning as they slow
        for (int i = 0; i < style.streaks; i++) {
            double time = 0.4 + 0.16 * streakVary[i];
            double q = since / time;
            if (q >= 1) {
                continue;
            }
            double[] d = streak[i];
            double reach = blast * (1.25 + 0.6 * streakVary[(i + 5) % style.streaks]);
            double head = reach * (1 - Math.pow(1 - q, 2.8)) + 0.2 * blast;
            double tail = Math.max(0.12 * blast, head - blast * (0.7 * Math.pow(1 - q, 1.2) + 0.25));
            double w = blast * 0.055 * (0.7 + 0.6 * streakVary[i]) * (1 - 0.5 * q);
            shapes.ribbon.start();
            for (int p = 0; p < 7; p++) {
                double s = p / 6.0;
                double r = tail + (head - tail) * s;
                shapes.ribbon.add(at.x + d[0] * r, at.y + d[1] * r, at.z + d[2] * r, w * Math.sin(Math.PI * (0.04 + 0.92 * Math.pow(s, 1.7))),
                        (1 - smooth((q - 0.55) / 0.45)) * Math.min(1, 0.25 + 1.6 * s));
            }
            shapes.ribbon.draw(i % 3 == 0 ? Strip.BRIGHT : Strip.DARK, PLAIN, 0.21 * i);
        }
    }

    /**
     * The flash: a violet glow with rays of light standing out of it, gone within a fifth of a second. It is
     * brought towards the camera so the target's body doesn't cover it.
     */
    private void flash(double since, Vec3 at, double blast) {
        double k = since / 0.22;
        Vec3 eye = shapes.camera().subtract(at);
        double away = eye.length();
        if (k >= 1 || away < 1.0E-3) {
            return;
        }
        double half = stage.target == null ? 0 : stage.target.width() * 0.5;
        eye = eye.scale(1 / away);
        Vec3 near = at.add(eye.scale(Math.min(half + style.flashPull, away * 0.35)));
        double grow = 1 - Math.pow(1 - k, 2.5);
        shapes.glow(near.x, near.y, near.z, blast * (0.75 + 0.45 * grow), PLAIN, Math.pow(1 - k, 1.2));
        // its white-hot heart, the last of it to go out
        Vec3 heart = near.add(eye.scale(0.05));
        shapes.glow(heart.x, heart.y, heart.z, blast * 0.5 * (1 - 0.6 * k), PLAIN, Math.pow(1 - k, 0.6));
        Vec3 across = eye.cross(Math.abs(eye.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 over = across.cross(eye);
        near = near.subtract(eye.scale(0.05));   // behind the glow, so they grow out of its edge
        for (int i = 0; i < RAYS; i++) {
            double angle = blastThick[0] + TURN * i / RAYS + 0.2 * Math.sin(5.1 * i);
            double length = blast * (i % 2 == 0 ? 1.15 : 0.7) * (0.8 + 0.2 * Math.sin(2.7 * i + 1)) * (0.45 + 0.55 * grow);
            double from = blast * 0.45 * k * k;   // they let go of the middle as they fade
            double cos = Math.cos(angle), sin = Math.sin(angle);
            shapes.ribbon.start();
            for (int p = 0; p < 7; p++) {
                double s = p / 6.0;
                double r = from + (length - from) * s;
                // a point at both ends: blunt inner ends would draw a disc round the middle
                double w = blast * 0.085 * Math.min(1 - s, 0.06 + 4 * s) * (1 - 0.6 * k);
                shapes.ribbon.add(near.x + (across.x * cos + over.x * sin) * r, near.y + (across.y * cos + over.y * sin) * r,
                        near.z + (across.z * cos + over.z * sin) * r, w, (1 - 0.35 * s) * (1 - k * k));
            }
            shapes.ribbon.draw(Strip.BRIGHT, PLAIN, 0.17 * i);
        }
    }

    /** The shockwaves: the burst's own outline, black then violet, and crescents running out in three planes. */
    private void blastRings(double t, double since, Vec3 at, double blast) {
        double k = since / style.ringTime;
        if (k < 1) {
            double out = 1 - Math.pow(1 - k, 3);
            shapes.ring.at(at.x, at.y, at.z).facingCamera().size(blast * (0.3 + 0.8 * out), blast * 0.15 * (1 - 0.55 * k))
                    .crescent(0.3, blastThick[0] + 1.2 * since).wobble(0.035, 7 * since).broken(Math.pow(k, 1.9)).draw(Strip.DARK, PLAIN, waning(k));
        }
        k = (since - 0.05) / (style.ringTime * 1.05);
        if (k > 0 && k < 1) {
            double out = 1 - Math.pow(1 - k, 3);
            shapes.ring.at(at.x, at.y, at.z).facingCamera().size(blast * (0.25 + 1.05 * out), blast * 0.085 * (1 - 0.5 * k))
                    .crescent(0.35, blastThick[1] - 1.4 * since).wobble(0.05, -8 * since + 1).broken(Math.pow(k, 1.6)).draw(Strip.BRIGHT, PLAIN, 0.95 * waning(k));
        }
        for (int i = 0; i < BLAST_RINGS; i++) {
            k = (since - 0.03 - 0.045 * i) / (style.ringTime * (0.95 + 0.12 * i));
            if (k <= 0 || k >= 1) {
                continue;
            }
            double out = 1 - Math.pow(1 - k, 2.6);
            Vec3 axis = tilted(stage.forward, stage.right, stage.up, 0.45 + 0.5 * i, blastTilt[i] + 0.8 * since);
            shapes.ring.at(at.x, at.y, at.z).facing(axis.x, axis.y, axis.z).size(blast * (0.35 + (0.85 + 0.12 * i) * out), blast * (0.14 - 0.015 * i) * (1 - 0.5 * k))
                    .crescent(0.06, blastThick[2 + i] + (i % 2 == 0 ? 2.5 : -2.5) * since).wobble(0.07, 9 * since + i).broken(Math.pow(k, 1.5))
                    .draw(Strip.DARK, PLAIN, waning(k));
        }
    }

    /** The wave the burst sends out over the ground: black in front, violet behind it. */
    private void groundWave(double since, double blast) {
        double k = since / style.groundTime;
        if (k >= 1 || style.groundReach <= 0) {
            return;
        }
        double out = 1 - Math.pow(1 - k, 2.2);
        double radius = 0.3 + blast * style.groundReach * out;
        double x = stage.burst.x, z = stage.burst.z, y = burstGround.height(0, 0);
        shapes.ring.at(x, y, z).onGround(burstGround).size(radius, blast * 0.13 * (1 - 0.6 * k)).crescent(0.55, blastThick[1])
                .wobble(0.025, 6 * since).broken(Math.pow(k, 1.9)).draw(Strip.DARK, PLAIN, waning(k));
        if (k > 0.06) {
            shapes.ring.at(x, y, z).onGround(burstGround).size(radius * 0.84, blast * 0.08 * (1 - 0.5 * k)).crescent(0.5, blastThick[2])
                    .wobble(0.035, -7 * since + 2).broken(Math.pow(k, 1.5)).draw(Strip.BRIGHT, PLAIN, 0.9 * waning(k));
        }
        // the ground it burst over stays dark a moment
        double shade = smooth(since / 0.08) * (1 - smooth((since - 0.35) / 0.75));
        shapes.pool(x, y + 0.02, z, blast * (0.8 + 0.35 * out), SHADOW, 0.8 * shade * burstGround.open(0, 0));
    }

    // ----------------------------------------------------------------- 5. fading
    /** The last strands: they curl up off the target like smoke and go out one after another. */
    private void fading(double t) {
        if (stage.outcome == MoveOutcome.MISSED) {
            return;
        }
        double blast = stage.blast;
        Vec3 at = stage.burst;
        double bottom = Math.max(burstGround.height(0, 0) + 0.15, at.y - blast * 0.4);
        for (int i = 0; i < style.wisps; i++) {
            double vary = wispVary[i];
            double k = (t - style.impact - 0.14 - 0.42 * i / Math.max(1, style.wisps)) / (style.wispTime * (0.85 + 0.3 * vary));
            if (k <= 0 || k >= 1) {
                continue;
            }
            // the stretch of its path it covers now: the head slows as it climbs, the tail catches up
            double head = 1 - Math.pow(1 - k, 1.8), tail = 0.75 * k * k;
            double out = blast * (0.38 + 0.3 * vary);
            double fade = smooth(k / 0.15) * (1 - smooth((k - 0.5) / 0.5));
            shapes.ribbon.start();
            for (int p = 0; p < 14; p++) {
                double s = p / 13.0;
                double h = tail + (head - tail) * s;
                double a = wispTurn[i] + 2.2 * h + 0.5 * Math.sin(5 * h + 4 * vary);
                double r = out * (1 - 0.3 * h + 0.16 * Math.sin(7 * h + 5 * vary + 2 * t));
                shapes.ribbon.add(at.x + Math.cos(a) * r, bottom + blast * (1.0 + 0.35 * vary) * h, at.z + Math.sin(a) * r,
                        blast * 0.062 * (1 - 0.45 * k) * Math.sin(Math.PI * (0.04 + 0.92 * s)), 0.95 * fade);
            }
            shapes.ribbon.draw(i % 2 == 1 ? Strip.BRIGHT : Strip.DARK, i % 2 == 1 ? MUTED : PLAIN, -0.8 * t + 0.3 * i);
        }
    }

    // ================================================================= maths
    /** {@code axis} leaned over by {@code tilt} radians, towards the direction {@code turn} round it. */
    private static Vec3 tilted(Vec3 axis, Vec3 right, Vec3 up, double tilt, double turn) {
        double cos = Math.cos(tilt), sin = Math.sin(tilt);
        double rx = Math.cos(turn) * sin, ry = Math.sin(turn) * sin;
        return new Vec3(axis.x * cos + right.x * rx + up.x * ry, axis.y * cos + right.y * rx + up.y * ry, axis.z * cos + right.z * rx + up.z * ry);
    }

    private static double[] spread(RandomSource random, int count, double step) {
        double[] angles = new double[count];
        double start = random.nextDouble() * TURN;
        for (int i = 0; i < count; i++) {
            angles[i] = start + step * i + 0.5 * (random.nextDouble() - 0.5);
        }
        return angles;
    }

    private static double[] vary(RandomSource random, int count) {
        double[] values = new double[count];
        for (int i = 0; i < count; i++) {
            values[i] = random.nextDouble();
        }
        return values;
    }

    private static void fill(double[] to, double[] from) {
        System.arraycopy(from, 0, to, 0, to.length);
    }

    private static double clamp(double x) {
        return PulseShapes.clamp(x);
    }

    private static double fraction(double x) {
        return x - Math.floor(x);
    }

    static double smooth(double x) {
        x = PulseShapes.clamp(x);
        return x * x * (3 - 2 * x);
    }

    /** How strong a shockwave still is at this point (0..1) of its life: it holds at first, then gives way gently. */
    private static double waning(double k) {
        return 1 - k * k * k;
    }

    /** 0 at both ends of 0..1, 1 in the middle. */
    private static double bump(double x) {
        return x <= 0 || x >= 1 ? 0 : Math.sin(Math.PI * x);
    }
}
