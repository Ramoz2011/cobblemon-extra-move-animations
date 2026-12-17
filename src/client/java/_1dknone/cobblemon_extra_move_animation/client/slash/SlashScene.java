package _1dknone.cobblemon_extra_move_animation.client.slash;

import _1dknone.cobblemon_extra_move_animation.battle.MoveOutcome;
import _1dknone.cobblemon_extra_move_animation.client.render.Body;
import _1dknone.cobblemon_extra_move_animation.client.slash.SlashShapes.Band;
import _1dknone.cobblemon_extra_move_animation.client.slash.SlashShapes.Spine;
import _1dknone.cobblemon_extra_move_animation.client.slash.SlashShapes.Splinter;
import _1dknone.cobblemon_extra_move_animation.client.slash.SlashShapes.Strip;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * What one move's slashes look like at any moment: give it a {@link SlashStage}, a time and a camera, and it draws
 * <ol>
 *   <li>the preparation: a glow and motes of bug energy round the user, a glint at either side of it, and
 *       streaks along the way as it rushes in;</li>
 *   <li>the cuts: each blade shoots across the target behind a needle-sharp tip, dragging torn energy after it, and
 *       leaves a thin line hanging there; the next crosses it through the very same point;</li>
 *   <li>the burst: a flash, both blades swelling at once, strokes and sparks flung out along the cross;</li>
 *   <li>the cross cooling from white-hot to emerald between lime edges;</li>
 *   <li>the end: the blades crack into pieces that drift apart and shrink away.</li>
 * </ol>
 * A blade is a solid wedge: a nearly straight cutting edge, a curved back, and a ridge between them, so two of
 * them look like a pair of scissors and really cut into each other at the crossing. The see-through layers hang
 * behind it at different depths and shift against it as the camera moves.
 *
 * <p>Everything follows from the time, the stage, the seed and the camera; the one thing it remembers is which
 * side of the target a player watched the first cut from.
 */
final class SlashScene {
    /** Across a blade, in half widths: from its ridge to the cutting edge and to the back, and how far the ridge stands out. */
    private static final double EDGE = 0.5;
    private static final double BACK = 1.4;
    private static final double RIDGE = 0.5;

    private static final float[] PLAIN = {1F, 1F, 1F};
    /** Glows: lime round the blades and in the burst, emerald round the user. */
    private static final float[] LIME = {0.45F, 0.95F, 0.2F};
    private static final float[] EMERALD = {0.16F, 0.8F, 0.3F};
    /** For the copies behind a blade and the energy it drags along: deeper the further back it is. */
    private static final float[][] DEPTHS = {{0.9F, 1F, 0.8F}, {0.55F, 0.9F, 0.62F}, {0.35F, 0.75F, 0.5F}, {0.25F, 0.6F, 0.42F}, {0.2F, 0.5F, 0.35F}};

    /** A thin cut beside a blade, {@code off} of its half widths away from it, running {@code from}..{@code to} of its way. */
    private record Needle(double off, double from, double to, double width, double lag) {
    }

    /** A stroke flung out along one arm of the cross by the burst: distances are shares of the arm. */
    private record Stroke(int blade, int end, double turn, double off, double from, double to, double width, double delay, double life) {
    }

    /** A spark flung out by the burst: {@code angle} round the cross, {@code out} towards the viewer. */
    private record Spark(double angle, double out, double from, double to, double width, double drop, double life) {
    }

    /** A mote drawn to the user's body while it gets ready. */
    private record Mote(double angle, double height, double start, double life, double reach, double size, int shade) {
    }

    /** A streak along the way the user rushes. */
    private record Line(double height, double side, double lag, double length, double width) {
    }

    /** A piece of a broken blade, {@code from}..{@code to} of its way, cut off at a slant at either end. */
    private record Piece(double from, double to, double slantFrom, double slantTo, double outwards, double sideways, double forwards,
                         double rise, double turn, double tilt, double delay, double life) {
    }

    private final SlashStyle style;
    private final SlashShapes shapes = new SlashShapes();
    private final Spine[] spines;
    private final Needle[][] needles;
    private final Stroke[] strokes;
    private final Spark[] sparks;
    private final Mote[] motes;
    private final Line[] lines;
    private final Piece[][] pieces;
    private final double cos;
    private final double sin;
    private SlashStage stage;

    // ---- this frame
    private double t;
    /** The cross as this camera sees it: the crossing, the user's right and up along its plane, and the way it faces. */
    private Vec3 centre = Vec3.ZERO;
    private Vec3 right = Vec3.ZERO;
    private Vec3 up = Vec3.ZERO;
    private Vec3 out = Vec3.ZERO;
    /** Right on this player's screen along the plane of the cross: the user's right, or the other way seen from the far side. */
    private Vec3 seen = Vec3.ZERO;
    /** Right and up of anything round the user that is turned to the camera. */
    private Vec3 faceRight = Vec3.ZERO;
    private Vec3 faceUp = Vec3.ZERO;
    /** -1 if the cross faces back to the user, 1 if this player watches from the far side; 0 until the first cut. */
    private int side;
    /** A point in the plane of the cross: right, up, out. */
    private double px;
    private double py;
    private double pz;

