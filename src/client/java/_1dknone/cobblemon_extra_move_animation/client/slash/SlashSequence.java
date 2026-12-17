package _1dknone.cobblemon_extra_move_animation.client.slash;

import _1dknone.cobblemon_extra_move_animation.battle.MoveOutcome;
import _1dknone.cobblemon_extra_move_animation.client.clock.MoveClock;
import _1dknone.cobblemon_extra_move_animation.client.render.Body;
import _1dknone.cobblemon_extra_move_animation.client.shake.CameraShake;
import _1dknone.cobblemon_extra_move_animation.slash.SlashPayload;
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
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * One move's slashes in the world, from the moment their packet arrived. {@link SlashScene} says what they look
 * like; this keeps the time, finds out where everyone stands, hands the scene its buffers, and sets off what
 * happens along the way: the particles and the camera shake.
 *
 * <p>Time runs on a {@link MoveClock}, the same clock as the move's animations, so the blades fall on the frames
 * the Pokemon swing and flinch. Ahead of the animations by even 0.05 s, they would cut half of the user's rush.
 */
final class SlashSequence {
    private static final double SECONDS_PER_TICK = MoveClock.SECONDS_PER_TICK;
    /**
     * A particle effect set off now is seen this much later: after {@link MoveClock#SNOWSTORM}, what it emits sits
     * there for a tick and takes another to get to its first position, and this move's effects keep it hidden for
     * those two.
     */
    private static final double PARTICLE_LEAD = MoveClock.SNOWSTORM + 2 * SECONDS_PER_TICK;

    private final ClientLevel world;
    private final SlashStyle style;
    private final MoveOutcome outcome;
    private final int userId;
    private final int targetId;
    private final MoveClock clock = new MoveClock();
    private final SlashScene scene;
    private final RandomSource effects = RandomSource.create();
    private SlashStage stage;
    private boolean crossed;
    private boolean burst;
    private boolean shaken;
    private boolean broken;

    SlashSequence(ClientLevel world, SlashStyle style, SlashPayload payload) {
        this.world = world;
        this.style = style;
        this.outcome = payload.outcome();
        this.userId = payload.userId();
        this.targetId = payload.targetId();
        this.scene = new SlashScene(style, payload.seed());
    }

    /** Runs once per client tick; false once nothing is left of it (or the player changed world). */
    boolean tick(Minecraft client) {
        if (client.level != world) {
            return false;
        }
        clock.tick();
        double t = clock.now();
        if (!stage(1)) {
            return t <= style.end;
        }
        if (!crossed && clock.reached(style.crossing() - PARTICLE_LEAD)) {
            crossed = true;
            look(client, t);
            spawn(client, style.particleCross, scene.centre());
        }
        if (outcome == MoveOutcome.MISSED) {
            return t <= style.end;
        }
        if (!burst && clock.reached(style.impact - PARTICLE_LEAD)) {
            burst = true;
            look(client, t);
            spawn(client, outcome == MoveOutcome.HIT ? style.particleBurst : style.particleBlocked, scene.centre());
        }
        double shake = clock.until(style.impact);
        if (outcome == MoveOutcome.HIT && !shaken && shake >= 0) {
            shaken = true;
            CameraShake.start(shake, style.shakeAmplitude, style.shakeDuration, style.shakeFrequency, scene.centre(),
                    style.shakeFullRange, style.shakeMaxRange, effects.nextFloat() * 6F);
        }
        if (!broken && clock.reached((outcome == MoveOutcome.HIT ? style.breakUp : style.impact) - PARTICLE_LEAD)) {
            broken = true;
            look(client, t);
            for (int blade = 0; blade < style.cuts.length; blade++) {
                for (int i = 0; i < style.breakPoints; i++) {
                    double at = -0.9 + 1.8 * (i + effects.nextDouble()) / style.breakPoints;
                    spawn(client, style.particleBreak, scene.pointOf(blade, at));
                }
            }
        }
        return t <= style.end;
    }

    void render(PoseStack matrices, MultiBufferSource consumers, Vec3 camera, float tickDelta) {
        if (!stage(tickDelta)) {
            return;
        }
        scene.look(clock.seconds(tickDelta), camera);
        PoseStack.Pose pose = matrices.last();
        // solid first, so what lies behind it is hidden; then the see-through layers; and light on top of everything
        scene.shapes().begin(consumers.getBuffer(RenderType.entityCutoutNoCull(style.texture)), pose, camera);
        scene.drawSolid();
        for (int layer = 0; layer < scene.layers(); layer++) {
            // these two look the same, but changing from one to the other makes Minecraft draw what it has so far,
            // so every layer ends up on top of the last
            scene.shapes().begin(consumers.getBuffer(RenderType.entityTranslucentEmissive(style.texture, layer % 2 == 0)), pose, camera);
            scene.drawGlass(layer);
        }
        scene.shapes().begin(consumers.getBuffer(RenderType.eyes(style.texture)), pose, camera);
        scene.drawLight();
    }

    /** Turns the scene to this player's camera between frames, for the particles. */
    private void look(Minecraft client, double t) {
        scene.look(t, client.gameRenderer.getMainCamera().getPosition());
    }

    /**
     * Follows the two Pokemon until the first cut; from then on the cross stays where it was cut (and where they
     * stood, should one of them be gone by then). False while the user isn't there at all.
     */
    private boolean stage(float tickDelta) {
        if (stage != null && clock.now() >= style.cuts[0]) {
            return true;
        }
        Entity user = world.getEntity(userId);
        if (user == null) {
            return stage != null;
        }
        Entity target = targetId < 0 ? null : world.getEntity(targetId);
        Body from = Body.of(world, user, tickDelta);
        Body to = target != null ? Body.of(world, target, tickDelta) : stage == null ? null : stage.target;
        if (stage != null && stage.user.equals(from) && (to == null ? stage.target == null : to.equals(stage.target))) {
            return true;
        }
        float yaw = user instanceof LivingEntity living ? living.getVisualRotationYInDegrees() : user.getYRot();
        stage = new SlashStage(style, from, Vec3.directionFromRotation(0, yaw), to, outcome);
        scene.place(stage);
        return true;
    }

    private static void spawn(Minecraft client, List<ResourceLocation> particles, Vec3 at) {
        for (ResourceLocation effect : particles) {
            SpawnSnowstormParticleHandler.INSTANCE.handle(new SpawnSnowstormParticlePacket(effect, at), client);
        }
    }
}
