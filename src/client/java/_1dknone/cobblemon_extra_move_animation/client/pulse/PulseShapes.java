package _1dknone.cobblemon_extra_move_animation.client.pulse;

import _1dknone.cobblemon_extra_move_animation.client.render.VertexGrid;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;

/**
 * The building blocks of a dark pulse, drawn straight into world space: rings, ribbons, a churning sphere and
 * flashes of light. Rings and ribbons always turn their width to the camera, so they look like thick strands of
 * energy from every side instead of flat paper, and nothing disappears when it is seen edge-on.
 *
 * <p>Call {@link #begin} with the buffer to draw into, then draw any number of shapes. Everything glows by
 * itself (see {@link VertexGrid#drawGlowing}).
 */
final class PulseShapes {
    /** Cells round a ring. */
    private static final int RING = 56;
    /** The most points a ribbon can have. */
    static final int RIBBON = 22;
    /** Cells round the sphere, and from one pole to the other. */
    private static final int BALL = 30;
    private static final int BALL_ROWS = 16;
    /** Blocks of ring or ribbon one repeat of the texture covers, so its pixels are about Minecraft's own size. */
    private static final double TEXTURE_BLOCKS = 3.2;
    /**
     * The narrowest half width worth drawing, per block of distance: about a pixel and a half across on a
     * 720-line screen. Anything thinner breaks up into dots, so it is drawn this wide and fainter instead.
     */
    private static final double HAIRLINE = 0.0015;

    /** The strips of the effect's texture, each as wide as the sheet so it tiles along U (docs/tools/darkpulse_textures.py). */
    enum Strip {
        SWIRL(0, 32), DARK(32, 48), BRIGHT(48, 64), SMOKE(64, 80), HALO(80, 96);

        private static final double SHEET_HEIGHT = 160;
        final double top;
        final double bottom;

        Strip(int from, int to) {
            // a hair inside the strip, so no pixel of the next one shows at the edge
            top = (from + 0.02) / SHEET_HEIGHT;
            bottom = (to - 0.02) / SHEET_HEIGHT;
        }

        /** The share of its width a band keeps at this strength (0..1): see {@link #solid}. */
        double slim(double strength) {
            return this == DARK ? 0.2 + 0.8 * strength : 1;
        }

        /**
         * Its opacity at this strength. Black that is half see-through looks like grey dirt, so a dark band
         * gets thinner as it fades, and turns see-through only at the very end.
         */
        double solid(double strength) {
            return this == DARK ? Math.min(1, 2.4 * strength) : strength;
        }

        /**
         * How much of the strip to leave out at either edge for a band this many {@link #HAIRLINE}s wide: one
         * only a few pixels across shows just the strip's middle, instead of whichever rows its pixels hit.
         */
        double fine(double hairlines) {
            return hairlines >= 5 ? 0 : (bottom - top) * 0.5 * (1 - 0.2 * hairlines);
        }
    }

    /** The round glow at the bottom of the sheet. */
    private static final double GLOW_TOP = (96 + 0.02) / Strip.SHEET_HEIGHT;
    private static final double GLOW_BOTTOM = (160 - 0.02) / Strip.SHEET_HEIGHT;

    private final VertexGrid ringGrid = new VertexGrid(RING + 1, 2);
    private final VertexGrid ribbonGrid = new VertexGrid(RIBBON, 2);
    private final VertexGrid ballGrid = new VertexGrid(BALL + 1, BALL_ROWS + 1);
    private final VertexGrid quad = new VertexGrid(2, 2);
    final Ring ring = new Ring();
    final Ribbon ribbon = new Ribbon();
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

    // ================================================================= rings
    /** Lifts a ring off the ground it runs over. */
    interface Ground {
        /** The height to run at, at this angle and distance from the ring's centre. */
        double height(double angle, double distance);

        /** 1 where there is ground to run over, 0 where there isn't (a cliff, a wall). */
        double open(double angle, double distance);
    }

    /**
     * A ring of energy: thick on one side and thin on the other, never quite round. Set it up with the
     * chained calls, then {@link #draw} it; {@link #at} starts a new one.
     */
    final class Ring {
        private double x, y, z;
        private double ax, ay, az, bx, by, bz;
        private double radius;
        private double width;
        private double thin;
        private double thickAt;
        private double wobble;
        private double phase;
        private double broken;
        private Ground ground;