    SlashScene(SlashStyle style, int seed) {
        this.style = style;
        cos = Math.cos(Math.toRadians(style.angle));
        sin = Math.sin(Math.toRadians(style.angle));
        RandomSource random = RandomSource.create(seed);
        int blades = style.cuts.length;
        spines = new Spine[blades];
        needles = new Needle[blades][style.needles];
        pieces = new Piece[blades][style.pieces];
        for (int blade = 0; blade < blades; blade++) {
            spines[blade] = new Spine();
            for (int i = 0; i < style.needles; i++) {
                // two on the cutting side for every three on the back, each in its own lane
                double lane = 1.5 + 1.0 * (i / 2) + 0.5 * random.nextDouble();
                double from = -0.95 + 0.75 * random.nextDouble();
                needles[blade][i] = new Needle(i % 2 == 0 ? lane : -0.8 * lane, from, Math.min(0.97, from + 0.7 + 0.6 * random.nextDouble()),
                        0.016 + 0.014 * random.nextDouble(), 0.02 * random.nextDouble());
            }
            double at = -1;
            double slant = 0;
            for (int i = 0; i < style.pieces; i++) {
                double even = 2.0 / style.pieces;
                double next = i == style.pieces - 1 ? 1 : -1 + even * (i + 1 + 0.5 * (random.nextDouble() - 0.5));
                double cut = i == style.pieces - 1 ? 0 : (random.nextBoolean() ? 1 : -1) * (0.5 + 0.9 * random.nextDouble());
                double middle = (at + next) * 0.5;
                pieces[blade][i] = new Piece(at, next, slant, cut, 0.3 + 0.7 * random.nextDouble(), random.nextDouble() * 2 - 1,
                        random.nextDouble() * 1.4 - 0.4, 0.2 + 0.6 * random.nextDouble(), (random.nextDouble() * 2 - 1) * 2.6,
                        (random.nextDouble() * 2 - 1) * 2.2, 0.09 * Math.abs(middle) + 0.05 * random.nextDouble(), 0.75 + 0.5 * random.nextDouble());
                at = next;
                slant = cut;
            }
        }
        strokes = new Stroke[blades * 2 * style.strokes];
        for (int i = 0; i < strokes.length; i++) {
            double lean = (i / (blades * 2) % 2 == 0 ? 1 : -1) * (0.03 + 0.2 * random.nextDouble());
            strokes[i] = new Stroke(i % blades, i / blades % 2 == 0 ? -1 : 1, lean, lean * 0.5, 0.12 + 0.4 * random.nextDouble(),
                    1.0 + 0.4 * random.nextDouble(), 0.022 + 0.02 * random.nextDouble(), 0.03 * random.nextDouble(), 0.2 + 0.12 * random.nextDouble());
        }
        sparks = new Spark[style.sparks];
        for (int i = 0; i < sparks.length; i++) {
            sparks[i] = new Spark(2 * Math.PI * (i + 0.8 * random.nextDouble()) / sparks.length, -0.1 + 0.9 * random.nextDouble(),
                    0.2 + 0.15 * random.nextDouble(), 0.75 + 0.6 * random.nextDouble(), 0.014 + 0.014 * random.nextDouble(),
                    0.1 + 0.25 * random.nextDouble(), 0.2 + 0.2 * random.nextDouble());
        }
        motes = new Mote[style.motes];
        for (int i = 0; i < motes.length; i++) {
            double life = 0.16 + 0.12 * random.nextDouble();
            motes[i] = new Mote(2 * Math.PI * (i * 0.618 + 0.1 * random.nextDouble()), 0.08 + 0.85 * random.nextDouble(),
                    Mth.lerp((i + random.nextDouble()) / motes.length, style.ready, Math.max(style.ready, style.dash - 0.6 * life)), life,
                    0.35 + 0.5 * random.nextDouble(), 0.02 + 0.02 * random.nextDouble(), random.nextInt(4));
        }
        lines = new Line[style.lines];
        for (int i = 0; i < lines.length; i++) {
            lines[i] = new Line((i + 0.2 + 0.6 * random.nextDouble()) / lines.length, (random.nextDouble() - 0.5) * 1.1, 0.02 * random.nextDouble(),
                    0.05 + 0.05 * random.nextDouble(), 0.022 + 0.022 * random.nextDouble());
        }
    }

    SlashShapes shapes() {
        return shapes;
    }

    void place(SlashStage stage) {
        this.stage = stage;
    }

