package _1dknone.cobblemon_extra_move_animation.client.pulse;

import _1dknone.cobblemon_extra_move_animation.client.shake.CameraShake;
import _1dknone.cobblemon_extra_move_animation.pulse.PulseOutcome;
import _1dknone.cobblemon_extra_move_animation.pulse.PulsePayload;
import com.cobblemon.mod.common.client.net.effect.SpawnSnowstormParticleHandler;
import com.cobblemon.mod.common.net.messages.client.effect.SpawnSnowstormParticlePacket;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.List;

/**
 * One pulse in the world, from the moment its packet arrived. Time runs on client ticks plus the frame's
 * partial tick, the same clock as the move's animations, so the sphere reaches the target on the frame it
 * reacts. {@link PulseScene} says what it looks like; this finds out where everyone stands, hands the scene
 * its buffers, and sets off what happens along the way: the particles and the camera shake.
 */
final class PulseSequence {
    private static final double SECONDS_PER_TICK = 0.05;
    /** How far below a Pokemon the ground is looked for (fliers hover above it). */
    private static final double MAX_DROP = 6;
    /** Emitters set off round one burst at most. */
    private static final int MAX_SCATTER = 12;

    private final ClientLevel world;
    private final PulseStyle style;
    private final PulseOutcome outcome;
    private final int userId;
    private final int targetId;
    private final PulseScene scene;
    private final RandomSource effects = RandomSource.create();
    private final float shakePhase;
    private PulseStage stage;
    private GroundMap userGround;
    private GroundMap burstGround;
    private boolean launched;
    private boolean burst;
    private boolean parted;
    private int ticks;

    PulseSequence(ClientLevel world, PulseStyle style, PulsePayload payload) {
        this.world = world;
        this.style = style;
        this.outcome = payload.outcome();
        this.userId = payload.userId();
        this.targetId = payload.targetId();
        this.scene = new PulseScene(style, payload.seed());
        this.shakePhase = effects.nextFloat() * 6F;
    }

    /** Runs once per client tick; false once nothing is left of it (or the player changed world). */
    boolean tick(Minecraft client) {
        if (client.level != world) {
            return false;
        }
        ticks++;
        double t = ticks * SECONDS_PER_TICK;
        if (!stage(1)) {
            return t <= style.end;
        }
        // a particle spawned now first shows on the next tick, so it goes where the sphere will be by then
        double next = t + SECONDS_PER_TICK;
        double size = scene.sphereSize(next);
        if (next < style.launch && size > 0.2) {
            spawn(client, style.particleSphere, scene.sphereAt(next).add(anyWay().scale(stage.radius * size)));
        }
        if (!launched && next >= style.launch) {
            launched = true;
            spawn(client, style.particleLaunch, stage.hold);
        }
        if (next > style.launch && next < scene.landed()) {
            Vec3 at = scene.sphereAt(next), last = scene.sphereAt(Math.max(style.launch, t));
            spawn(client, style.particleTrail, at.add(anyWay().scale(stage.radius * 0.6)));
            spawn(client, style.particleTrail, at.add(last).scale(0.5).add(anyWay().scale(stage.radius * 0.6)));
        }
        if (outcome == PulseOutcome.MISSED) {
            if (!parted && next >= scene.landed() - 0.06) {
                parted = true;
                spawn(client, style.particleMiss, scene.sphereAt(next));
            }
        } else if (!burst && next >= style.impact) {
            burst = true;
            spawn(client, style.particleBurst, stage.burst);
            scatter(client);
            if (outcome == PulseOutcome.HIT) {
                CameraShake.start(style.shakeAmplitude, style.shakeDuration, style.shakeFrequency, stage.burst,
                        style.shakeFullRange, style.shakeMaxRange, shakePhase);
            }
        }
        return t <= style.end;
    }

