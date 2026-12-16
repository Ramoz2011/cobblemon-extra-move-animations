package _1dknone.cobblemon_extra_move_animation.client.pulse;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * The numbers behind one pulse: when each part happens, how big the sphere and its burst get, how hard the
 * camera shakes, which particles go with it. Read from {@code assets/<namespace>/pulse_effects/<name>.json}
 * (Dark Pulse's is written by {@code docs/tools/darkpulse_gen.py} from the same timing constants as its
 * action effect and animations). Missing values fall back to Dark Pulse's. Press F3+T in game to reload
 * after an edit.
 *
 * <p>All times are seconds from the start of the move unless said otherwise, sizes are blocks.
 */
final class PulseStyle {
    /** A size that follows a Pokemon's own: {@code scale * size + add}, kept within min..max. */
    record Size(float scale, float add, float min, float max) {
        float of(float size) {
            return Mth.clamp(scale * size + add, min, max);
        }
    }

    /** The sheet everything wears; its strips are laid out as in {@link PulseShapes.Strip}. */
    final ResourceLocation texture;

    // ---- timing
    /** Dark energy starts gathering round the user. */
    final float gather;
    /** The sphere starts forming in front of it ... */
    final float form;
    /** ... grows with a jolt at each of these, sending out a ring ... */
    final float[] pulses;
    /** ... and is at its full size. */
    final float full;
    /** The user draws it back to throw it. */
    final float windup;
    final float launch;
    /** It reaches the target (the target's reaction and the HP bar are keyed to this). */
    final float impact;
    /** Nothing of the effect is left after this. */
    final float end;

    // ---- gathering: dark flames round the body, strands winding up it into the sphere, rings closing in on the ground
    final int flames;
    /** Seconds one tongue of flame lasts. */
    final float flameTime;
    final float flameWidth;
    final int strands;
    /** Seconds between one strand setting off and the next, and how long one takes to get there. */
    final float strandEvery;
    final float strandTime;
    final float strandWidth;
    /** Distance from the user's body. */
    final float strandGap;
    /** Turns round the body on the way up. */
    final float strandTurns;
    final int ripples;
    final float rippleEvery;
    final float rippleTime;
    /** How far out from the body a ring starts. */
    final float rippleReach;
    final float rippleWidth;

    // ---- the sphere
    /** Its full radius, by the user's height. */
    final Size sphereSize;
    /** Where it hangs: this share of the user's height up, this far in front of its body. */
    final float sphereHeight;
    final float sphereGap;
    /** How far its surface heaves, as a share of its radius. */
    final float sphereUnrest;
    /** Turns of its swirl a second. */
    final float sphereSpin;

    // ---- the flight
    /** Blocks between one ring left in its wake and the next, and how long a ring lasts (seconds). */
    final float wakeSpacing;
    final float wakeTime;
    /** How long the trail hangs behind it (seconds). */
    final float trailTime;

    // ---- the burst
    /** How far it reaches, by the target's larger side. */
    final Size blastSize;
    /** Seconds the dark ball takes to swell and thin away, and the rings to run out and break up. */
    final float ballTime;
    final float ringTime;
    /** How far the wave runs over the ground, as a multiple of the burst's reach, and for how long (seconds). */
    final float groundReach;
    final float groundTime;
    final int streaks;
    /** Strands left curling up off the target at the end. */
    final int wisps;
    final float wispTime;
    /** How far the flash comes towards each player's camera, so the target's body can't hide it. */
    final float flashPull;
    /** Points round the burst its {@link #particleScatter} are set off at, per block of its reach. */
    final float scatter;
    /** A pulse that something stopped bursts this much smaller, this far outside the target's body. */
    final float blockedSize;
    final float blockedGap;

    // ---- a miss
    /** How far past the target the sphere flies before it has faded away, and how far it veers off to the side and up. */
    final float missPast;
    final float missSide;
    final float missUp;