    // ================================================================= what happens when
    /** When the blades break apart; never, if they cut nothing but air. */
    private double breaksAt() {
        return switch (stage.outcome) {
            case HIT -> style.breakUp;
            case BLOCKED -> style.impact + 0.05;
            case MISSED -> Double.POSITIVE_INFINITY;
        };
    }

    /**
     * Half the width of a blade at a point of its way: sharp at the tip, broadest just behind it, and thinning out
     * to a line once the cut has passed. The burst swells the whole blade at once.
     */
    private double width(int blade, double at, double now) {
        double since = now - style.passes(blade, at);
        if (since <= 0) {
            return 0;
        }
        double needle = Math.pow(Math.max(0, 1 - Math.pow(Math.abs(at), 1.7)), at < 0 ? 0.9 : 1.1);
        double tip = smooth(since / (0.4 * style.cutTime));
        double passing = 1 + 0.8 * smooth(since / 0.03) * (1 - smooth((since - 0.03) / 0.06));
        double calm = Mth.lerp(easeOut((since - 0.035) / 0.12, 2), passing, style.thin);
        return stage.width * needle * tip * burst(calm, now);
    }

    /** What the burst makes of a blade's thickness {@code calm} (both as multiples of its full one). */
    private double burst(double calm, double now) {
        if (stage.outcome == MoveOutcome.MISSED) {
            return calm * (1 - smooth((now - style.impact + 0.12) / 0.24));
        }
        double since = now - style.impact;
        if (since <= 0) {
            return calm;
        }
        if (stage.outcome == MoveOutcome.BLOCKED) {
            return Mth.lerp(easeOut(since / 0.04, 2), calm, 1);
        }
        double swollen = since < 0.035 ? Mth.lerp(since / 0.035, calm, style.swell) : Mth.lerp(easeOut((since - 0.035) / 0.16, 2), style.swell, 1);
        return swollen * (1 - 0.3 * smooth((since - 0.15) / Math.max(0.05, style.breakUp - style.impact - 0.15)));
    }

    /** How white-hot a blade is at a point (0..1): where the cut just went through, where the last blade crosses the others, in the burst. */
    private double heat(int blade, double at) {
        double passed = t - style.passes(blade, at);
        double heat = 1 - smooth((passed - 0.02) / 0.15);
        double crossed = t - style.crossing();
        if (crossed > 0) {
            // the last blade flashes along a longer stretch than the ones it cuts through
            double stretch = blade == spines.length - 1 ? 0.42 : 0.24;
            heat = Math.max(heat, Math.exp(-Mth.square(at / stretch)) * (1 - smooth((crossed - 0.05) / 0.14)));
        }
        double burst = t - style.impact;
        if (burst > 0 && stage.outcome != MoveOutcome.MISSED) {
            heat = Math.max(heat, 1 - smooth((burst - 0.08) / 0.14));
        }
        return heat;
    }

    /** How far a blade has cooled to emerald (0..1). */
    private double cold() {
        return stage.outcome == MoveOutcome.HIT ? smooth((t - style.impact - 0.16) / Math.max(0.05, style.breakUp - style.impact - 0.2)) : 0;
    }

    // ================================================================= this frame
    /** Works out what a frame needs: which way the cross faces this camera, and each blade's middle line. */
    void look(double time, Vec3 camera) {
        t = time;
        Vec3 to = camera.subtract(stage.middle);
        double away = to.length();
        Vec3 sight = away < 1.0E-3 ? stage.ahead.scale(-1) : to.scale(1 / away);
        if (side == 0 || t < style.cuts[0]) {
            side = sight.dot(stage.ahead) > 0 ? 1 : -1;
        }
        out = turned(stage.ahead.scale(side), sight, Math.toRadians(style.turn));
        Vec3 level = new Vec3(0, 1, 0).subtract(out.scale(out.y));
        up = level.lengthSqr() < 1.0E-4 ? stage.ahead : level.normalize();
        seen = up.cross(out);
        right = seen.scale(-side);
        // a target thrown back comes at a camera on the far side
        double pull = stage.pull + stage.behind * Math.max(0, sight.dot(stage.ahead));
        centre = stage.middle.add(sight.scale(Math.min(pull, 0.35 * away)));
        Vec3 me = camera.subtract(stage.user.at(0.5)).normalize();
        Vec3 high = new Vec3(0, 1, 0).subtract(me.scale(me.y));
        faceUp = high.lengthSqr() < 1.0E-4 ? stage.ahead : high.normalize();
        faceRight = faceUp.cross(me);
        for (int blade = 0; blade < spines.length; blade++) {
            spine(blade);
        }
    }

