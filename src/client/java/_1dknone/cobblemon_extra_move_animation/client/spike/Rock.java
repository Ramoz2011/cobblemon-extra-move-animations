package _1dknone.cobblemon_extra_move_animation.client.spike;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The shape of one rock, a low-poly solid in its own frame (blocks): a jagged spike standing on its base
 * along +y, or a broken chunk round the origin. Every facet is flat-shaded and shows its own patch of a
 * block texture at the block texture's pixel size, so the rocks read as Minecraft stone from any side.
 *
 * <p>{@link #draw} places the rock in the world and cuts it off at a ground height: whatever is below the
 * ground is never drawn, so a spike pushed up from underneath comes out of the earth wherever it stands,
 * on grass, on a one-block bridge or on water.
 */
final class Rock {
    private final float[] x;
    private final float[] y;
    private final float[] z;
    /** Three vertex indices per triangle, counter-clockwise seen from outside. */
    private final int[] tri;
    /** Sprite coordinates (0..1) at each corner of each triangle: u0 v0 u1 v1 u2 v2. */
    private final float[] uv;
    /** Outward normal of each triangle in the rock's frame. */
    private final float[] normal;
    /** A small per-facet brightness change, so neighbouring facets read as separate chips of stone. */
    private final float[] shade;
    private int triangles;

    private Rock(int vertices, int maxTriangles) {
        x = new float[vertices];
        y = new float[vertices];
        z = new float[vertices];
        tri = new int[maxTriangles * 3];
        uv = new float[maxTriangles * 6];
        normal = new float[maxTriangles * 3];
        shade = new float[maxTriangles];
    }

    // ============================================================== shapes

    /**
     * A spike {@code length} long with a base about {@code radius} across, standing on y = 0 with a
     * buried foot below it. Five to seven uneven sides, rings that twist against each other, a slight
     * bend and an off-centre tip.
     */
    static Rock spike(RandomSource random, float length, float radius, float texelBlocks) {
        int sides = 5 + random.nextInt(3);
        float[] rings = {-0.32F, 0F, 0.27F + 0.1F * random.nextFloat(), 0.58F + 0.1F * random.nextFloat()};
        int count = rings.length;
        Rock rock = new Rock(count * sides + 1, sides * (count - 1) * 2 + sides);
        float step = (float) (2 * Math.PI / sides);
        float bendX = (random.nextFloat() - 0.5F) * 0.16F * length;
        float bendZ = (random.nextFloat() - 0.5F) * 0.16F * length;
        float start = random.nextFloat() * step;
        for (int k = 0; k < count; k++) {
            float f = rings[k];
            float rise = Math.max(f, 0F);
            float taper = f <= 0 ? 1.06F - 0.1F * f : (float) Math.pow(1 - f, 0.9);
            float cx = bendX * rise * rise;
            float cz = bendZ * rise * rise;
            float twist = (random.nextFloat() - 0.5F) * 0.5F * step;
            for (int j = 0; j < sides; j++) {
                float angle = start + j * step + twist + (random.nextFloat() - 0.5F) * 0.55F * step;
                float r = radius * taper * (0.76F + 0.42F * random.nextFloat());
                int i = k * sides + j;
                rock.x[i] = cx + r * (float) Math.cos(angle);
                rock.y[i] = f * length;
                rock.z[i] = cz + r * (float) Math.sin(angle);
            }
        }
        int tip = count * sides;
        rock.x[tip] = bendX + (random.nextFloat() - 0.5F) * 0.3F * radius;
        rock.y[tip] = length * (0.97F + 0.06F * random.nextFloat());
        rock.z[tip] = bendZ + (random.nextFloat() - 0.5F) * 0.3F * radius;

        for (int k = 0; k < count - 1; k++) {
            for (int j = 0; j < sides; j++) {
                int a = k * sides + j;
                int b = k * sides + (j + 1) % sides;
                int c = (k + 1) * sides + (j + 1) % sides;
                int d = (k + 1) * sides + j;
                // one facet = two triangles sharing one patch of texture
                rock.quad(a, d, c, b, random, texelBlocks);
            }
        }
        for (int j = 0; j < sides; j++) {
            int a = (count - 1) * sides + j;
            int b = (count - 1) * sides + (j + 1) % sides;
            rock.facet(new int[]{a, tip, b}, random, texelBlocks);
        }
        return rock;
    }

    /** A broken chunk about {@code size} across: a cube with every corner knocked out of place. */
    static Rock chunk(RandomSource random, float size, float texelBlocks) {
        Rock rock = new Rock(8, 12);
        float half = size * 0.5F;
        for (int i = 0; i < 8; i++) {
            float sx = (i & 1) == 0 ? -1 : 1;
            float sy = (i & 2) == 0 ? -1 : 1;
            float sz = (i & 4) == 0 ? -1 : 1;
            rock.x[i] = half * (sx + (random.nextFloat() - 0.5F) * 0.62F);
            rock.y[i] = half * (sy * (0.72F + 0.2F * random.nextFloat()) + (random.nextFloat() - 0.5F) * 0.4F);
            rock.z[i] = half * (sz + (random.nextFloat() - 0.5F) * 0.62F);
        }
        // corner index bits: x = 1, y = 2, z = 4; each face counter-clockwise from outside
        rock.quad(1, 3, 7, 5, random, texelBlocks);
        rock.quad(0, 4, 6, 2, random, texelBlocks);
        rock.quad(2, 6, 7, 3, random, texelBlocks);
        rock.quad(0, 1, 5, 4, random, texelBlocks);
        rock.quad(4, 5, 7, 6, random, texelBlocks);
        rock.quad(0, 2, 3, 1, random, texelBlocks);
        return rock;
    }

    private void quad(int a, int b, int c, int d, RandomSource random, float texelBlocks) {
        facet(new int[]{a, b, c, d}, random, texelBlocks);
    }

    /**
     * Adds a flat-ish facet (3 or 4 corners, counter-clockwise from outside) as triangles that share one
     * patch of the texture, projected onto the facet's own plane at the texture's real size.
     */
    private void facet(int[] corners, RandomSource random, float texelBlocks) {
        // the facet's normal: Newell's method copes with four corners that aren't quite in one plane
        float nx = 0, ny = 0, nz = 0;
        for (int i = 0; i < corners.length; i++) {
            int p = corners[i];
            int q = corners[(i + 1) % corners.length];
            nx += (y[p] - y[q]) * (z[p] + z[q]);
            ny += (z[p] - z[q]) * (x[p] + x[q]);
            nz += (x[p] - x[q]) * (y[p] + y[q]);
        }
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length < 1.0E-7F) {
            nx = 0;
            ny = 1;
            nz = 0;
        } else {
            nx /= length;
            ny /= length;
            nz /= length;
        }
        // across the facet (left to right seen from outside), and up it: the texture stays upright and
        // unmirrored on the sides of a spike
        float tx, ty, tz;
        if (Math.abs(ny) > 0.92F) {
            tx = 1;
            ty = 0;
            tz = 0;
        } else {
            tx = nz;
            ty = 0;
            tz = -nx;
            float t = (float) Math.sqrt(tx * tx + tz * tz);
            tx /= t;
            tz /= t;
        }
        float bx = ny * tz - nz * ty;
        float by = nz * tx - nx * tz;
        float bz = nx * ty - ny * tx;

        float[] us = new float[corners.length];
        float[] vs = new float[corners.length];
        float minU = Float.MAX_VALUE, minV = Float.MAX_VALUE, maxU = -Float.MAX_VALUE, maxV = -Float.MAX_VALUE;
        for (int i = 0; i < corners.length; i++) {
            int p = corners[i];
            us[i] = (x[p] * tx + y[p] * ty + z[p] * tz) / texelBlocks;
            vs[i] = -(x[p] * bx + y[p] * by + z[p] * bz) / texelBlocks;
            minU = Math.min(minU, us[i]);
            maxU = Math.max(maxU, us[i]);
            minV = Math.min(minV, vs[i]);
            maxV = Math.max(maxV, vs[i]);
        }
        // a patch no bigger than the sprite, somewhere random on it
        float span = Math.max(maxU - minU, maxV - minV);
        float fit = span > 1 ? 1 / span : 1;
        float offU = random.nextFloat() * Math.max(0, 1 - (maxU - minU) * fit);
        float offV = random.nextFloat() * Math.max(0, 1 - (maxV - minV) * fit);
        for (int i = 0; i < corners.length; i++) {
            us[i] = (us[i] - minU) * fit + offU;
            vs[i] = (vs[i] - minV) * fit + offV;
        }
        float facetShade = 0.88F + 0.12F * random.nextFloat();
        for (int i = 1; i + 1 < corners.length; i++) {
            int t = triangles++;
            tri[t * 3] = corners[0];
            tri[t * 3 + 1] = corners[i];
            tri[t * 3 + 2] = corners[i + 1];
            uv[t * 6] = us[0];
            uv[t * 6 + 1] = vs[0];
            uv[t * 6 + 2] = us[i];
            uv[t * 6 + 3] = vs[i];
            uv[t * 6 + 4] = us[i + 1];
            uv[t * 6 + 5] = vs[i + 1];
            normal[t * 3] = nx;
            normal[t * 3 + 1] = ny;
            normal[t * 3 + 2] = nz;
            shade[t] = facetShade;
        }
    }

    // ============================================================== drawing

    /** Where and how to draw a rock this frame. Reused between draws, so nothing is allocated per frame. */
    static final class Placement {
        final Quaternionf rotation = new Quaternionf();
        double x;
        double y;
        double z;
        float scale = 1;
        /** Nothing below this height is drawn (the ground); NaN draws the whole rock. */
        double clipY = Double.NaN;
        TextureAtlasSprite sprite;
        float red = 1;
        float green = 1;
        float blue = 1;
        int light;
        /** How far every normal is tipped towards the sky (0 = true shape), against the entity shader's dark sides. */
        float upBias;
        /** Height over the ground across which the rock brightens from its dark foot (0 = no darkening). */
        float footHeight;
        float footShade = 1;
    }

    private final Vector3f scratch = new Vector3f();
    // the clipped polygon of one triangle: up to 4 corners of position, sprite position and brightness
    private static final double[] PX = new double[4];
    private static final double[] PY = new double[4];
    private static final double[] PZ = new double[4];
    private static final float[] PU = new float[4];
    private static final float[] PV = new float[4];
    private static final double[] IX = new double[3];
    private static final double[] IY = new double[3];
    private static final double[] IZ = new double[3];
    private static final float[] IU = new float[3];
    private static final float[] IV = new float[3];

    void draw(VertexConsumer buffer, PoseStack.Pose pose, Vec3 camera, Placement at) {
        if (at.scale <= 1.0E-4F) {
            return;
        }
        Matrix4f matrix = pose.pose();
        boolean clip = !Double.isNaN(at.clipY);
        for (int t = 0; t < triangles; t++) {
            // the triangle in the world
            for (int c = 0; c < 3; c++) {
                int i = tri[t * 3 + c];
                scratch.set(x[i] * at.scale, y[i] * at.scale, z[i] * at.scale);
                at.rotation.transform(scratch);
                IX[c] = at.x + scratch.x;
                IY[c] = at.y + scratch.y;
                IZ[c] = at.z + scratch.z;
                IU[c] = uv[t * 6 + c * 2];
                IV[c] = uv[t * 6 + c * 2 + 1];
            }
            int n = clip ? clipAbove(at.clipY) : copy();
            if (n < 3) {
                continue;
            }
            scratch.set(normal[t * 3], normal[t * 3 + 1], normal[t * 3 + 2]);
            at.rotation.transform(scratch);
            float nx = scratch.x, ny = scratch.y + at.upBias, nz = scratch.z;
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (length < 1.0E-6F) {
                nx = 0;
                ny = 1;
                nz = 0;
            } else {
                nx /= length;
                ny /= length;
                nz /= length;
            }
            for (int c = 0; c < 4; c++) {
                int k = Math.min(c, n - 1);   // a triangle goes in as a quad with its last corner twice
                float brightness = shade[t];
                if (at.footHeight > 0 && clip) {
                    float up = (float) Math.min(Math.max((PY[k] - at.clipY) / at.footHeight, 0), 1);
                    brightness *= at.footShade + (1 - at.footShade) * up;
                }
                // the colour goes in as (int) (c * 255) cut down to a byte, so a channel over 1 doesn't saturate: it
                // wraps round to black (a lighter-than-white rock showed black facets)
                buffer.addVertex(matrix, (float) (PX[k] - camera.x), (float) (PY[k] - camera.y), (float) (PZ[k] - camera.z))
                        .setColor(Math.min(1F, at.red * brightness), Math.min(1F, at.green * brightness), Math.min(1F, at.blue * brightness), 1F)
                        .setUv(at.sprite.getU(PU[k]), at.sprite.getV(PV[k]))
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(at.light)
                        .setNormal(pose, nx, ny, nz);
            }
        }
    }

    private static int copy() {
        for (int c = 0; c < 3; c++) {
            PX[c] = IX[c];
            PY[c] = IY[c];
            PZ[c] = IZ[c];
            PU[c] = IU[c];
            PV[c] = IV[c];
        }
        return 3;
    }

    /** Cuts the triangle in I* off below {@code ground} (Sutherland-Hodgman); the result goes in P*. */
    private static int clipAbove(double ground) {
        int n = 0;
        for (int c = 0; c < 3; c++) {
            int d = (c + 1) % 3;
            boolean inC = IY[c] >= ground;
            boolean inD = IY[d] >= ground;
            if (inC) {
                PX[n] = IX[c];
                PY[n] = IY[c];
                PZ[n] = IZ[c];
                PU[n] = IU[c];
                PV[n] = IV[c];
                n++;
            }
            if (inC != inD) {
                double k = (ground - IY[c]) / (IY[d] - IY[c]);
                PX[n] = IX[c] + (IX[d] - IX[c]) * k;
                PY[n] = ground;
                PZ[n] = IZ[c] + (IZ[d] - IZ[c]) * k;
                PU[n] = (float) (IU[c] + (IU[d] - IU[c]) * k);
                PV[n] = (float) (IV[c] + (IV[d] - IV[c]) * k);
                n++;
            }
        }
        return n;
    }
}