    // ---- camera shake (only when the move hurt the target)
    final float shakeAmplitude;
    final float shakeDuration;
    final float shakeFrequency;
    /** Full strength for a camera within this distance of the burst, none beyond maxRange. */
    final float shakeFullRange;
    final float shakeMaxRange;

    // ---- Snowstorm effects spawned where the pulse is (empty = none)
    /** Every tick while the sphere forms, at a random point of its surface. */
    final List<ResourceLocation> particleSphere;
    final List<ResourceLocation> particleLaunch;
    /** Every tick of the flight, where the sphere is. */
    final List<ResourceLocation> particleTrail;
    /** At the burst, hit or blocked: from its middle ... */
    final List<ResourceLocation> particleBurst;
    /** ... and spread out round it, more of them the bigger it is. */
    final List<ResourceLocation> particleScatter;
    /** Where a missed sphere comes apart. */
    final List<ResourceLocation> particleMiss;

    private PulseStyle(JsonObject json) {
        ResourceLocation sheet = ResourceLocation.tryParse(string(json, "texture", ""));
        texture = sheet != null && !sheet.getPath().isEmpty() ? sheet
                : ResourceLocation.fromNamespaceAndPath("cobblemon_extra_move_animation", "textures/effect/dark_pulse.png");

        JsonObject time = object(json, "time");
        gather = Math.max(0F, number(time, "gather", 0.05F));
        form = Math.max(gather, number(time, "form", 0.45F));
        pulses = numbers(time, "pulses", new float[]{0.64F, 0.86F, 1.08F});
        full = Math.max(form + 0.05F, number(time, "full", 1.15F));
        windup = Math.max(full, number(time, "windup", 1.17F));
        launch = Math.max(windup + 0.01F, number(time, "launch", 1.28F));
        impact = Math.max(launch + 0.05F, number(time, "impact", 1.6F));
        end = Math.max(impact + 0.1F, number(time, "end", 3.1F));

        JsonObject gathering = object(json, "gathering");
        flames = Math.max(0, (int) number(gathering, "flames", 13));
        flameTime = Math.max(0.05F, number(gathering, "flame_time", 0.46F));
        flameWidth = Math.max(0F, number(gathering, "flame_width", 0.13F));
        strands = Math.max(0, (int) number(gathering, "strands", 10));
        strandEvery = Math.max(0F, number(gathering, "strand_every", 0.07F));
        strandTime = Math.max(0.05F, number(gathering, "strand_time", 0.5F));
        strandWidth = Math.max(0F, number(gathering, "strand_width", 0.12F));
        strandGap = number(gathering, "strand_gap", 0.45F);
        strandTurns = number(gathering, "strand_turns", 1.1F);
        ripples = Math.max(0, (int) number(gathering, "ripples", 5));
        rippleEvery = Math.max(0F, number(gathering, "ripple_every", 0.21F));
        rippleTime = Math.max(0.05F, number(gathering, "ripple_time", 0.42F));
        rippleReach = Math.max(0.1F, number(gathering, "ripple_reach", 1.5F));
        rippleWidth = Math.max(0F, number(gathering, "ripple_width", 0.15F));

        JsonObject sphere = object(json, "sphere");
        sphereSize = size(object(sphere, "size"), new Size(0.2F, 0.28F, 0.4F, 0.95F));
        sphereHeight = number(sphere, "height", 0.72F);
        sphereGap = number(sphere, "gap", 0.3F);
        sphereUnrest = Mth.clamp(number(sphere, "unrest", 0.06F), 0F, 0.3F);
        sphereSpin = number(sphere, "spin", 1.3F);

        JsonObject flight = object(json, "flight");
        wakeSpacing = Math.max(0.2F, number(flight, "wake_spacing", 0.8F));
        wakeTime = Math.max(0.05F, number(flight, "wake_time", 0.45F));
        trailTime = Math.max(0.02F, number(flight, "trail_time", 0.28F));

        JsonObject burst = object(json, "burst");
        blastSize = size(object(burst, "size"), new Size(0.5F, 1.1F, 1.6F, 3.6F));
        ballTime = Math.max(0.05F, number(burst, "ball_time", 0.42F));
        ringTime = Math.max(0.05F, number(burst, "ring_time", 0.62F));
        groundReach = Math.max(0F, number(burst, "ground_reach", 2.1F));
        groundTime = Math.max(0.05F, number(burst, "ground_time", 0.7F));
        streaks = Math.max(0, (int) number(burst, "streaks", 18));
        wisps = Math.max(0, (int) number(burst, "wisps", 8));
        wispTime = Math.max(0.05F, number(burst, "wisp_time", 0.75F));
        flashPull = Math.max(0F, number(burst, "flash_pull", 0.6F));
        scatter = Mth.clamp(number(burst, "scatter", 3.2F), 0F, 10F);
        blockedSize = Mth.clamp(number(burst, "blocked_size", 0.62F), 0.1F, 1.5F);
        blockedGap = number(burst, "blocked_gap", 0.3F);

        JsonObject miss = object(json, "miss");
        missPast = Math.max(0.1F, number(miss, "past", 4.5F));
        missSide = number(miss, "side", 0.35F);
        missUp = number(miss, "up", 0.2F);

        JsonObject shake = object(json, "shake");
        shakeAmplitude = Math.max(0F, number(shake, "amplitude", 1.25F));
        shakeDuration = Math.max(0.05F, number(shake, "duration", 0.5F));
        shakeFrequency = Math.max(1F, number(shake, "frequency", 14F));
        shakeFullRange = Math.max(0F, number(shake, "full_range", 10F));
        shakeMaxRange = Math.max(shakeFullRange + 1, number(shake, "max_range", 32F));

        JsonObject particles = object(json, "particles");
        particleSphere = locations(particles, "sphere");
        particleLaunch = locations(particles, "launch");
        particleTrail = locations(particles, "trail");
        particleBurst = locations(particles, "burst");
        particleScatter = locations(particles, "scatter");
        particleMiss = locations(particles, "miss");
    }