    /** {@code from}, turned towards {@code to} until there are no more than {@code most} radians between them (both length 1). */
    private static Vec3 turned(Vec3 from, Vec3 to, double most) {
        double angle = Math.acos(Mth.clamp(from.dot(to), -1, 1));
        if (angle <= most) {
            return from;
        }
        double whole = Math.sin(angle);
        return whole < 1.0E-3 ? to : from.scale(Math.sin(most) / whole).add(to.scale(Math.sin(angle - most) / whole));
    }

    /** 1 for a blade that comes from the user's left, -1 for one that comes from its right. */
    private static int hand(int blade) {
        return blade % 2 == 0 ? 1 : -1;
    }

    /** The point {@code at} of a blade's way, in the plane of the cross: every blade is exactly at its middle at 0. */
    private void path(int blade, double at) {
        double length = at < 0 ? stage.reach : stage.lower;
        double run = length * at, sag = style.bow * length * at * at;
        px = hand(blade) * (run * cos + sag * sin);
        py = sag * cos - run * sin;
        pz = -style.bulge * length * at * at;
    }

    /** The middle line of a blade, from where it started to wherever its tip is by now. */
    private void spine(int blade) {
        Spine spine = spines[blade];
        double tip = Math.min(1, 2 * (t - style.cuts[blade]) / style.cutTime - 1);
        spine.drawn = tip > -1;
        if (!spine.drawn) {
            return;
        }
        spine.outX = out.x;
        spine.outY = out.y;
        spine.outZ = out.z;
        for (int i = 0; i < SlashShapes.POINTS; i++) {
            double at = -1 + (tip + 1) * i / (SlashShapes.POINTS - 1);
            path(blade, at);
            spine.at[i] = at;
            spine.x[i] = centre.x + right.x * px + up.x * py + out.x * pz;
            spine.y[i] = centre.y + right.y * px + up.y * py + out.y * pz;
            spine.z[i] = centre.z + right.z * px + up.z * py + out.z * pz;
            spine.along[i] = at * (at < 0 ? stage.reach : stage.lower);
            // square to the blade's way, towards the side both its ends bend to
            double bx = hand(blade) * (sin - 2 * style.bow * at * cos), by = cos + 2 * style.bow * at * sin;
            double length = Math.sqrt(bx * bx + by * by);
            bx /= length;
            by /= length;
            spine.backX[i] = right.x * bx + up.x * by;
            spine.backY[i] = right.y * bx + up.y * by;
            spine.backZ[i] = right.z * bx + up.z * by;
        }
    }

    private Vec3 inCross(double x, double y, double z) {
        return new Vec3(centre.x + right.x * x + up.x * y + out.x * z, centre.y + right.y * x + up.y * y + out.y * z,
                centre.z + right.z * x + up.z * y + out.z * z);
    }

    /** A point of a blade, for particles. */
    Vec3 pointOf(int blade, double at) {
        path(blade, at);
        return inCross(px, py, pz);
    }

    Vec3 centre() {
        return centre;
    }

    // ================================================================= the solid parts
    void drawSolid() {
        drawMotes();
        if (t < breaksAt()) {
            for (int blade = 0; blade < spines.length; blade++) {
                if (spines[blade].drawn) {
                    drawBlade(blade, Strip.LIME, 0, PLAIN, (b, at) -> 1);
                }
            }
        } else {
            drawPieces();
        }
    }

    private interface Share {
        double of(int blade, double at);
    }

    /** The two facets of a blade's wedge, meeting at its ridge. */
    private void drawBlade(int blade, Strip strip, double closer, float[] tint, Share alpha) {
        Spine spine = spines[blade];
        for (int facet = 0; facet < 2; facet++) {
            Band band = shapes.band.start(spine, strip, facet * 0.5, facet * 0.5 + 0.5, tint).closer(closer);
            for (int i = 0; i < SlashShapes.POINTS; i++) {
                double w = width(blade, spine.at[i], t);
                double hair = shapes.hairline(spine.x[i], spine.y[i], spine.z[i]);
                w = w < 0.4 * hair ? 0 : Math.max(w, hair);
                double a = w == 0 ? 0 : alpha.of(blade, spine.at[i]);
                if (facet == 0) {
                    band.set(i, -EDGE * w, 0, 0, RIDGE * w, a);
                } else {
                    band.set(i, 0, BACK * w, RIDGE * w, 0, a);
                }
            }
            band.draw();
        }
    }

