package _1dknone.cobblemon_extra_move_animation.client.spike;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * The numbers behind one spike effect: when each part happens, how big the rocks get, what stone they are
 * made of, how hard the camera shakes. Read from {@code assets/<namespace>/spike_effects/<name>.json}
 * (Stone Edge's is written by {@code docs/tools/stoneedge_gen.py} from the same timing constants as its
 * action effect and animations). Missing values fall back to Stone Edge's. Press F3+T in game to reload
 * after an edit.
 *
 * <p>All times are seconds from the start of the move, sizes are blocks, angles are degrees.
 */
final class SpikeStyle {
    /** The stone the rocks are made of: a block whose texture they wear, how often it is picked, a tint. */
    record Stone(ResourceLocation block, float weight, float[] tint) {
    }

    /** A size that follows the target's height: {@code scale * height + add}, kept within min..max. */
    record Size(float scale, float add, float min, float max) {
        float of(float height) {
            return Mth.clamp(scale * height + add, min, max);
        }
    }

    final List<Stone> stones;
    /** World size of one repeat of a block texture on the rocks (1 = the block's own pixel size). */
    final float texelBlocks;
    /** How far every normal is tipped towards the sky: Minecraft's entity shader leaves steep sides dark. */
    final float lightingUpBias;
    /** How dark a rock is where it meets the ground (1 = not at all), and over what height it brightens. */
    final float footShade;
    final float footHeight;

    // ---- timing
    /** Pebbles start rising round the user as it gathers its strength. */
    final float gather;
    /** ... and hang at their highest. */
    final float gatherPeak;
    /** The user slams the ground: the pebbles drop and the power runs through the ground to the target. */
    final float release;
    /** The first of the ring of spikes starts coming out of the ground round the target. */
    final float erupt;
    /** Seconds between one spike of the ring and the next. */
    final float eruptStep;
    /** How long a spike of the ring takes to come all the way out. */
    final float eruptRise;
    /** The first big spike reaches the target (its hit animation and the camera shake are keyed to this). */
    final float impact;
    /** Seconds between one big spike reaching the target and the next. */
    final float thrustStep;
    /** How long a big spike takes to thrust out of the ground to the target. */
    final float thrustRise;
    /** The first spike starts to crumble. */
    final float crumble;
    /** Seconds between one spike crumbling and the next. */
    final float crumbleStep;
    /** How long a crumbling spike takes to sink back into the ground. */
    final float crumbleTime;
    /** Nothing of the effect is left after this. */
    final float end;

    // ---- pebbles round the user
    final int pebbles;
    final float pebbleSizeMin;
    final float pebbleSizeMax;
    /** Distance from the user's body. */
    final float pebbleGapMin;
    final float pebbleGapMax;
    final float hoverMin;
    final float hoverMax;

    // ---- the ring of spikes round the target
    final int ringCount;
    /** Distance from the target's body to the nearest spikes, and how much further the others may stand. */
    final float ringGap;
    final float ringSpread;
    final Size ringHeight;
    /** Each spike of the ring is its height times a random share between these, so no two match. */
    final float ringVaryMin;
    final float ringVaryMax;
    /** Base width as a share of a spike's height. */
    final float ringThickness;
    /** How far the spikes lean out, away from the target. */
    final float ringLean;
    /** Spikes between the target and the user are cut to this share of their height, to keep the view clear. */
    final float ringFrontCut;

    // ---- the big spikes that strike the target
    final int strikeCount;
    final float strikeGap;
    /** ... plus this share of the target's half width, so a big target's spikes stand further out. */
    final float strikeGapWidth;
    final float strikeSpread;
    /** Base radius as a share of a big spike's length, kept within min..max. */
    final float strikeThickness;
    final float strikeMinRadius;
    final float strikeMaxRadius;
    /** The big spikes aim at this share of the target's height (0.5 = the middle of its body). */
    final float strikeAimHeight;
    /** Where a big spike's tip stops: this share of the target's half width short of its centre. */
    final float tipInset;
    /** On a miss the big spikes stop this far outside the target's body. */
    final float missShort;
    /** A smaller spur grows out beside each big spike, this share of its length (0 = none). */
    final float spur;
    /** Steepest and flattest a big spike may stand (degrees above the ground). */
    final float strikeMaxElevation;
    final float strikeMinElevation;
    /** No big spike stands within this angle of the line to the user: they come from behind and the sides. */
    final float strikeClearAngle;
    /** The longest a big spike may grow (a target high in the air is struck short of its body). */
    final float strikeMaxLength;
    /**
     * The burst of a strike is set back down the spike from where it goes into the target's hitbox, by this
     * much plus a share of the target's half width: models stick out past their hitbox, and a burst inside
     * the body is hidden by it.
     */
    final float burstMargin;
    final float burstMarginWidth;
    /** How far a strike's flash comes towards each player's camera, so the target's body can't hide it. */
    final float flashPull;
    /**
     * A burst closer than this to an earlier one of the same move spawns no particles: round a small target
     * the bursts crowd together, and four flashes and dust clouds on one spot would bury it.
     */
    final float burstSpacing;