    void render(PoseStack matrices, MultiBufferSource consumers, Vec3 camera, float tickDelta) {
        if (!stage(tickDelta)) {
            return;
        }
        double t = (ticks + tickDelta) * SECONDS_PER_TICK;
        PoseStack.Pose pose = matrices.last();
        if (scene.sphereSize(t) > 0) {
            scene.shapes().begin(consumers.getBuffer(RenderType.entityCutoutNoCull(style.texture)), pose, camera);
            scene.drawSolid(t);
        }
        // everything see-through shares one buffer, which Minecraft draws from the furthest quad to the nearest
        scene.shapes().begin(consumers.getBuffer(RenderType.entityTranslucentEmissive(style.texture)), pose, camera);
        scene.drawGlow(t);
    }

    // ================================================================= where everyone stands
    /**
     * Follows the two Pokemon until the launch; from then on the pulse keeps to the line it was thrown along
     * (and to where they stood, should one of them be gone by then). False while the user isn't there at all.
     */
    private boolean stage(float tickDelta) {
        if (stage != null && ticks * SECONDS_PER_TICK >= style.launch) {
            return true;
        }
        Entity user = world.getEntity(userId);
        if (user == null) {
            return stage != null;
        }
        Entity target = targetId < 0 ? null : world.getEntity(targetId);
        PulseStage.Body from = body(user, tickDelta);
        PulseStage.Body to = target != null ? body(target, tickDelta) : stage == null ? null : stage.target;
        if (stage != null && stage.user.equals(from) && (to == null ? stage.target == null : to.equals(stage.target))) {
            return true;
        }
        float yaw = user instanceof LivingEntity living ? living.getVisualRotationYInDegrees() : user.getYRot();
        stage = new PulseStage(style, from, Vec3.directionFromRotation(0, yaw), to, outcome);
        userGround = around(userGround, from.feet().x, from.ground(), from.feet().z, from.width() * 0.5 + style.rippleReach + 0.3, true);
        double ground = to == null ? from.ground() : to.ground();
        burstGround = around(burstGround, stage.burst.x, ground, stage.burst.z, 0.4 + stage.blast * style.groundReach * 1.1,
                stage.burst.y - ground < stage.blast * 1.6);
        scene.place(stage, userGround, burstGround);
        return true;
    }

    /** The ground round a point: the map already made if it still fits, or else a new one, because making one isn't free. */
    private GroundMap around(GroundMap map, double x, double ground, double z, double reach, boolean near) {
        return map != null && map.fits(x, ground, z, reach, near) ? map : new GroundMap(x, ground, z, reach, near);
    }

    private PulseStage.Body body(Entity entity, float tickDelta) {
        Vec3 feet = entity.getPosition(tickDelta);
        double height = Math.max(0.3, entity.getBbHeight());
        return new PulseStage.Body(feet, Math.max(0.2, entity.getBbWidth()), height, ground(feet, height));
    }

    /** The ground (or water surface) under a Pokemon, which may be hovering. */
    private double ground(Vec3 feet, double height) {
        BlockHitResult hit = look(feet.x, feet.y + Math.min(0.5, height * 0.5), feet.z, MAX_DROP + 0.5);
        return hit == null ? feet.y : hit.getLocation().y;
    }