    private void drawPieces() {
        double since = t - breaksAt();
        float[] tint = new float[3];
        for (int blade = 0; blade < spines.length; blade++) {
            for (Piece piece : pieces[blade]) {
                double k = Mth.clamp((since - piece.delay) / (style.pieceTime * piece.life), 0, 1);
                if (k >= 1) {
                    continue;
                }
                // thinner faster than shorter: slivers, not chips
                double left = 1 - k * k, gone = easeOut(k, 2), thin = Math.pow(left, 1.4);
                // they light up as they break off, and go out green
                tint[0] = (float) (0.95 - 0.5 * k);
                tint[1] = (float) (1 - 0.15 * k);
                tint[2] = (float) (0.9 - 0.4 * k);
                double middle = (piece.from + piece.to) * 0.5;
                path(blade, middle);
                double mx = px, my = py, mz = pz;
                // outwards along its own arm, a little to the side, towards the viewer and up
                double drift = style.pieceDrift * stage.reach * gone;
                double arm = middle < 0 ? -1 : 1;
                double ax = hand(blade) * cos * arm, ay = -sin * arm;
                double dx = (ax * piece.outwards + hand(blade) * sin * 0.5 * piece.sideways) * drift;
                double dy = (ay * piece.outwards + cos * 0.5 * piece.sideways + 0.5 * piece.rise) * drift;
                double dz = piece.forwards * 0.7 * drift;
                double cosTurn = Math.cos(piece.turn * gone), sinTurn = Math.sin(piece.turn * gone);
                double cosTilt = Math.cos(piece.tilt * gone), sinTilt = Math.sin(piece.tilt * gone);
                Splinter splinter = shapes.splinter.start(Strip.LIME, tint);
                for (int point = 0; point < 3; point++) {
                    double at = Mth.lerp(point * 0.5, piece.from, piece.to);
                    double w = width(blade, at, t) * thin;
                    double slant = Mth.lerp(point * 0.5, piece.slantFrom, piece.slantTo);
                    for (int row = 0; row < 3; row++) {
                        double across = row == 0 ? -EDGE * w : row == 1 ? 0 : BACK * w;
                        double length = at < 0 ? stage.reach : stage.lower;
                        double on = Mth.clamp(at + slant * across / length, -1, 1);
                        path(blade, on);
                        double bx = hand(blade) * sin, by = cos;
                        double x = (px - mx) * left + bx * across, y = (py - my) * left + by * across;
                        double z = (pz - mz) * left + (row == 1 ? RIDGE * w : 0);
                        double tiltedY = y * cosTilt - z * sinTilt, tiltedZ = y * sinTilt + z * cosTilt;
                        Vec3 p = inCross(mx + dx + x * cosTurn - tiltedY * sinTurn, my + dy + x * sinTurn + tiltedY * cosTurn, mz + dz + tiltedZ);
                        splinter.set(point, row, p.x, p.y, p.z, on * length);
                    }
                }
                splinter.draw();
            }
        }
    }

    /** Bug energy drawn to the user's body: single bright pixels, swirling in. */
    private void drawMotes() {
        if (t < style.ready || t > style.arrive) {
            return;
        }
        Body user = stage.user;
        double scale = Mth.clamp(0.6 + 0.4 * Math.max(user.width(), user.height()), 0.8, 2);
        for (Mote mote : motes) {
            double k = (t - mote.start) / mote.life;
            if (k <= 0 || k >= 1) {
                continue;
            }
            double in = k * k;
            double radius = Mth.lerp(in, user.width() * 0.5 + mote.reach * scale, user.width() * 0.32);
            double angle = mote.angle + 1.5 * in;
            double size = mote.size * scale * Math.sin(Math.PI * Math.min(1, 0.15 + 0.85 * k));
            Vec3 at = new Vec3(user.feet().x + Math.cos(angle) * radius, user.feet().y + user.height() * mote.height + 0.15 * k * scale,
                    user.feet().z + Math.sin(angle) * radius);
            shapes.mote(at, faceRight, faceUp, size, mote.shade == 0 ? Strip.HOT : Strip.LIME,
                    mote.shade == 0 ? 0.4 : mote.shade == 1 ? 0.3 : mote.shade == 2 ? 0.16 : 0.85, PLAIN);
        }
    }

    // ================================================================= the see-through parts
    /**
     * The see-through parts come in this many layers, each to be drawn over the ones before it. In one go Minecraft
     * would sort their quads by distance, and layers this close together would come out shuffled.
     */
    int layers() {
        return 5 + style.echoes;
    }

    void drawGlass(int layer) {
        int last = layers() - 1;
        if (layer == 0) {
            drawMist();
            drawLines();
        } else if (layer == last) {
            drawBurst();
        }
        boolean whole = t < breaksAt();
        for (int blade = 0; blade < spines.length; blade++) {
            if (!spines[blade].drawn) {
                continue;
            }
            if (layer == 0) {
                drawHalo(blade);
            } else if (layer == 1) {
                drawTrail(blade);
            } else if (layer == last) {
                drawNeedles(blade);
            } else if (whole && layer == last - 1) {
                drawHeat(blade);
            } else if (whole && layer == last - 2) {
                drawSheath(blade);
            } else if (whole) {
                drawEcho(blade, last - 2 - layer);
            }
        }
    }