        Ring at(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
            thin = 0.35;
            thickAt = 0;
            wobble = 0;
            phase = 0;
            broken = 0;
            ground = null;
            return this;
        }

        /** Faces the ring along a direction (it needn't have length 1). */
        Ring facing(double nx, double ny, double nz) {
            double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
            nx /= length;
            ny /= length;
            nz /= length;
            // any direction across the axis will do for the first; the second completes the plane
            double ux = Math.abs(ny) > 0.95 ? 1 : 0, uy = Math.abs(ny) > 0.95 ? 0 : 1;
            ax = uy * nz;
            ay = -ux * nz;
            az = ux * ny - uy * nx;
            double across = Math.sqrt(ax * ax + ay * ay + az * az);
            ax /= across;
            ay /= across;
            az /= across;
            bx = ny * az - nz * ay;
            by = nz * ax - nx * az;
            bz = nx * ay - ny * ax;
            return this;
        }

        /** Faces the camera: the outline of a ball, round from every side. */
        Ring facingCamera() {
            return facing(camera.x - x, camera.y - y, camera.z - z);
        }

        /** Lies flat and follows the ground. */
        Ring onGround(Ground ground) {
            ax = 1;
            ay = 0;
            az = 0;
            bx = 0;
            by = 0;
            bz = 1;
            this.ground = ground;
            return this;
        }

        /**
         * @param radius of the band's middle line
         * @param width  from the middle line to the band's edge, where it is thickest
         */
        Ring size(double radius, double width) {
            this.radius = radius;
            this.width = width;
            return this;
        }

        /** How thin the thin side is (1 = as thick as the thick side), and where round the ring the thick side is. */
        Ring crescent(double thin, double thickAt) {
            this.thin = thin;
            this.thickAt = thickAt;
            return this;
        }

        /**
         * Bends the ring out of round by this share of its radius, and out of its own plane, so it is warped from
         * every side and never a straight line when seen edge-on; the bends travel with {@code phase}.
         */
        Ring wobble(double amount, double phase) {
            this.wobble = amount;
            this.phase = phase;
            return this;
        }

        /** Breaks the ring up from its thin side: 0 = whole, 1 = gone. */
        Ring broken(double share) {
            this.broken = share;
            return this;
        }

        void draw(Strip strip, float[] tint, double alpha) {
            if (alpha <= 0.004 || radius <= 0.001 || width <= 0.0005 || broken >= 1) {
                return;
            }
            int repeats = Math.max(1, (int) Math.round(2 * Math.PI * radius / TEXTURE_BLOCKS));
            double nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
            double warp = ground != null ? 0 : 1.7 * wobble * radius;
            for (int i = 0; i <= RING; i++) {
                double angle = 2 * Math.PI * (i == RING ? 0 : i) / RING;
                double cos = Math.cos(angle), sin = Math.sin(angle);
                double bend = 1 + wobble * (0.5 * Math.sin(3 * angle + phase) + 0.3 * Math.sin(5 * angle - 1.7 * phase + 1)
                        + 0.12 * Math.sin(8 * angle + 2.3 * phase + 2));
                double r = radius * bend;
                double lift = warp * (0.7 * Math.sin(2 * angle + 0.6 * phase + 1) + 0.3 * Math.sin(3 * angle - phase));
                double rx = ax * cos + bx * sin, ry = ay * cos + by * sin, rz = az * cos + bz * sin;
                double px = x + rx * r + nx * lift, py = y + ry * r + ny * lift, pz = z + rz * r + nz * lift;
                // which way the band runs here, and from there its width, square to it and to the line of sight
                double tx = bx * cos - ax * sin, ty = by * cos - ay * sin, tz = bz * cos - az * sin;
                double full = Math.pow(0.5 + 0.5 * Math.cos(angle - thickAt), 1.4);
                double share = thin + (1 - thin) * full;
                double w = width * share * (1 + 1.6 * wobble * Math.sin(4 * angle - 2.1 * phase));
                double a = alpha;
                if (broken > 0) {
                    // its thin side goes first, raggedly
                    double holds = 0.75 * full + 0.25 * (0.5 + 0.5 * Math.sin(7 * angle + 3 * thickAt));
                    double left = clamp((holds - broken * 1.25 + 0.25) / 0.25);
                    a *= left;
                    w *= 0.35 + 0.65 * left;
                }
                if (ground != null) {
                    a *= ground.open(angle, r);
                    py = ground.height(angle, r);
                }
                double ex = camera.x - px, ey = camera.y - py, ez = camera.z - pz;
                double hair = HAIRLINE * Math.sqrt(ex * ex + ey * ey + ez * ez);
                w *= strip.slim(a);
                a = strip.solid(a);
                if (w < hair) {
                    a *= w / hair;
                    w = hair;
                }
                double fine = strip.fine(w / hair);
                double sx = ty * ez - tz * ey, sy = tz * ex - tx * ez, sz = tx * ey - ty * ex;
                double length = Math.sqrt(sx * sx + sy * sy + sz * sz);
                if (length < 1.0E-6) {
                    sx = rx;
                    sy = ry;
                    sz = rz;
                    length = 1;
                }
                double k = w / length;
                sx *= k;
                sy *= k;
                sz *= k;
                if (ground != null) {
                    py += Math.abs(sy);   // the whole band stays above the ground
                }
                double u = repeats * i / (double) RING;
                ringGrid.put(i, 0, px - sx, py - sy, pz - sz, tint, a, u, strip.top + fine);
                ringGrid.put(i, 1, px + sx, py + sy, pz + sz, tint, a, u, strip.bottom - fine);
            }
            ringGrid.drawGlowing(buffer, pose, camera);
        }

