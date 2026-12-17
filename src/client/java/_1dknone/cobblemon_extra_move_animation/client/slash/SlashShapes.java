package _1dknone.cobblemon_extra_move_animation.client.slash;

import _1dknone.cobblemon_extra_move_animation.client.render.VertexGrid;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;

/**
 * The building blocks of a slash, drawn straight into world space: bands along a blade (its facets, the energy
 * round it and behind it), needles, splinters, motes, mist and light.
 *
 * <p>Call {@link #begin} with the buffer to draw into, then draw any number of shapes. Everything glows by
 * itself (see {@link VertexGrid#drawGlowing}). {@link #light} and {@link #star} are for the "eyes" render type
 * alone, which adds colours to the picture whatever their alpha says and leaves out whatever faces away from the
 * camera. Added green turns cyan on a blue sky, so the wide glows are {@link #mist} instead, laid over the picture.
 */
final class SlashShapes {
    /** Points along a blade. */
    static final int POINTS = 26;
    /** Blocks of blade one repeat of the texture covers, so its pixels are about Minecraft's own size. */
    private static final double TEXTURE_BLOCKS = 3.2;
    /**
     * The narrowest half width worth drawing, per block of distance: about a pixel and a half across on a
     * 720-line screen. Anything thinner breaks up into dots.
     */
    private static final double HAIRLINE = 0.0015;

    private static final double SHEET_HEIGHT = 192;
    /** A round glow: steps round it, and rings from its middle to its rim. */
    private static final int STEPS = 16;
    private static final int RINGS = 4;

    /** The strips of the effect's texture, each as wide as the sheet so it tiles along U (docs/tools/xscissor_textures.py). */
    enum Strip {
        HOT(0, 16), LIME(16, 32), COLD(32, 48), SHEATH(48, 64), TRAIL(64, 96), GLASS(96, 112), NEEDLE(112, 128), STAR(128, 192);

        private final double top;
        private final double bottom;

        Strip(int from, int to) {
            // a hair inside the strip, so no pixel of the next one shows at the edge
            top = (from + 0.02) / SHEET_HEIGHT;
            bottom = (to - 0.02) / SHEET_HEIGHT;
        }

        /** The texture coordinate this share of the strip down. */
        double at(double share) {
            return top + (bottom - top) * share;
        }
    }

    /** One blade's middle line this frame, from its tail to its tip: the points, and the way across it to its back. */
    static final class Spine {
        /** -1 = where the blade starts, 0 = the crossing, 1 = where it ends. */
        final double[] at = new double[POINTS];
        final double[] x = new double[POINTS];
        final double[] y = new double[POINTS];
        final double[] z = new double[POINTS];
        final double[] backX = new double[POINTS];
        final double[] backY = new double[POINTS];
        final double[] backZ = new double[POINTS];
        /** Blocks from the crossing. */
        final double[] along = new double[POINTS];
        /** The way the cross faces. */
        double outX;
        double outY;
        double outZ;
        /** Whether the blade is there at all yet. */
        boolean drawn;
    }

    private final VertexGrid bandGrid = new VertexGrid(POINTS, 2);
    private final VertexGrid disc = new VertexGrid(RINGS + 1, STEPS + 1);
    private final VertexGrid pieceGrid = new VertexGrid(3, 3);
    private final VertexGrid quad = new VertexGrid(2, 2);
    final Band band = new Band();
    final Splinter splinter = new Splinter();
    private final float[] colour = new float[3];

    private VertexConsumer buffer;
    private PoseStack.Pose pose;
    private Vec3 camera = Vec3.ZERO;

    void begin(VertexConsumer buffer, PoseStack.Pose pose, Vec3 camera) {
        this.buffer = buffer;
        this.pose = pose;
        this.camera = camera;
    }

    Vec3 camera() {
        return camera;
    }

    /** {@link #HAIRLINE} at a point: the least half width to draw there. */
    double hairline(double x, double y, double z) {
        double ex = camera.x - x, ey = camera.y - y, ez = camera.z - z;
        return HAIRLINE * Math.sqrt(ex * ex + ey * ey + ez * ez);
    }

    // ================================================================= bands along a blade
    /**
     * A band that runs along a blade: {@link #start} it, set it up at each of the blade's points with
     * {@link #set}, then {@link #draw} it.
     */
    final class Band {
        private Spine spine;
        private float[] tint;
        private double vFrom;
        private double vTo;
        private double slide;
        private double closer;