    static PulseStyle parse(JsonObject json) {
        return new PulseStyle(json);
    }

    /** A list of effect ids (or just one). */
    private static List<ResourceLocation> locations(JsonObject json, String key) {
        JsonElement element = json.get(key);
        List<ResourceLocation> list = new ArrayList<>();
        if (element != null && element.isJsonArray()) {
            for (JsonElement entry : element.getAsJsonArray()) {
                add(list, entry);
            }
        } else if (element != null) {
            add(list, element);
        }
        return List.copyOf(list);
    }

    private static void add(List<ResourceLocation> list, JsonElement entry) {
        ResourceLocation id = entry.isJsonPrimitive() ? ResourceLocation.tryParse(entry.getAsString()) : null;
        if (id != null && !id.getPath().isEmpty()) {
            list.add(id);
        }
    }

    private static JsonObject object(JsonObject json, String key) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
    }

    private static float number(JsonObject json, String key, float fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber() ? element.getAsFloat() : fallback;
    }

    private static float[] numbers(JsonObject json, String key, float[] fallback) {
        JsonElement element = json.get(key);
        if (element == null || !element.isJsonArray()) {
            return fallback;
        }
        List<Float> list = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isNumber()) {
                list.add(entry.getAsFloat());
            }
        }
        float[] values = new float[list.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = list.get(i);
        }
        return values;
    }

    private static String string(JsonObject json, String key, String fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : fallback;
    }

    private static Size size(JsonObject json, Size fallback) {
        float min = number(json, "min", fallback.min());
        return new Size(number(json, "scale", fallback.scale()), number(json, "add", fallback.add()),
                min, Math.max(min, number(json, "max", fallback.max())));
    }
}