        /**
         * Draws a glow round the ring's inside edge instead of a band: {@code width} blocks from full strength
         * to nothing, outwards. For the light round the sphere, so it only makes sense facing the camera.
         */
        void drawHalo(float[] tint, double alpha) {
            if (alpha <= 0.004 || radius <= 0.001) {
                return;
            }
            int repeats = Math.max(1, (int) Math.round(2 * Math.PI * radius / TEXTURE_BLOCKS));
            for (int i = 0; i <= RING; i++) {
                double angle = 2 * Math.PI * (i == RING ? 0 : i) / RING;
                double cos = Math.cos(angle), sin = Math.sin(angle);
                double rx = ax * cos + bx * sin, ry = ay * cos + by * sin, rz = az * cos + bz * sin;
                // the far edge flickers like a flame
                double lick = 1 + wobble * (0.5 * Math.sin(5 * angle + phase) + 0.3 * Math.sin(9 * angle - 1.6 * phase)
                        + 0.35 * Math.sin(14 * angle + 2.7 * phase));
                double out = radius + width * lick;
                double u = repeats * i / (double) RING + 0.1 * phase;
                ringGrid.put(i, 0, x + rx * radius, y + ry * radius, z + rz * radius, tint, alpha, u, Strip.HALO.top);
                ringGrid.put(i, 1, x + rx * out, y + ry * out, z + rz * out, tint, alpha, u, Strip.HALO.bottom);
            }
            ringGrid.drawGlowing(buffer, pose, camera);
        }
    }

    // ================================================================= ribbons
    /** A strand of energy along a path: {@link #start} it, {@link #add} its points in order, {@link #draw} it. */
    final class Ribbon {
        private final double[] x = new double[RIBBON];
        private final double[] y = new double[RIBBON];
        private final double[] z = new double[RIBBON];
        private final double[] width = new double[RIBBON];
        private final double[] alpha = new double[RIBBON];
        private int count;

        Ribbon start() {
            count = 0;
            return this;
        }

        /** The next point of the path, with the ribbon's half width and opacity there. */
        void add(double px, double py, double pz, double halfWidth, double opacity) {
            if (count < RIBBON) {
                x[count] = px;
                y[count] = py;
                z[count] = pz;
                width[count] = halfWidth;
                alpha[count] = opacity;
                count++;
            }
        }

