package _1dknone.cobblemon_extra_move_animation.client.slash;

import _1dknone.cobblemon_extra_move_animation.client.style.StyleJson.Size;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.List;

import static _1dknone.cobblemon_extra_move_animation.client.style.StyleJson.locations;
import static _1dknone.cobblemon_extra_move_animation.client.style.StyleJson.number;
import static _1dknone.cobblemon_extra_move_animation.client.style.StyleJson.numbers;
import static _1dknone.cobblemon_extra_move_animation.client.style.StyleJson.object;
import static _1dknone.cobblemon_extra_move_animation.client.style.StyleJson.size;
import static _1dknone.cobblemon_extra_move_animation.client.style.StyleJson.string;

/**
 * The numbers behind one move's slashes: when each cut falls, how long and wide the blades are, how hard the
 * camera shakes, which particles go with them. Read from {@code assets/<namespace>/slash_effects/<name>.json}
 * (X-Scissor's is written by {@code docs/tools/xscissor_gen.py} from the same timing constants as its action
 * effect and animations). Missing values fall back to X-Scissor's. Press F3+T in game to reload after an edit.
 *
 * <p>All times are seconds from the start of the move unless said otherwise, sizes are blocks.
 */
final class SlashStyle {
    /** The sheet everything wears; its strips are laid out as in {@link SlashShapes.Strip}. */
    final ResourceLocation texture;

    // ---- timing
    /** The user starts to glow. */
    final float ready;
    /** It rushes at the target ... */
    final float dash;
    /** ... and is there. */
    final float arrive;
    /** Each blade sets off across the target, one from the user's left, the next from its right, and so on ... */
    final float[] cuts;
    /** ... and takes this long to cross it. */
    final float cutTime;
    /** The cuts burst (the target's reaction and the HP bar are keyed to this). */
    final float impact;
    /** The blades break apart. */
    final float breakUp;
    /** Nothing of the effect is left after this. */
    final float end;

    // ---- the user
    final int motes;
    /** Strength of the glow round its body (0..1). */
    final float aura;
    /** A glint at either side of its body at each of these, as if light caught a blade. */
    final float[] glints;
    /** Streaks left along the way it rushed. */
    final int lines;
    /** It stops with its middle this many of its own larger side from the target's body. */
    final float stop;

    // ---- the cross
    /** Length of a blade from the crossing to its upper end, by the target's larger side. */
    final Size reach;
    /** Degrees between a blade and the ground. */
    final float angle;
    /** Length of the lower arms, as a share of the upper ones; on a tiny target they may shrink down to {@link #lowest} of it. */
    final float lower;
    final float lowest;
    /** The crossing is this share of the target's height up. */
    final float height;
    /** How far the blades bend, across their way and backwards at the ends, as a share of their length. */
    final float bow;
    final float bulge;
    /** The cross faces the user, but is never turned further than this from a player's line of sight (degrees). */
    final float turn;
    /** How far in front of the target's hitbox it hangs, on the side of each player's camera, by the target's larger side: room for its limbs. */
    final Size gap;
    /** ... and how much further on the far side when the move hits, by the target's larger side: room for it to be thrown back. */
    final Size behind;

    // ---- the blades
    /** Half of a blade's width where it is widest, by its {@link #reach}. */
    final Size width;
    /** The width left once it has passed, and the width it bursts to, as multiples of its full one. */
    final float thin;
    final float swell;
    /** How far the torn energy behind a blade reaches, as a share of the blade's length, and how long it lasts (seconds). */
    final float trail;
    final float trailTime;
    /** See-through copies of each blade hanging behind it, and the distance from one to the next. */
    final int echoes;
    final float echoGap;
    /** Thin cuts beside each blade. */
    final int needles;
    /** Strength of the light round the blades (0..1). */
    final float halo;

    // ---- the burst
    /** Strokes flung out along each arm, and sparks flung out every way. */
    final int strokes;
    final int sparks;
    /** Reach of the flash, as a multiple of the blades', and its length (seconds). */
    final float flash;
    final float flashTime;

    // ---- breaking apart
    /** Pieces a blade breaks into, and how long one takes to shrink away (seconds). */
    final int pieces;
    final float pieceTime;
    /** How far they drift, as a share of the blades' length. */
    final float pieceDrift;

    // ---- stopped by something, or missing
    /** Cuts that something stopped are this much smaller, and this much further in front of the target. */
    final float blockedSize;
    final float blockedGap;
    /** Cuts that miss fall this far to the side the target doesn't jump to, as a share of their length. */
    final float missSide;

    // ---- camera shake (only when the move hurt the target)
    final float shakeAmplitude;
    final float shakeDuration;
    final float shakeFrequency;
    /** Full strength for a camera within this distance of the burst, none beyond maxRange. */
    final float shakeFullRange;
    final float shakeMaxRange;

    // ---- Snowstorm effects spawned where the blades are (empty = none)
    /** Where the last blade crosses the others. */
    final List<ResourceLocation> particleCross;
    /** At the burst. */
    final List<ResourceLocation> particleBurst;
    /** At points along the blades as they break apart, this many on each. */
    final List<ResourceLocation> particleBreak;
    final int breakPoints;
    /** At the crossing of cuts that something stopped. */
    final List<ResourceLocation> particleBlocked;