    /** What changes the colour of the solid blade: it glows white-hot, and in the end goes out. */
    private void drawHeat(int blade) {
        double cold = cold();
        if (cold > 0) {
            drawBlade(blade, Strip.COLD, 0.002, PLAIN, (b, at) -> cold);
        }
        // fades through lime: white half gone over dark green would be grey
        float white = (float) (t > style.impact ? 1 - smooth((t - style.impact - 0.08) / 0.1) : 1);
        float[] tint = {Mth.lerp(white, 0.62F, 1F), 1F, Mth.lerp(white, 0.3F, 1F)};
        drawBlade(blade, Strip.HOT, 0.004, tint, this::heat);
    }

    /** A see-through copy of a blade hanging behind it, a little later, further back and deeper in colour the higher its number. */
    private void drawEcho(int blade, int copy) {
        Spine spine = spines[blade];
        double burst = t - style.impact;
        double fade = burst <= 0 ? 1 : stage.outcome == MoveOutcome.HIT ? 1 - smooth((burst - 0.05) / 0.22) : 1;
        if (fade <= 0.01) {
            return;
        }
        Band band = shapes.band.start(spine, Strip.GLASS, 0, 1, DEPTHS[copy]);
        double back = -copy * style.echoGap * stage.reach;
        for (int i = 0; i < SlashShapes.POINTS; i++) {
            double w = 1.15 * width(blade, spine.at[i], t - 0.02 * copy);
            double shift = (0.5 + 0.6 * copy) * Math.min(w, stage.width);
            band.set(i, shift - EDGE * w, shift + BACK * w, back, back, w <= 0 ? 0 : fade * (0.85 - 0.22 * copy));
        }
        band.draw();
    }

    /** The energy close round a blade, ragged and dark at its rim. */
    private void drawSheath(int blade) {
        Spine spine = spines[blade];
        double wear = 1 - 0.5 * cold();
        Band band = shapes.band.start(spine, Strip.SHEATH, 0, 1, PLAIN).slide(0.6 * t);
        for (int i = 0; i < SlashShapes.POINTS; i++) {
            double w = width(blade, spine.at[i], t);
            double more = w <= 0 ? 0 : 0.75 * w + 0.22 * stage.width * Math.min(1, w / (0.2 * stage.width));
            band.set(i, -EDGE * w - more, BACK * w + more, -0.02, -0.02, w <= 0 ? 0 : wear);
        }
        band.draw();
    }

    /** A soft glow along a blade, brightest where the cut just went through and in the burst. */
    private void drawHalo(int blade) {
        Spine spine = spines[blade];
        double burst = t - style.impact;
        double glow = 0.45;
        if (stage.outcome == MoveOutcome.HIT && burst > 0) {
            glow += 0.55 * (1 - smooth(burst / 0.3)) - 0.15 * cold();
        } else if (stage.outcome == MoveOutcome.MISSED) {
            glow *= burst(1, t);
        }
        glow *= 1 - smooth((t - breaksAt()) / 0.16);
        if (glow <= 0.01) {
            return;
        }
        for (int way = -1; way <= 1; way += 2) {
            Band band = shapes.band.start(spine, Strip.NEEDLE, 0.5, 0.5, LIME);
            for (int i = 0; i < SlashShapes.POINTS; i++) {
                double at = spine.at[i];
                double since = t - style.passes(blade, at);
                double shape = 1 - at * at;
                double wide = stage.reach * 0.17 * shape * smooth(since / 0.03) + 1.5 * width(blade, at, t);
                double alpha = style.halo * Math.min(1, glow + 0.6 * (1 - smooth(since / 0.12))) * Math.min(1, 3 * shape);
                band.set(i, 0, way * wide, -0.05, -0.05 - 0.25 * wide, alpha, 0);
            }
            band.draw();
        }
    }

    /** The torn energy a blade drags along: behind the cut as it passes, and to both sides in the burst. */
    private void drawTrail(int blade) {
        Spine spine = spines[blade];
        boolean whole = t < breaksAt();
        double burst = stage.outcome == MoveOutcome.HIT ? t - style.impact : -1;
        for (int way = burst > 0 ? -1 : 1; way <= 1; way += 2) {
            Band band = shapes.band.start(spine, Strip.TRAIL, 0, 1, way > 0 ? PLAIN : DEPTHS[0]).slide(-1.5 * t + blade * 0.37);
            boolean any = false;
            for (int i = 0; i < SlashShapes.POINTS; i++) {
                double at = spine.at[i];
                double since = burst > 0 ? burst : t - style.passes(blade, at);
                double k = since / (burst > 0 ? 1.1 * style.trailTime : style.trailTime);
                double shape = Math.pow(Math.max(0, 1 - Math.abs(at)), 0.8);
                double far = style.trail * stage.reach * shape * (burst > 0 ? 0.7 : 1) * easeOut(since / 0.05, 2) * (0.75 + 0.45 * k);
                double alpha = k <= 0 || k >= 1 ? 0 : Math.pow(1 - k, 1.2);
                double near = !whole ? 0 : (way > 0 ? 0.8 * BACK : 0.8 * EDGE) * width(blade, at, t);
                any |= alpha > 0;
                // it falls back as it spreads, so it has depth of its own
                band.set(i, way * near, way * (near + far), -0.03, -0.03 - 0.45 * far, alpha);
            }
            if (any) {
                band.draw();
            }
        }
    }

