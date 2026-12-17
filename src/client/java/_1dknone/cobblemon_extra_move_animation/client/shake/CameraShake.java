package _1dknone.cobblemon_extra_move_animation.client.shake;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Short camera shakes from heavy hits (Stone Edge's spikes striking): a few degrees of jitter added to the
 * camera's angles, fading out over a fraction of a second. Only the view shakes; where the player looks,
 * aims and walks is untouched.
 *
 * <p>The shake is weaker the further the camera is from the hit and is scaled by Minecraft's own
 * "Damage Tilt" accessibility slider, so a player who turned camera shake off there doesn't get it here
 * either. Each loader applies {@link #angles} where it sets up the camera (a mixin on Fabric, NeoForge's
 * camera-angle event).
 */
public final class CameraShake {
    private static final List<Shake> SHAKES = new ArrayList<>();
    private static final float[] ANGLES = new float[2];
    /** Client ticks while the game isn't paused: the shakes' clock. */
    private static long ticks;

    private CameraShake() {
    }

    private record Shake(double start, float amplitude, float duration, float frequency, float phase) {
    }

    /** Starts a shake now: the client tick that is running counts as its first. */
    public static void start(float amplitude, float duration, float frequency, Vec3 source, float fullRange, float maxRange, float phase) {
        start(-0.05, amplitude, duration, frequency, source, fullRange, maxRange, phase);
    }

    /**
     * Starts a shake on an exact moment, for a hit that falls between two ticks.
     *
     * @param delay     seconds from the end of the client tick that is running until it starts
     * @param amplitude degrees at its strongest, for a camera within {@code fullRange} blocks of {@code source}
     * @param duration  seconds until it has died away
     * @param frequency roughly how many times a second the view swings
     * @param maxRange  no shake for a camera this far from {@code source}
     */
    public static void start(double delay, float amplitude, float duration, float frequency, Vec3 source, float fullRange, float maxRange, float phase) {
        Minecraft client = Minecraft.getInstance();
        Camera camera = client.gameRenderer.getMainCamera();
        double distance = camera.isInitialized() ? camera.getPosition().distanceTo(source) : 0;
        double reach = distance <= fullRange ? 1 : distance >= maxRange ? 0 : 1 - (distance - fullRange) / (maxRange - fullRange);
        float strength = (float) (amplitude * reach * client.options.damageTiltStrength().get());
        if (strength < 0.01F || duration <= 0) {
            return;
        }
        SHAKES.add(new Shake(ticks + 1 + delay * 20, strength, duration, frequency, phase));
    }

    /** Runs at the end of every client tick. */
    public static void tick(Minecraft client) {
        if (SHAKES.isEmpty() || client.isPaused()) {
            return;
        }
        ticks++;
        SHAKES.removeIf(shake -> (ticks - shake.start) / 20F > shake.duration);
    }

    /**
     * Yaw and pitch (degrees) to add to the camera this frame, or null when nothing is shaking.
     * The array is reused: read it before the next call.
     */
    public static float[] angles(float partialTick) {
        if (SHAKES.isEmpty()) {
            return null;
        }
        float yaw = 0, pitch = 0;
        for (Shake shake : SHAKES) {
            float t = (float) (ticks - shake.start + partialTick) / 20F;
            if (t < 0 || t > shake.duration) {
                continue;
            }
            // a hard kick that dies away
            float attack = Math.min(t / 0.035F, 1F);
            float fade = 1 - t / shake.duration;
            float strength = shake.amplitude * attack * fade * fade;
            double w = 2 * Math.PI * shake.frequency * t;
            yaw += strength * (float) (0.65 * Math.sin(w + shake.phase) + 0.35 * Math.sin(1.73 * w + 2.1 + shake.phase));
            pitch += strength * 0.85F * (float) (0.6 * Math.sin(1.21 * w + 4.2 + shake.phase) + 0.4 * Math.sin(2.37 * w + 0.7));
        }
        ANGLES[0] = yaw;
        ANGLES[1] = pitch;
        return ANGLES;
    }

    /** Stops every shake, e.g. when the player leaves the world. */
    public static void clear() {
        SHAKES.clear();
    }
}