    private SlashStyle(JsonObject json) {
        ResourceLocation sheet = ResourceLocation.tryParse(string(json, "texture", ""));
        texture = sheet != null && !sheet.getPath().isEmpty() ? sheet
                : ResourceLocation.fromNamespaceAndPath("cobblemon_extra_move_animation", "textures/effect/x_scissor.png");

        JsonObject time = object(json, "time");
        ready = Math.max(0F, number(time, "ready", 0.04F));
        dash = Math.max(ready + 0.05F, number(time, "dash", 0.32F));
        arrive = Math.max(dash + 0.02F, number(time, "arrive", 0.42F));
        float[] starts = numbers(time, "cuts", new float[]{0.42F, 0.55F});
        cuts = starts.length == 0 ? new float[]{0.42F, 0.55F} : starts;
        cutTime = Math.max(0.02F, number(time, "cut", 0.1F));
        impact = Math.max(cuts[cuts.length - 1] + cutTime, number(time, "impact", 0.8F));
        breakUp = Math.max(impact + 0.05F, number(time, "break", 1.12F));
        end = Math.max(breakUp + 0.1F, number(time, "end", 1.9F));

        JsonObject user = object(json, "user");
        motes = Math.max(0, (int) number(user, "motes", 26));
        aura = Mth.clamp(number(user, "aura", 0.4F), 0F, 1F);
        glints = numbers(user, "glints", new float[]{0.2F, 0.25F});
        lines = Math.max(0, (int) number(user, "lines", 7));
        stop = Math.max(0F, number(user, "stop", 0.5F));

        JsonObject cross = object(json, "cross");
        reach = size(object(cross, "reach"), new Size(0.62F, 0.75F, 1.2F, 3.6F));
        angle = Mth.clamp(number(cross, "angle", 46F), 10F, 80F);
        lower = Mth.clamp(number(cross, "lower", 0.8F), 0.2F, 1F);
        lowest = Mth.clamp(number(cross, "lowest", 0.6F), 0.1F, lower);
        height = number(cross, "height", 0.55F);
        bow = Mth.clamp(number(cross, "bow", 0.05F), -0.3F, 0.3F);
        bulge = Mth.clamp(number(cross, "bulge", 0.1F), -0.5F, 0.5F);
        turn = Mth.clamp(number(cross, "turn", 30F), 0F, 85F);
        gap = size(object(cross, "gap"), new Size(0.36F, 0.15F, 0.25F, 1.2F));
        behind = size(object(cross, "behind"), new Size(0.25F, 0.1F, 0.15F, 0.8F));

        JsonObject blade = object(json, "blade");
        width = size(object(blade, "width"), new Size(0.07F, 0.02F, 0.1F, 0.26F));
        thin = Math.max(0F, number(blade, "thin", 0.36F));
        swell = Math.max(0F, number(blade, "swell", 1.7F));
        trail = Math.max(0F, number(blade, "trail", 0.34F));
        trailTime = Math.max(0.02F, number(blade, "trail_time", 0.26F));
        echoes = Mth.clamp((int) number(blade, "echoes", 2), 0, 4);
        echoGap = number(blade, "echo_gap", 0.1F);
        needles = Math.max(0, (int) number(blade, "needles", 5));
        halo = Mth.clamp(number(blade, "halo", 0.6F), 0F, 1F);

        JsonObject burst = object(json, "burst");
        strokes = Math.max(0, (int) number(burst, "strokes", 4));
        sparks = Math.max(0, (int) number(burst, "sparks", 12));
        flash = Math.max(0F, number(burst, "flash", 1.25F));
        flashTime = Math.max(0.02F, number(burst, "flash_time", 0.16F));

        JsonObject pieces = object(json, "pieces");
        this.pieces = Mth.clamp((int) number(pieces, "count", 17), 1, 40);
        pieceTime = Math.max(0.05F, number(pieces, "time", 0.42F));
        pieceDrift = number(pieces, "drift", 0.28F);

        JsonObject blocked = object(json, "blocked");
        blockedSize = Mth.clamp(number(blocked, "size", 0.85F), 0.1F, 2F);
        blockedGap = number(blocked, "gap", 0.2F);
        missSide = number(object(json, "miss"), "side", 0.3F);

        JsonObject shake = object(json, "shake");
        shakeAmplitude = Math.max(0F, number(shake, "amplitude", 1.1F));
        shakeDuration = Math.max(0.05F, number(shake, "duration", 0.32F));
        shakeFrequency = Math.max(1F, number(shake, "frequency", 17F));
        shakeFullRange = Math.max(0F, number(shake, "full_range", 10F));
        shakeMaxRange = Math.max(shakeFullRange + 1, number(shake, "max_range", 32F));

        JsonObject particles = object(json, "particles");
        particleCross = locations(particles, "cross");
        particleBurst = locations(particles, "burst");
        particleBreak = locations(particles, "break");
        breakPoints = Mth.clamp((int) number(particles, "break_points", 6), 0, 16);
        particleBlocked = locations(particles, "blocked");
    }

    static SlashStyle parse(JsonObject json) {
        return new SlashStyle(json);
    }

    /** When blade {@code blade}'s tip is at the point {@code at} of its way (-1 = its start, 0 = the crossing, 1 = its end). */
    double passes(int blade, double at) {
        return cuts[blade] + cutTime * (at + 1) * 0.5;
    }

    /** When the last blade crosses the others. */
    double crossing() {
        return passes(cuts.length - 1, 0);
    }
}