    // ---- broken stone
    final int impactChunks;
    final int tipChips;
    /** Chunks a crumbling spike breaks into per block of its length, at most maxChunks. */
    final float chunksPerBlock;
    final int maxChunks;
    final float gravity;
    final float restitution;
    /** Seconds a chunk lies on the ground before it sinks away. */
    final float chunkRest;

    // ---- Minecraft's own block particles: bits of the rock, and of the ground each spike breaks through
    final int debrisErupt;
    final int debrisEruptBig;
    final int debrisCrumble;
    final int debrisImpact;
    final int groundBits;
    final int groundBitsBig;

    // ---- the ground torn open round each spike: a dark patch fading out to a ragged edge, cracks running off it
    /** How far the patch reaches, in radii of the spike's foot (plus a little). */
    final float scarRadius;
    /** How dark the torn ground is at the spike (1 = the ground's own colour), and how solid; both fade out from there. */
    final float scarShade;
    final float scarAlpha;
    /** Cracks running off each patch (one more round a big spike), how far they reach past the foot, how wide they start. */
    final int cracks;
    final float crackLength;
    final float crackWidth;

    // ---- camera shake
    /** Degrees of shake at the impact (only when the move hurt the target). */
    final float shakeAmplitude;
    final float shakeDuration;
    final float shakeFrequency;
    /** A light rumble as the ring comes up (every outcome). */
    final float rumbleAmplitude;
    final float rumbleDuration;
    /** Full strength for a camera within this distance of the target, none beyond maxRange. */
    final float shakeFullRange;
    final float shakeMaxRange;

    // ---- Snowstorm effects spawned where each rock is (empty = none)
    final ResourceLocation particleErupt;
    final ResourceLocation particleEruptBig;
    final ResourceLocation particleCrumble;
    final ResourceLocation particlePebble;
    /** Spawned where each big spike strikes the target's body (only when the move hurt it, see {@link #burstSpacing}). */
    final List<ResourceLocation> particleStrike;
    /** The same, but brought towards each player's camera by {@link #flashPull}: the strike's flash. */
    final List<ResourceLocation> particleStrikeFlash;