        /** Wears the strip from {@code from} to {@code to} of its height (0 = its top, 1 = its bottom). */
        Band start(Spine spine, Strip strip, double from, double to, float[] tint) {
            this.spine = spine;
            this.tint = tint;
            vFrom = strip.at(from);
            vTo = strip.at(to);
            slide = 0;
            closer = 0;
            return this;
        }

        /** Slides the texture along the blade (in repeats of it). */
        Band slide(double repeats) {
            slide = repeats;
            return this;
        }

        /**
         * Brings the band this share of the way to the camera, which doesn't move it on the screen: for layers
         * that lie in the same place, so that one is always the nearer one.
         */
        Band closer(double share) {
            closer = share;
            return this;
        }

        /**
         * @param from,to           blocks across the blade, from its middle line towards its back, to the band's two edges
         * @param liftFrom,liftTo   blocks the edges stand out from the plane of the cross
         */
        void set(int point, double from, double to, double liftFrom, double liftTo, double alpha) {
            set(point, from, to, liftFrom, liftTo, alpha, alpha);
        }

        /** ... with an alpha for either edge. */
        void set(int point, double from, double to, double liftFrom, double liftTo, double alphaFrom, double alphaTo) {
            double u = spine.along[point] / TEXTURE_BLOCKS + slide;
            edge(point, 0, from, liftFrom, alphaFrom, u, vFrom);
            edge(point, 1, to, liftTo, alphaTo, u, vTo);
        }

        private void edge(int point, int row, double across, double lift, double alpha, double u, double v) {
            Spine s = spine;
            double px = s.x[point] + s.backX[point] * across + s.outX * lift;
            double py = s.y[point] + s.backY[point] * across + s.outY * lift;
            double pz = s.z[point] + s.backZ[point] * across + s.outZ * lift;
            bandGrid.put(point, row, px + (camera.x - px) * closer, py + (camera.y - py) * closer, pz + (camera.z - pz) * closer,
                    tint, alpha, u, v);
        }

        void draw() {
            bandGrid.drawGlowing(buffer, pose, camera);
        }
    }

    // ================================================================= splinters
    /**
     * One piece of a broken blade: three points along it, and at each its cutting edge (row 0), its ridge (1) and
     * its back (2). {@link #start} it, {@link #set} all nine, then {@link #draw} it.
     */
    final class Splinter {
        private Strip strip;
        private float[] tint;

        Splinter start(Strip strip, float[] tint) {
            this.strip = strip;
            this.tint = tint;
            return this;
        }

        /** {@code along}: blocks from the crossing, so the piece keeps its part of the blade's texture. */
        void set(int point, int row, double x, double y, double z, double along) {
            pieceGrid.put(point, row, x, y, z, tint, 1, along / TEXTURE_BLOCKS, strip.at(row * 0.5));
        }

        void draw() {
            pieceGrid.drawGlowing(buffer, pose, camera);
        }
    }

    // ================================================================= needles and motes
    /**
     * A streak pointed at both ends, always turned to the camera: thin as a cut, never flat paper.
     *
     * @param width half its width where it is widest, near the head
     * @param alpha at the head; the tail is fainter
     */
    void needle(double tailX, double tailY, double tailZ, double headX, double headY, double headZ, double width, float[] tint, double alpha) {
        double tx = headX - tailX, ty = headY - tailY, tz = headZ - tailZ;
        double mx = headX - tx * 0.35, my = headY - ty * 0.35, mz = headZ - tz * 0.35;
        double ex = camera.x - mx, ey = camera.y - my, ez = camera.z - mz;
        double sx = ty * ez - tz * ey, sy = tz * ex - tx * ez, sz = tx * ey - ty * ex;
        double length = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (alpha <= 0.01 || length < 1.0E-6) {
            return;     // gone, or pointing straight at the camera
        }
        double hair = HAIRLINE * Math.sqrt(ex * ex + ey * ey + ez * ez);
        if (width < hair) {
            alpha *= width / hair;
            width = hair;
        }
        double k = width / length;
        double middle = Strip.NEEDLE.at(0.5);
        quad.put(0, 0, tailX, tailY, tailZ, tint, alpha * 0.35, 0, middle);
        quad.put(1, 0, mx + sx * k, my + sy * k, mz + sz * k, tint, alpha, 0.65, Strip.NEEDLE.at(0));
        quad.put(1, 1, headX, headY, headZ, tint, alpha, 1, middle);
        quad.put(0, 1, mx - sx * k, my - sy * k, mz - sz * k, tint, alpha, 0.65, Strip.NEEDLE.at(1));
        quad.drawGlowing(buffer, pose, camera);
    }