        /** {@code scroll} slides the texture along the ribbon (in repeats of it). */
        void draw(Strip strip, float[] tint, double scroll) {
            if (count < 2) {
                return;
            }
            double along = 0;
            double lastX = 0, lastY = 1, lastZ = 0;
            for (int i = 0; i < RIBBON; i++) {
                int p = Math.min(i, count - 1);
                int before = Math.max(p - 1, 0), after = Math.min(p + 1, count - 1);
                double tx = x[after] - x[before], ty = y[after] - y[before], tz = z[after] - z[before];
                double ex = camera.x - x[p], ey = camera.y - y[p], ez = camera.z - z[p];
                double sx = ty * ez - tz * ey, sy = tz * ex - tx * ez, sz = tx * ey - ty * ex;
                double length = Math.sqrt(sx * sx + sy * sy + sz * sz);
                if (length < 1.0E-7) {
                    sx = lastX;   // it points straight at the camera here: keep the width's direction
                    sy = lastY;
                    sz = lastZ;
                } else {
                    sx /= length;
                    sy /= length;
                    sz /= length;
                    lastX = sx;
                    lastY = sy;
                    lastZ = sz;
                }
                if (i > 0 && i < count) {
                    double dx = x[p] - x[p - 1], dy = y[p] - y[p - 1], dz = z[p] - z[p - 1];
                    along += Math.sqrt(dx * dx + dy * dy + dz * dz);
                }
                double w = width[p] * strip.slim(alpha[p]);
                double a = i < count ? strip.solid(alpha[p]) : 0;   // the points left over draw nothing
                double hair = HAIRLINE * Math.sqrt(ex * ex + ey * ey + ez * ez);
                if (w < hair) {
                    a *= w / hair;
                    w = hair;
                }
                double fine = strip.fine(w / hair);
                double u = along / TEXTURE_BLOCKS + scroll;
                ribbonGrid.put(i, 0, x[p] - sx * w, y[p] - sy * w, z[p] - sz * w, tint, a, u, strip.top + fine);
                ribbonGrid.put(i, 1, x[p] + sx * w, y[p] + sy * w, z[p] + sz * w, tint, a, u, strip.bottom - fine);
            }
            ribbonGrid.drawGlowing(buffer, pose, camera);
        }
    }

    // ================================================================= the sphere
    /**
     * A ball of churning energy.
     *
     * @param fx,fy,fz  the way it travels (length 1): its swirls wind round this axis
     * @param unrest    how far its surface heaves in and out, as a share of the radius
     * @param stretch   drawn out along the axis by this much, mostly behind it (1 = round)
     * @param spin      turns of the swirl round the axis
     * @param twist     turns by which the swirl's waist is wound ahead of its poles
     * @param heart     how bright the middle of the ball is as it faces the camera (1 = as bright as its rim)
     * @param alphaRim  opacity at the ball's outline ...
     * @param alphaHeart ... and in the middle (both 1 for a solid ball)
     */
    void ball(double x, double y, double z, double fx, double fy, double fz, double radius, double unrest, double time,
              double stretch, double spin, double twist, float[] tint, double heart, double alphaRim, double alphaHeart) {
        ball(Strip.SWIRL, x, y, z, fx, fy, fz, radius, unrest, time, stretch, spin, twist, tint, heart, alphaRim, alphaHeart);
    }

    /** The violet light along the sphere's outline: the same ball a hair larger, clear in the middle. */
    void rim(double x, double y, double z, double fx, double fy, double fz, double radius, double unrest, double time,
             double stretch, float[] tint, double alpha) {
        ball(null, x, y, z, fx, fy, fz, radius * 1.03, unrest, time, stretch, 0, 0, tint, 1, alpha, 0);
    }