    /** Thin cuts that shoot along beside a blade and are gone again. */
    private void drawNeedles(int blade) {
        for (Needle needle : needles[blade]) {
            double tip = 2 * (t - needle.lag - style.cuts[blade]) / style.cutTime - 1;
            double head = Math.min(needle.to, tip), tail = Math.max(needle.from, tip - 1.1);
            if (head - tail < 0.03) {
                continue;
            }
            Vec3 from = beside(blade, tail, needle.off), to = beside(blade, head, needle.off);
            shapes.needle(from.x, from.y, from.z, to.x, to.y, to.z, needle.width * (0.6 + 0.4 * stage.reach), PLAIN, 0.95);
        }
    }

    /** A point {@code off} half widths to the back of a blade, a hair in front of it. */
    private Vec3 beside(int blade, double at, double off) {
        path(blade, at);
        return inCross(px + hand(blade) * sin * off * stage.width, py + cos * off * stage.width, pz + 0.04);
    }

    /** Strokes flung out along the arms of the cross, and sparks every way. */
    private void drawBurst() {
        double since = t - style.impact;
        if (since <= 0 || since > 0.6 || stage.outcome == MoveOutcome.MISSED) {
            return;
        }
        double power = stage.outcome == MoveOutcome.HIT ? 1 : 0.55;
        for (Stroke stroke : strokes) {
            double k = (since - stroke.delay) / stroke.life;
            if (k <= 0 || k >= 1) {
                continue;
            }
            double length = (stroke.end < 0 ? stage.reach : stage.lower) * power;
            double turn = Math.cos(stroke.turn), lean = Math.sin(stroke.turn);
            double ax = hand(stroke.blade) * cos * stroke.end, ay = -sin * stroke.end;
            double dx = ax * turn - ay * lean, dy = ax * lean + ay * turn;
            double head = Mth.lerp(easeOut(k * 1.5, 2.5), stroke.from, stroke.to) * length;
            double tail = Mth.lerp(easeOut(k * 1.3 - 0.3, 1.5), stroke.from, stroke.to) * length;
            Vec3 from = inCross(dx * tail, dy * tail, 0.06), to = inCross(dx * head, dy * head, 0.06 - 0.1 * head);
            shapes.needle(from.x, from.y, from.z, to.x, to.y, to.z, stroke.width * (0.6 + 0.4 * stage.reach), PLAIN, 1 - k * k);
        }
        for (Spark spark : sparks) {
            double k = since / spark.life;
            if (k >= 1) {
                continue;
            }
            double dx = Math.cos(spark.angle), dy = Math.sin(spark.angle), away = stage.reach * power / Math.sqrt(1 + spark.out * spark.out);
            double head = Mth.lerp(easeOut(k * 1.2, 2), spark.from, spark.to) * away;
            double tail = Mth.lerp(easeOut(k * 1.2 - 0.25, 2), spark.from, spark.to) * away;
            double fall = spark.drop * k * k;
            Vec3 from = inCross(dx * tail, dy * tail, spark.out * tail).add(0, -fall * 0.6, 0);
            Vec3 to = inCross(dx * head, dy * head, spark.out * head).add(0, -fall, 0);
            shapes.needle(from.x, from.y, from.z, to.x, to.y, to.z, spark.width * (0.6 + 0.4 * stage.reach), PLAIN, 1 - k * k * k);
        }
    }

    /** Streaks along the way the user rushed. */
    private void drawLines() {
        if (stage.dash < 0.4 || t <= style.dash || t > style.arrive + 0.2) {
            return;
        }
        Body user = stage.user;
        for (Line line : lines) {
            double head = stage.dash * rushed(t - line.lag), tail = stage.dash * rushed(t - line.lag - line.length);
            if (head - tail < 0.1) {
                continue;
            }
            Vec3 at = user.at(0.12 + 0.78 * line.height).add(stage.right.scale(line.side * user.width()));
            Vec3 from = at.add(stage.ahead.scale(tail)), to = at.add(stage.ahead.scale(head));
            shapes.needle(from.x, from.y, from.z, to.x, to.y, to.z, line.width * (0.45 + 0.2 * user.height()), DEPTHS[0], 0.8);
        }
    }

    /** The share of its way the user has rushed at a time; its animation moves it the same way (docs/tools/xscissor_gen.py). */
    private double rushed(double time) {
        return Math.pow(Mth.clamp((time - style.dash) / (style.arrive - style.dash), 0, 1), 1.6);
    }