    /** A single square pixel of energy in the colour of one texel of a strip; {@code a} and {@code b} as for {@link #mist}. */
    void mote(Vec3 at, Vec3 a, Vec3 b, double half, Strip strip, double row, float[] tint) {
        double v = strip.at(row);
        square(at, a, b, Math.max(half, 1.2 * hairline(at.x, at.y, at.z)), tint, 1, 0.5, 0.5, v, v);
    }

    // ================================================================= glows
    /**
     * A round glow laid over the picture, fading to nothing at its rim and where it meets the ground.
     *
     * @param a,b    its right and its up, as whoever looks at it sees them (length 1)
     * @param ground the height it fades out at; {@link Double#NEGATIVE_INFINITY} for none
     */
    void mist(Vec3 at, Vec3 a, Vec3 b, double radius, double ground, float[] tint, double strength) {
        disc(at, a, b, radius, ground, tint, strength, false);
    }

    /** The same, added to the picture. */
    void light(Vec3 at, Vec3 a, Vec3 b, double radius, double ground, float[] tint, double strength) {
        disc(at, a, b, radius, ground, tint, strength, true);
    }

    private void disc(Vec3 at, Vec3 a, Vec3 b, double radius, double ground, float[] tint, double strength, boolean added) {
        if (strength <= 0.01 || radius <= 0.005) {
            return;
        }
        // any spot of the needle's white core
        double v = Strip.NEEDLE.at(0.5);
        for (int step = 0; step <= STEPS; step++) {
            double turn = 2 * Math.PI * step / STEPS, cos = Math.cos(turn) * radius, sin = Math.sin(turn) * radius;
            for (int ring = 0; ring <= RINGS; ring++) {
                double r = (double) ring / RINGS;
                double x = at.x + (a.x * cos + b.x * sin) * r, y = at.y + (a.y * cos + b.y * sin) * r, z = at.z + (a.z * cos + b.z * sin) * r;
                double left = Math.min(1, strength) * Math.pow(1 - r, 1.6) * Math.max(0, Math.min(1, (y - ground) / (0.4 * radius)));
                disc.put(ring, step, x, y, z, added ? dim(tint, left) : tint, left, 0.5, v);
            }
        }
        disc.drawGlowing(buffer, pose, camera);
    }

    /** A glint added to the picture: its four long points lie along {@code a} and {@code b} (as for {@link #mist}). */
    void star(Vec3 at, Vec3 a, Vec3 b, double radius, float[] tint, double strength) {
        if (strength <= 0.01 || radius <= 0.005) {
            return;
        }
        square(at, a, b, radius, dim(tint, strength), 1, 0, 1, Strip.STAR.at(1), Strip.STAR.at(0));
    }

    /** Light is added to the picture as it is, so it is faded by darkening it. */
    private float[] dim(float[] tint, double strength) {
        float k = (float) Math.max(0, Math.min(1, strength));
        colour[0] = tint[0] * k;
        colour[1] = tint[1] * k;
        colour[2] = tint[2] * k;
        return colour;
    }

    /** A flat square; seen from the side {@code a} points right and {@code b} points up on, its corners run counter-clockwise. */
    private void square(Vec3 at, Vec3 a, Vec3 b, double half, float[] tint, double alpha, double uFrom, double uTo, double vFrom, double vTo) {
        double ax = a.x * half, ay = a.y * half, az = a.z * half;
        double bx = b.x * half, by = b.y * half, bz = b.z * half;
        quad.put(0, 0, at.x - ax - bx, at.y - ay - by, at.z - az - bz, tint, alpha, uFrom, vFrom);
        quad.put(1, 0, at.x + ax - bx, at.y + ay - by, at.z + az - bz, tint, alpha, uTo, vFrom);
        quad.put(1, 1, at.x + ax + bx, at.y + ay + by, at.z + az + bz, tint, alpha, uTo, vTo);
        quad.put(0, 1, at.x - ax + bx, at.y - ay + by, at.z - az + bz, tint, alpha, uFrom, vTo);
        quad.drawGlowing(buffer, pose, camera);
    }
}