    /** {@code skin} null paints it one plain violet. */
    private void ball(Strip skin, double x, double y, double z, double fx, double fy, double fz, double radius, double unrest, double time,
                      double stretch, double spin, double twist, float[] tint, double heart, double alphaRim, double alphaHeart) {
        if (radius <= 0.002 || alphaRim <= 0.004) {
            return;
        }
        // two directions across the axis
        double ax, ay, az;
        if (Math.abs(fy) > 0.95) {
            ax = 1;
            ay = 0;
            az = 0;
        } else {
            double flat = Math.sqrt(fx * fx + fz * fz);
            ax = fz / flat;
            ay = 0;
            az = -fx / flat;
        }
        double bx = fy * az - fz * ay, by = fz * ax - fx * az, bz = fx * ay - fy * ax;
        for (int row = 0; row <= BALL_ROWS; row++) {
            double polar = Math.PI * row / BALL_ROWS;
            double ring = Math.sin(polar), along = -Math.cos(polar);   // row 0 is the pole behind
            double drawn = along < 0 ? 1 + (stretch - 1) * 1.7 : 1 + (stretch - 1) * 0.3;
            for (int col = 0; col <= BALL; col++) {
                double angle = 2 * Math.PI * (col == BALL ? 0 : col) / BALL;
                double cos = Math.cos(angle) * ring, sin = Math.sin(angle) * ring;
                double nx = ax * cos + bx * sin + fx * along;
                double ny = ay * cos + by * sin + fy * along;
                double nz = az * cos + bz * sin + fz * along;
                double heave = 1 + unrest * ring * (0.55 * Math.sin(3 * angle + 4 * polar + 9 * time)
                        + 0.4 * Math.sin(5 * angle - 5 * polar - 13 * time) + 0.3 * Math.sin(2 * angle + 9 * polar + 17 * time));
                double r = radius * heave;
                double grow = (drawn - 1) * along * r;
                double px = x + nx * r + fx * grow, py = y + ny * r + fy * grow, pz = z + nz * r + fz * grow;
                double ex = camera.x - px, ey = camera.y - py, ez = camera.z - pz;
                double far = Math.sqrt(ex * ex + ey * ey + ez * ez);
                double facing = far < 1.0E-6 ? 1 : Math.abs(nx * ex + ny * ey + nz * ez) / far;
                double rim = 1 - facing;
                double bright = heart + (1 - heart) * Math.pow(rim, 1.3);
                colour[0] = (float) (tint[0] * bright);
                colour[1] = (float) (tint[1] * bright);
                colour[2] = (float) (tint[2] * bright);
                double v = skin == null ? (80 + 2.5) / Strip.SHEET_HEIGHT : skin.top + (skin.bottom - skin.top) * row / BALL_ROWS;
                double share = Math.pow(rim, 2.6);
                ballGrid.put(col, row, px, py, pz, colour, alphaHeart + (alphaRim - alphaHeart) * share,
                        col / (double) BALL + spin + twist * ring, v);
            }
        }
        ballGrid.drawGlowing(buffer, pose, camera);
    }

    // ================================================================= light
    /** A round glow facing the camera, {@code size} blocks from its middle to its edge. */
    void glow(double x, double y, double z, double size, float[] tint, double alpha) {
        if (alpha <= 0.004 || size <= 0.001) {
            return;
        }
        double ex = camera.x - x, ey = camera.y - y, ez = camera.z - z;
        double far = Math.sqrt(ex * ex + ey * ey + ez * ez);
        if (far < 1.0E-4) {
            return;
        }
        ex /= far;
        ey /= far;
        ez /= far;
        double ux = Math.abs(ey) > 0.99 ? 1 : 0, uy = Math.abs(ey) > 0.99 ? 0 : 1;
        double rx = uy * ez, ry = -ux * ez, rz = ux * ey - uy * ex;
        double across = size / Math.sqrt(rx * rx + ry * ry + rz * rz);
        rx *= across;
        ry *= across;
        rz *= across;
        double tx = ey * rz - ez * ry, ty = ez * rx - ex * rz, tz = ex * ry - ey * rx;
        quad.put(0, 0, x - rx + tx, y - ry + ty, z - rz + tz, tint, alpha, 0, GLOW_TOP);
        quad.put(1, 0, x + rx + tx, y + ry + ty, z + rz + tz, tint, alpha, 1, GLOW_TOP);
        quad.put(0, 1, x - rx - tx, y - ry - ty, z - rz - tz, tint, alpha, 0, GLOW_BOTTOM);
        quad.put(1, 1, x + rx - tx, y + ry - ty, z + rz - tz, tint, alpha, 1, GLOW_BOTTOM);
        quad.drawGlowing(buffer, pose, camera);
    }

    /** A soft round patch lying flat, {@code size} blocks from its middle to its edge: a shadow on the ground. */
    void pool(double x, double y, double z, double size, float[] tint, double alpha) {
        if (alpha <= 0.004 || size <= 0.001) {
            return;
        }
        quad.put(0, 0, x - size, y, z - size, tint, alpha, 0, GLOW_TOP);
        quad.put(1, 0, x + size, y, z - size, tint, alpha, 1, GLOW_TOP);
        quad.put(0, 1, x - size, y, z + size, tint, alpha, 0, GLOW_BOTTOM);
        quad.put(1, 1, x + size, y, z + size, tint, alpha, 1, GLOW_BOTTOM);
        quad.drawGlowing(buffer, pose, camera);
    }

    static double clamp(double x) {
        return x < 0 ? 0 : Math.min(x, 1);
    }
}