    // ================================================================= glows and light
    /** How bright the user glows as it gets ready (0..1), gone as soon as it rushes. */
    private double aura() {
        if (t <= style.ready || t >= style.dash + 0.06) {
            return 0;
        }
        double flicker = 1 + 0.12 * Math.sin(47 * t) + 0.08 * Math.sin(83 * t + 1);
        return style.aura * smooth((t - style.ready) / (style.dash - style.ready)) * (1 - smooth((t - style.dash) / 0.06)) * flicker;
    }

    /** The flash as the last blade crosses the others (1 = it just did, 0 = over). */
    private double crossing() {
        double k = (t - style.crossing()) / 0.13;
        return k <= 0 || k >= 1 ? 0 : 1 - k;
    }

    /** The flash of the burst (1..0). Cuts that something stopped give off half of it. */
    private double flash() {
        double k = (t - style.impact) / style.flashTime;
        return k <= 0 || k >= 1 || stage.outcome == MoveOutcome.MISSED ? 0 : (1 - k) * power();
    }

    private double power() {
        return stage.outcome == MoveOutcome.HIT ? 1 : 0.5;
    }

    private void drawMist() {
        Body user = stage.user;
        double size = Math.max(user.width(), user.height());
        shapes.mist(user.at(0.5), faceRight, faceUp, 0.68 * size + 0.4, user.ground(), EMERALD, 1.3 * aura());
        // behind the blades, so they stand out against it
        Vec3 behind = inCross(0, 0, -0.1);
        shapes.mist(behind, seen, up, 0.8 * stage.reach, stage.ground, LIME, 0.5 * crossing());
        double flash = flash();
        shapes.mist(behind, seen, up, style.flash * stage.reach * (1.15 - 0.35 * flash), stage.ground, LIME, 0.95 * Math.pow(flash, 0.8));
    }

    void drawLight() {
        drawUserLight();
        double crossing = crossing(), flash = flash();
        if (crossing <= 0 && flash <= 0) {
            return;
        }
        // just in front of the blades and in the same plane, so it lights both of them alike
        Vec3 at = inCross(0, 0, RIDGE * style.swell * stage.width + 0.04);
        // the glint's long points lie along the blades
        Vec3 down = seen.scale(cos).subtract(up.scale(sin)), rise = seen.scale(cos).add(up.scale(sin));
        if (crossing > 0) {
            shapes.star(at, down, rise, 0.7 * stage.reach * (1 - 0.35 * crossing * crossing), PLAIN, 1 - (1 - crossing) * (1 - crossing));
            shapes.light(at, seen, up, 0.36 * stage.reach, stage.ground, LIME, 0.65 * crossing);
        }
        if (flash > 0) {
            double fade = Math.pow(flash, 1.2);
            shapes.light(at, seen, up, 0.75 * stage.reach * power(), stage.ground, LIME, fade);
            shapes.star(at, down, rise, 1.35 * stage.reach * power() * (1 - 0.3 * flash), PLAIN, fade);
            if (stage.middle.y - stage.ground < 2.5 * stage.reach) {
                Vec3 ground = new Vec3(stage.middle.x, stage.ground + 0.03, stage.middle.z);
                shapes.light(ground, new Vec3(0, 0, 1), new Vec3(1, 0, 0), 1.5 * stage.reach, Double.NEGATIVE_INFINITY, EMERALD, 0.6 * fade);
            }
        }
    }

    private void drawUserLight() {
        Body user = stage.user;
        double size = Math.max(user.width(), user.height());
        shapes.light(user.at(0.5), faceRight, faceUp, 0.6 * size + 0.3, user.ground(), EMERALD, 0.5 * aura());
        // a glint at either side, in front: light catching on its blades
        for (int i = 0; i < style.glints.length; i++) {
            double k = (t - style.glints[i]) / 0.14;
            if (k <= 0 || k >= 1) {
                continue;
            }
            Vec3 glint = user.at(0.6).add(stage.right.scale((i % 2 == 0 ? -1 : 1) * (0.5 * user.width() + 0.06)))
                    .add(stage.ahead.scale(0.35 * user.width()));
            double turn = 0.5 * k, c = Math.cos(turn), s = Math.sin(turn);
            shapes.star(glint, faceRight.scale(c).add(faceUp.scale(s)), faceUp.scale(c).subtract(faceRight.scale(s)),
                    Mth.clamp(0.28 * size, 0.28, 0.8) * Math.sin(Math.PI * Math.sqrt(k)), PLAIN, 1 - k * k);
        }
    }

    // ================================================================= sums
    private static double smooth(double x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static double easeOut(double x, double power) {
        return 1 - Math.pow(1 - Mth.clamp(x, 0, 1), power);
    }
}