    /** The first surface straight down from a point, or null if there is none or the point is inside a block. */
    private BlockHitResult look(double x, double fromY, double z, double depth) {
        BlockHitResult hit = world.clip(new ClipContext(new Vec3(x, fromY, z), new Vec3(x, fromY - depth, z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS || hit.isInside() ? null : hit;
    }

    /** Sets off particles at points spread round the burst, so a big burst gets more of them, further apart. */
    private void scatter(Minecraft client) {
        int points = style.particleScatter.isEmpty() ? 0 : Math.min(MAX_SCATTER, (int) Math.round(style.scatter * stage.blast));
        double turn = effects.nextDouble() * 2 * Math.PI;
        for (int i = 0; i < points; i++) {
            double y = 0.9 - 1.2 * (i + 0.5) / points, angle = turn + 2.4 * i, flat = Math.sqrt(1 - y * y);
            double out = stage.blast * (0.35 + 0.45 * effects.nextDouble());
            Vec3 at = stage.burst.add(flat * Math.cos(angle) * out, y * out, flat * Math.sin(angle) * out);
            double ground = stage.target == null ? at.y : stage.target.ground() + 0.15;
            spawn(client, style.particleScatter, new Vec3(at.x, Math.max(at.y, ground), at.z));
        }
    }

    private Vec3 anyWay() {
        double y = 2 * effects.nextDouble() - 1, angle = effects.nextDouble() * 2 * Math.PI, flat = Math.sqrt(1 - y * y);
        return new Vec3(flat * Math.cos(angle), y, flat * Math.sin(angle));
    }

    private static void spawn(Minecraft client, List<ResourceLocation> particles, Vec3 at) {
        for (ResourceLocation effect : particles) {
            SpawnSnowstormParticleHandler.INSTANCE.handle(new SpawnSnowstormParticlePacket(effect, at), client);
        }
    }

    /**
     * The lie of the land round a point, felt out once: its height along a wheel of spokes, so a ring can run
     * over steps and slopes, and where it can't follow (a cliff, a wall, open air) the ring is left out.
     */
    private final class GroundMap implements PulseShapes.Ground {
        private static final int SPOKES = 36;
        /** Blocks between two points of a spoke: half a block, so a ring is up a step soon after it meets it. */
        private static final double SPACING = 0.5;
        private static final int MAX_STEPS = 16;
        /** The ring climbs or drops this much at most from where it set out. */
        private static final double MAX_STEP = 1.1;
        /** Blocks its middle or its reach may be off before it no longer fits. */
        private static final double SLACK = 0.2;

        private final double x;
        private final double middle;
        private final double z;
        private final double reach;
        private final boolean near;
        private final int steps;
        private final double[][] heights;
        private final double[][] open;

        /** {@code near}: whether the middle is close enough to the ground for a ring to run over it at all. */
        GroundMap(double x, double ground, double z, double reach, boolean near) {
            this.x = x;
            this.middle = ground;
            this.z = z;
            this.reach = reach;
            this.near = near;
            steps = Math.min(MAX_STEPS, (int) Math.ceil(reach / SPACING));
            heights = new double[SPOKES][steps + 1];
            open = new double[SPOKES][steps + 1];
            boolean any = near && look(x, ground + 0.3, z, 0.6) != null;
            for (int spoke = 0; spoke < SPOKES; spoke++) {
                double angle = 2 * Math.PI * spoke / SPOKES;
                heights[spoke][0] = ground;
                open[spoke][0] = any ? 1 : 0;
                for (int step = 1; step <= steps; step++) {
                    double out = reach * step / steps;
                    double from = heights[spoke][step - 1];
                    BlockHitResult hit = any ? look(x + Math.cos(angle) * out, ground + MAX_STEP, z + Math.sin(angle) * out, 2 * MAX_STEP) : null;
                    heights[spoke][step] = hit == null ? from : hit.getLocation().y;
                    open[spoke][step] = hit == null ? 0 : 1;
                }
            }
        }

        /** Measured from where the map was made, so even a slow walk away from there counts. */
        boolean fits(double x, double ground, double z, double reach, boolean near) {
            return near == this.near && Math.abs(x - this.x) < SLACK && Math.abs(ground - middle) < SLACK
                    && Math.abs(z - this.z) < SLACK && Math.abs(reach - this.reach) < SLACK;
        }

        @Override
        public double height(double angle, double distance) {
            return distance <= 0 ? middle : read(heights, angle, distance);
        }

        @Override
        public double open(double angle, double distance) {
            return read(open, angle, distance);
        }

        private double read(double[][] map, double angle, double distance) {
            double spoke = angle / (2 * Math.PI) * SPOKES;
            spoke -= Math.floor(spoke / SPOKES) * SPOKES;
            double step = Math.min(steps, Math.max(0, distance / reach * steps));
            int s0 = (int) spoke % SPOKES, s1 = (s0 + 1) % SPOKES;
            int d0 = Math.min(steps - 1, (int) step);
            double fs = spoke - Math.floor(spoke), fd = step - d0;
            double inner = map[s0][d0] + (map[s1][d0] - map[s0][d0]) * fs;
            double outer = map[s0][d0 + 1] + (map[s1][d0 + 1] - map[s0][d0 + 1]) * fs;
            return inner + (outer - inner) * fd;
        }
    }
}