    private SpikeStyle(JsonObject json) {
        stones = stones(json.get("stones"));
        texelBlocks = Math.max(0.1F, number(json, "texel_blocks", 1F));
        lightingUpBias = Math.max(0F, number(json, "lighting_up_bias", 0.3F));
        footShade = Mth.clamp(number(json, "foot_shade", 0.6F), 0F, 1F);
        footHeight = Math.max(0F, number(json, "foot_height", 0.45F));

        JsonObject time = object(json, "time");
        gather = number(time, "gather", 0.15F);
        gatherPeak = Math.max(gather + 0.01F, number(time, "gather_peak", 0.42F));
        release = Math.max(gatherPeak, number(time, "release", 0.55F));
        erupt = Math.max(release, number(time, "erupt", 0.8F));
        eruptStep = Math.max(0F, number(time, "erupt_step", 0.035F));
        eruptRise = Math.max(0.02F, number(time, "erupt_rise", 0.09F));
        impact = Math.max(erupt, number(time, "impact", 1.1F));
        thrustStep = Math.max(0F, number(time, "thrust_step", 0.025F));
        thrustRise = Math.max(0.02F, number(time, "thrust_rise", 0.08F));
        crumble = Math.max(impact + 0.05F, number(time, "crumble", 1.62F));
        crumbleStep = Math.max(0F, number(time, "crumble_step", 0.03F));
        crumbleTime = Math.max(0.02F, number(time, "crumble_time", 0.26F));
        end = Math.max(crumble + 0.1F, number(time, "end", 2.8F));

        JsonObject pebble = object(json, "pebbles");
        pebbles = Math.max(0, (int) number(pebble, "count", 7));
        pebbleSizeMin = number(pebble, "size_min", 0.07F);
        pebbleSizeMax = Math.max(pebbleSizeMin, number(pebble, "size_max", 0.13F));
        pebbleGapMin = number(pebble, "gap_min", 0.2F);
        pebbleGapMax = Math.max(pebbleGapMin, number(pebble, "gap_max", 0.8F));
        hoverMin = number(pebble, "hover_min", 0.15F);
        hoverMax = Math.max(hoverMin, number(pebble, "hover_max", 0.5F));

        JsonObject ring = object(json, "ring");
        ringCount = Math.max(0, (int) number(ring, "count", 8));
        ringGap = number(ring, "gap", 0.45F);
        ringSpread = Math.max(0F, number(ring, "spread", 0.45F));
        ringHeight = size(object(ring, "height"), new Size(0.75F, 0.45F, 0.7F, 2.6F));
        ringVaryMin = Math.max(0.1F, number(ring, "vary_min", 0.6F));
        ringVaryMax = Math.max(ringVaryMin, number(ring, "vary_max", 1.25F));
        ringThickness = Math.max(0.05F, number(ring, "thickness", 0.21F));
        ringLean = number(ring, "lean", 12F);
        ringFrontCut = Mth.clamp(number(ring, "front_cut", 0.55F), 0.1F, 1F);

        JsonObject strike = object(json, "strike");
        strikeCount = Math.max(0, (int) number(strike, "count", 4));
        strikeGap = number(strike, "gap", 0.45F);
        strikeGapWidth = Math.max(0F, number(strike, "gap_width", 0.4F));
        strikeSpread = Math.max(0F, number(strike, "spread", 0.5F));
        strikeThickness = Math.max(0.05F, number(strike, "thickness", 0.2F));
        strikeMinRadius = number(strike, "min_radius", 0.18F);
        strikeMaxRadius = Math.max(strikeMinRadius, number(strike, "max_radius", 0.55F));
        strikeAimHeight = Mth.clamp(number(strike, "aim_height", 0.62F), 0.1F, 1.2F);
        tipInset = number(strike, "tip_inset", 0.6F);
        missShort = number(strike, "miss_short", 0.4F);
        spur = Mth.clamp(number(strike, "spur", 0.45F), 0F, 0.9F);
        strikeMaxElevation = Mth.clamp(number(strike, "max_elevation", 62F), 10F, 89F);
        strikeMinElevation = Mth.clamp(number(strike, "min_elevation", 42F), 5F, strikeMaxElevation);
        strikeClearAngle = Mth.clamp(number(strike, "clear_angle", 60F), 0F, 170F);
        strikeMaxLength = Math.max(0.5F, number(strike, "max_length", 4.5F));
        burstMargin = Math.max(0F, number(strike, "burst_margin", 0.35F));
        burstMarginWidth = Math.max(0F, number(strike, "burst_margin_width", 0.3F));
        flashPull = Math.max(0F, number(strike, "flash_pull", 0.6F));
        burstSpacing = Math.max(0F, number(strike, "burst_spacing", 1.0F));

        JsonObject chunk = object(json, "chunks");
        impactChunks = Math.max(0, (int) number(chunk, "impact", 8));
        tipChips = Math.max(0, (int) number(chunk, "tip_chips", 2));
        chunksPerBlock = Math.max(0F, number(chunk, "per_block", 3F));
        maxChunks = Math.max(0, (int) number(chunk, "max_per_spike", 6));
        gravity = number(chunk, "gravity", 20F);
        restitution = Mth.clamp(number(chunk, "restitution", 0.32F), 0F, 0.95F);
        chunkRest = Math.max(0F, number(chunk, "rest", 0.35F));

        JsonObject debris = object(json, "debris");
        debrisErupt = Math.max(0, (int) number(debris, "erupt", 3));
        debrisEruptBig = Math.max(0, (int) number(debris, "erupt_big", 6));
        debrisCrumble = Math.max(0, (int) number(debris, "crumble", 4));
        debrisImpact = Math.max(0, (int) number(debris, "impact", 12));
        groundBits = Math.max(0, (int) number(debris, "ground", 3));
        groundBitsBig = Math.max(0, (int) number(debris, "ground_big", 5));

        JsonObject scar = object(json, "scar");
        scarRadius = Math.max(0F, number(scar, "patch", 1.8F));
        scarShade = Mth.clamp(number(scar, "shade", 0.38F), 0F, 1F);
        scarAlpha = Mth.clamp(number(scar, "alpha", 0.85F), 0F, 1F);
        cracks = Math.max(0, (int) number(scar, "cracks", 2));
        crackLength = Math.max(0F, number(scar, "crack_length", 0.55F));
        crackWidth = Math.max(0F, number(scar, "crack_width", 0.11F));

        JsonObject shake = object(json, "shake");
        shakeAmplitude = Math.max(0F, number(shake, "amplitude", 1.1F));
        shakeDuration = Math.max(0.05F, number(shake, "duration", 0.45F));
        shakeFrequency = Math.max(1F, number(shake, "frequency", 15F));
        rumbleAmplitude = Math.max(0F, number(shake, "rumble_amplitude", 0.25F));
        rumbleDuration = Math.max(0.05F, number(shake, "rumble_duration", 0.3F));
        shakeFullRange = Math.max(0F, number(shake, "full_range", 10F));
        shakeMaxRange = Math.max(shakeFullRange + 1, number(shake, "max_range", 32F));

        JsonObject particles = object(json, "particles");
        particleErupt = location(particles, "erupt");
        particleEruptBig = location(particles, "erupt_big");
        particleCrumble = location(particles, "crumble");
        particlePebble = location(particles, "pebble");
        particleStrike = locations(particles, "strike");
        particleStrikeFlash = locations(particles, "strike_flash");
    }

    static SpikeStyle parse(JsonObject json) {
        return new SpikeStyle(json);
    }

    private static List<Stone> stones(JsonElement element) {
        List<Stone> list = new ArrayList<>();
        if (element != null && element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (JsonElement entry : array) {
                if (!entry.isJsonObject()) {
                    continue;
                }
                JsonObject stone = entry.getAsJsonObject();
                ResourceLocation block = ResourceLocation.tryParse(string(stone, "block", ""));
                float weight = number(stone, "weight", 1F);
                if (block != null && weight > 0) {
                    list.add(new Stone(block, weight, color(stone, "tint", "#FFFFFF")));
                }
            }
        }
        if (list.isEmpty()) {
            list.add(new Stone(ResourceLocation.withDefaultNamespace("stone"), 1F, new float[]{1, 1, 1}));
        }
        return List.copyOf(list);
    }

    private static ResourceLocation location(JsonObject json, String key) {
        String value = string(json, key, "");
        return value.isEmpty() ? null : ResourceLocation.tryParse(value);
    }

    /** One effect id, or a list of them. */
    private static List<ResourceLocation> locations(JsonObject json, String key) {
        JsonElement element = json.get(key);
        List<ResourceLocation> list = new ArrayList<>();
        if (element != null && element.isJsonArray()) {
            for (JsonElement entry : element.getAsJsonArray()) {
                ResourceLocation id = entry.isJsonPrimitive() ? ResourceLocation.tryParse(entry.getAsString()) : null;
                if (id != null) {
                    list.add(id);
                }
            }
        } else {
            ResourceLocation id = location(json, key);
            if (id != null) {
                list.add(id);
            }
        }
        return List.copyOf(list);
    }

    private static JsonObject object(JsonObject json, String key) {
        JsonElement element = json == null ? null : json.get(key);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
    }

    private static float number(JsonObject json, String key, float fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber() ? element.getAsFloat() : fallback;
    }

    private static String string(JsonObject json, String key, String fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : fallback;
    }

    private static Size size(JsonObject json, Size fallback) {
        return new Size(number(json, "scale", fallback.scale()), number(json, "add", fallback.add()),
                number(json, "min", fallback.min()), number(json, "max", fallback.max()));
    }

    /** "#RRGGBB" -> {r, g, b} in 0..1. */
    private static float[] color(JsonObject json, String key, String fallback) {
        String hex = string(json, key, fallback);
        int rgb;
        try {
            rgb = Integer.parseUnsignedInt(hex.startsWith("#") ? hex.substring(1) : hex, 16);
        } catch (NumberFormatException e) {
            rgb = Integer.parseUnsignedInt(fallback.substring(1), 16);
        }
        return new float[]{(rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F};
    }
}
