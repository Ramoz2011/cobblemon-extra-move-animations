package _1dknone.cobblemon_extra_move_animation.client.spike;

import _1dknone.cobblemon_extra_move_animation.client.clock.MoveClock;
import _1dknone.cobblemon_extra_move_animation.client.shake.CameraShake;
import _1dknone.cobblemon_extra_move_animation.spike.SpikePayload;
import com.cobblemon.mod.common.client.net.effect.SpawnSnowstormParticleHandler;
import com.cobblemon.mod.common.net.messages.client.effect.SpawnSnowstormParticlePacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * One Stone Edge, from the moment its packet arrived. Time runs on a {@link MoveClock}, the same clock as the
 * move's animations, so the spikes reach the target on the frame it reacts.
 *
 * <ol>
 *   <li>Gathering: pebbles rise out of the ground round the user and hang there, trembling; when the
 *       user slams the ground they drop back into it.</li>
 *   <li>Eruption: a ring of jagged spikes bursts out of the ground round the target, one after another,
 *       the ground tearing open round each.</li>
 *   <li>Strike: the biggest spikes thrust up from behind and beside the target, slanted so their tips
 *       meet at its body. On a hit the camera shakes and stone chips off their tips; on a miss (or
 *       Protect) they stop short.</li>
 *   <li>Crumbling: each spike breaks into chunks that tumble down and sink away while it sinks back
 *       into the ground.</li>
 * </ol>
 * Everything is placed from the Pokemon's positions and hitboxes and laid out from the packet's seed, so
 * every player sees the same rocks. The rocks wear the textures of real stone blocks (from the player's
 * resource packs).
 */
final class SpikeSequence {
    /** How far below a Pokemon the ground is looked for (fliers hover above it). */
    private static final double MAX_DROP = 6;
    /** A rock whose ground is this much higher or lower than the ground under its Pokemon is left out (a cliff, a ledge). */
    private static final double MAX_STEP = 1.5;
    /**
     * Lifts the torn ground off the ground so it doesn't flicker against it (a hair more for each spike, so two
     * patches that overlap don't flicker against each other).
     */
    private static final double SCAR_LIFT = 0.012;
    /** How long the torn ground takes to fade once its spike has sunk back. */
    private static final float SCAR_FADE = 0.5F;
    /** Points round the ragged edge of a patch of torn ground. */
    private static final int SCAR_POINTS = 9;
    private static final double SECONDS_PER_TICK = MoveClock.SECONDS_PER_TICK;

    private final ClientLevel world;
    private final SpikeStyle style;
    private final boolean hit;
    private final RandomSource random;
    private final RandomSource effects = RandomSource.create();
    private final MoveClock clock = new MoveClock();
    private final List<Spike> spikes = new ArrayList<>();
    private final List<Chunk> chunks = new ArrayList<>();
    private final List<Strike> strikes = new ArrayList<>();
    /** Where this move's strike bursts went off, so bursts crowding one small target share one set of particles. */
    private final List<Vec3> bursts = new ArrayList<>(4);
    private final Rock.Placement placement = new Rock.Placement();
    private final Vector3f vector = new Vector3f();
    private Vec3 targetCentre;
    private Vec3 userFeet;
    private boolean rumbled;
    private boolean struck;
    private boolean released;

    SpikeSequence(ClientLevel world, SpikeStyle style, SpikePayload payload) {
        this.world = world;
        this.style = style;
        this.hit = payload.hit();
        this.random = RandomSource.create(payload.seed());
        Entity user = world.getEntity(payload.userId());
        Entity target = payload.targetId() < 0 ? null : world.getEntity(payload.targetId());
        if (user != null) {
            layOutPebbles(user);
        }
        if (target != null) {
            layOutSpikes(user, target);
        }
    }

    /** Runs once per client tick; false once everything has crumbled away (or the player changed world). */
    boolean tick(Minecraft client) {
        if (client.level != world) {
            return false;
        }
        clock.tick();
        float t = (float) clock.now();
        if (!released && clock.reached(style.release)) {
            released = true;
            for (Chunk chunk : chunks) {
                chunk.release();
            }
        }
        double rumble = clock.until(style.erupt);
        if (!rumbled && rumble >= 0 && targetCentre != null) {
            rumbled = true;
            CameraShake.start(rumble, style.rumbleAmplitude, style.rumbleDuration, style.shakeFrequency * 1.4F, targetCentre,
                    style.shakeFullRange, style.shakeMaxRange, random.nextFloat() * 6F);
        }
        // What an event sets off shows up later the further it has to go: Cobblemon's particles most, Minecraft's
        // less, the rocks drawn here at once. So each is set off that much early, and all of it shows on the moment.
        for (Spike spike : spikes) {
            if (!spike.eruptDust && clock.reached(spike.riseStart - MoveClock.SNOWSTORM)) {
                spike.eruptDust = true;
                eruptDust(client, spike);
            }
            if (!spike.erupted && clock.reached(spike.riseStart - MoveClock.VANILLA)) {
                spike.erupted = true;
                eruptDebris(spike);
            }
            if (!spike.crumbleDust && clock.reached(spike.crumbleStart - MoveClock.SNOWSTORM)) {
                spike.crumbleDust = true;
                crumbleDust(client, spike);
            }
            if (!spike.crumbleDebris && clock.reached(spike.crumbleStart - MoveClock.VANILLA)) {
                spike.crumbleDebris = true;
                crumbleDebris(spike);
            }
            if (!spike.crumbled && clock.reached(spike.crumbleStart)) {
                spike.crumbled = true;
                crumble(spike);
            }
        }
        double shake = clock.until(style.impact);
        if (!struck && shake >= 0 && targetCentre != null) {
            struck = true;
            if (hit) {
                CameraShake.start(shake, style.shakeAmplitude, style.shakeDuration, style.shakeFrequency, targetCentre,
                        style.shakeFullRange, style.shakeMaxRange, random.nextFloat() * 6F);
            }
        }
        if (hit) {
            for (Strike strike : strikes) {
                if (!strike.burst && clock.reached(strike.arrive - MoveClock.SNOWSTORM)) {
                    strike.burst = true;
                    strikeBurst(client, strike);
                }
                if (!strike.debris && clock.reached(strike.arrive - MoveClock.VANILLA)) {
                    strike.debris = true;
                    strikeDebris(strike);
                }
                if (!strike.done && clock.reached(strike.arrive)) {
                    strike.done = true;
                    strikeChips(strike);
                }
            }
        }
        for (Chunk chunk : chunks) {
            chunk.tick(this, t);
        }
        chunks.removeIf(chunk -> chunk.gone);
        // a chunk that somehow never comes to rest is not kept forever
        return t <= style.end || !chunks.isEmpty() && t <= style.end + 3;
    }

    void render(PoseStack matrices, MultiBufferSource consumers, Vec3 camera, float tickDelta) {
        float t = (float) clock.seconds(tickDelta);
        VertexConsumer buffer = consumers.getBuffer(RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose pose = matrices.last();
        Rock.Placement at = placement;
        at.upBias = style.lightingUpBias;
        for (Spike spike : spikes) {
            float extension = spike.extension(t, style);
            if (extension <= 0) {
                continue;
            }
            float shift = (extension - 1) * spike.length * 1.05F;
            at.rotation.set(spike.rotation);
            at.x = spike.x + spike.axisX * shift;
            at.y = spike.ground + spike.axisY * shift;
            at.z = spike.z + spike.axisZ * shift;
            at.scale = spike.scale(t, style);
            at.clipY = spike.ground;
            at.sprite = spike.stone.sprite;
            at.red = spike.stone.tint[0];
            at.green = spike.stone.tint[1];
            at.blue = spike.stone.tint[2];
            at.light = spike.light;
            at.footHeight = style.footHeight;
            at.footShade = style.footShade;
            spike.rock.draw(buffer, pose, camera, at);
        }
        for (Chunk chunk : chunks) {
            chunk.draw(this, buffer, pose, camera, tickDelta, t);
        }
        // the ground torn open round the spikes fades out towards its edges, so it goes in a see-through layer
        VertexConsumer translucent = null;
        for (Spike spike : spikes) {
            if (spike.scar != null) {
                if (translucent == null) {
                    translucent = consumers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
                }
                drawScar(translucent, pose, camera, spike, t);
            }
        }
    }

    // ================================================================= layout
    /** Pebbles that rise out of the ground round the user while it gathers its strength. */
    private void layOutPebbles(Entity user) {
        Vec3 feet = user.position();
        userFeet = feet;
        Ground ground = ground(feet.x, feet.y + Math.min(0.5, user.getBbHeight() * 0.5), feet.z, feet.y);
        if (!ground.found()) {
            return;
        }
        float body = user.getBbWidth() * 0.5F;
        for (int i = 0; i < style.pebbles; i++) {
            double angle = (i + random.nextFloat() * 0.8) * 2 * Math.PI / Math.max(1, style.pebbles);
            double distance = body + lerp(style.pebbleGapMin, style.pebbleGapMax, random.nextFloat());
            double px = feet.x + Math.cos(angle) * distance;
            double pz = feet.z + Math.sin(angle) * distance;
            float size = lerp(style.pebbleSizeMin, style.pebbleSizeMax, random.nextFloat());
            Stone stone = stone();
            Chunk pebble = new Chunk(Rock.chunk(random, size, style.texelBlocks), stone, size, px, ground.y - size, pz, ground.y,
                    light(px, ground.y, pz));
            pebble.pebble = true;
            pebble.appear = style.gather + random.nextFloat() * 0.12F;
            pebble.hover = lerp(style.hoverMin, style.hoverMax, random.nextFloat()) + 0.1F * user.getBbHeight() * random.nextFloat();
            pebble.phase = random.nextFloat() * 6.28F;
            pebble.spin(random);
            chunks.add(pebble);
        }
    }

    private void layOutSpikes(Entity user, Entity target) {
        Vec3 feet = target.position();
        float halfWidth = Math.max(0.15F, target.getBbWidth() * 0.5F);
        float height = Math.max(0.3F, target.getBbHeight());
        Ground under = ground(feet.x, feet.y + Math.min(0.5, height * 0.5), feet.z, feet.y);
        if (!under.found()) {
            return;   // nothing for spikes to come out of (high in the air, over the void)
        }
        double centreY = feet.y + height * 0.5;
        targetCentre = new Vec3(feet.x, centreY, feet.z);

        // "front" points from the target to the user: the big spikes keep out of that side
        double fx, fz;
        if (user != null && user.position().distanceToSqr(feet) > 1.0E-4) {
            fx = user.getX() - feet.x;
            fz = user.getZ() - feet.z;
        } else {
            float yaw = target instanceof LivingEntity living ? living.yBodyRot : target.getYRot();
            Vec3 look = Vec3.directionFromRotation(0, yaw);
            fx = look.x;
            fz = look.z;
        }
        double length = Math.sqrt(fx * fx + fz * fz);
        fx /= length;
        fz /= length;
        double userClear = user == null ? 0 : user.getBbWidth() * 0.5 + 0.3;

        // ---- the big spikes: from the sides and behind the target, slanted in at its body. The two
        // nearest the user stand at its flanks, where the player (behind the user) sees them whole.
        int strikeCount = style.strikeCount;
        double clear = Math.toRadians(style.strikeClearAngle);
        double span = 2 * Math.PI - 2 * clear;
        double aimHeight = feet.y + height * style.strikeAimHeight;
        double[] strikeAngles = new double[strikeCount];
        for (int i = 0; i < strikeCount; i++) {
            double angle = clear + (i + 0.5 + (random.nextFloat() - 0.5) * 0.5) * span / strikeCount;
            strikeAngles[i] = angle;
            double dx = fx * Math.cos(angle) - fz * Math.sin(angle);
            double dz = fx * Math.sin(angle) + fz * Math.cos(angle);
            double out = halfWidth * (1 + style.strikeGapWidth) + style.strikeGap + random.nextFloat() * style.strikeSpread;
            Ground ground = ground(feet.x + dx * out, under.y + 1.2, feet.z + dz * out, under.y);
            double rise = aimHeight - ground.y;
            double elevation = Math.atan2(rise, out);
            double min = Math.toRadians(style.strikeMinElevation), max = Math.toRadians(style.strikeMaxElevation);
            double aimY = aimHeight;
            if (elevation > max) {
                // a tall or high target: stand the spike further out so it still slants
                out = Math.max(out, rise / Math.tan(max));
                ground = ground(feet.x + dx * out, under.y + 1.2, feet.z + dz * out, under.y);
                elevation = Math.atan2(aimHeight - ground.y, out);
            } else if (elevation < min) {
                // a small target: aim a little higher, the tips meet just over its body
                elevation = min;
                aimY = ground.y + out * Math.tan(min);
            }
            double bx = feet.x + dx * out, bz = feet.z + dz * out;
            if (!ground.near(under.y()) || userFeet != null && Math.hypot(bx - userFeet.x, bz - userFeet.z) < userClear) {
                continue;
            }
            double reach = Math.hypot(out, aimY - ground.y);
            double stop = hit ? style.tipInset * halfWidth : halfWidth + style.missShort;
            float spikeLength = (float) Math.min(Math.max(0.4, reach - stop), style.strikeMaxLength);
            float radius = clamp(style.strikeThickness * spikeLength, style.strikeMinRadius, style.strikeMaxRadius);
            float axisX = (float) (-dx * Math.cos(elevation)), axisY = (float) Math.sin(elevation), axisZ = (float) (-dz * Math.cos(elevation));
            float arrive = style.impact + i * style.thrustStep;
            Spike big = new Spike(Rock.spike(random, spikeLength, radius, style.texelBlocks), stone(), bx, ground, bz,
                    axisX, axisY, axisZ, random.nextFloat() * 6.2832F, spikeLength, radius, true);
            big.riseStart = arrive - style.thrustRise;
            big.riseTime = style.thrustRise;
            big.crumbleStart = style.crumble + i * style.crumbleStep;
            big.light = light(bx, ground.y, bz);
            addScar(big, dx, dz, true);
            spikes.add(big);
            // where it goes into the target's body (its hitbox), or its tip if it stops short of that; the
            // burst goes a little further out down the spike, where the body doesn't hide it
            float contact = (float) Math.min(spikeLength, Math.max(0, out - halfWidth) / Math.cos(elevation));
            float burst = Math.max(spikeLength * 0.25F, contact - style.burstMargin - style.burstMarginWidth * halfWidth);
            strikes.add(new Strike(big, arrive, burst));

            if (style.spur > 0) {
                // a smaller spur breaking out beside it, leaning away
                double side = random.nextBoolean() ? 1 : -1;
                double sx = bx + dx * radius * 0.9 - dz * radius * 0.6 * side;
                double sz = bz + dz * radius * 0.9 + dx * radius * 0.6 * side;
                Ground spurGround = ground(sx, ground.y + 1, sz, ground.y);
                if (!spurGround.near(under.y())) {
                    continue;
                }
                float spurLength = spikeLength * style.spur * (0.8F + 0.4F * random.nextFloat());
                double lean = Math.toRadians(18 + 14 * random.nextFloat());
                float sax = (float) ((dx - dz * 0.4 * side) * Math.sin(lean)), say = (float) Math.cos(lean), saz = (float) ((dz + dx * 0.4 * side) * Math.sin(lean));
                Spike spur = new Spike(Rock.spike(random, spurLength, radius * 0.62F, style.texelBlocks), big.stone, sx, spurGround, sz,
                        sax, say, saz, random.nextFloat() * 6.2832F, spurLength, radius * 0.62F, false);
                spur.riseStart = big.riseStart + 0.02F;
                spur.riseTime = style.eruptRise;
                spur.crumbleStart = big.crumbleStart + 0.015F;
                spur.light = light(sx, spurGround.y, sz);
                spikes.add(spur);
            }
        }

        // ---- the ring: a crown of smaller spikes all round the target, leaning out
        int ringCount = style.ringCount;
        double start = random.nextFloat() * 2 * Math.PI;
        for (int i = 0; i < ringCount; i++) {
            double angle = clearOf(start + (i + (random.nextFloat() - 0.5) * 0.6) * 2 * Math.PI / ringCount, strikeAngles);
            double dx = fx * Math.cos(angle) - fz * Math.sin(angle);
            double dz = fx * Math.sin(angle) + fz * Math.cos(angle);
            double out = halfWidth + style.ringGap + random.nextFloat() * style.ringSpread;
            double bx = feet.x + dx * out, bz = feet.z + dz * out;
            if (userFeet != null && Math.hypot(bx - userFeet.x, bz - userFeet.z) < userClear) {
                continue;
            }
            Ground ground = ground(bx, under.y + 1.2, bz, under.y);
            if (!ground.near(under.y())) {
                continue;
            }
            float tall = style.ringHeight.of(height) * lerp(style.ringVaryMin, style.ringVaryMax, random.nextFloat());
            if (Math.cos(angle) > 0.7) {
                tall *= style.ringFrontCut;   // between the target and the user: keep the view clear
            }
            float radius = tall * style.ringThickness * (0.8F + 0.4F * random.nextFloat());
            double lean = Math.toRadians(style.ringLean * (0.5F + random.nextFloat()));
            double sideways = Math.toRadians((random.nextFloat() - 0.5F) * 12);
            float ax = (float) (dx * Math.sin(lean) - dz * Math.sin(sideways));
            float az = (float) (dz * Math.sin(lean) + dx * Math.sin(sideways));
            float ay = (float) Math.cos(lean);
            Spike spike = new Spike(Rock.spike(random, tall, radius, style.texelBlocks), stone(), bx, ground, bz,
                    ax, ay, az, random.nextFloat() * 6.2832F, tall, radius, false);
            spike.order = angleFrom(angle);
            spike.light = light(bx, ground.y, bz);
            addScar(spike, dx, dz, false);
            spikes.add(spike);
        }
        // the ring comes up in a sweep round the target, then crumbles after the big spikes in the same order
        List<Spike> ring = new ArrayList<>();
        for (Spike spike : spikes) {
            if (!spike.big && spike.riseTime == 0) {
                ring.add(spike);
            }
        }
        ring.sort((a, b) -> Double.compare(a.order, b.order));
        for (int i = 0; i < ring.size(); i++) {
            Spike spike = ring.get(i);
            spike.riseStart = style.erupt + i * style.eruptStep;
            spike.riseTime = style.eruptRise;
            spike.crumbleStart = style.crumble + (strikeCount + i) * style.crumbleStep;
        }
    }

    /** Half the angle round the target kept free either side of a big spike, so no spike of the ring grows into it. */
    private static final double STRIKE_LANE = Math.toRadians(14);

    /** Moves an angle of the ring out of the lanes the big spikes come in along. */
    private static double clearOf(double angle, double[] strikeAngles) {
        for (double strike : strikeAngles) {
            double off = Math.atan2(Math.sin(angle - strike), Math.cos(angle - strike));
            if (Math.abs(off) < STRIKE_LANE) {
                return strike + (off < 0 ? -STRIKE_LANE : STRIKE_LANE);
            }
        }
        return angle;
    }

    /** 0..2pi going round from just left of the user's side, so the sweep starts where the player looks. */
    private static double angleFrom(double angle) {
        double a = (angle - 0.6) % (2 * Math.PI);
        return a < 0 ? a + 2 * Math.PI : a;
    }

    /**
     * The ground torn open round a spike's foot (solid ground only: on water the spike just splashes). It keeps
     * to the ground the spike stands on, pulled in where that ends (a ledge, a step, a wall). The world is only
     * looked at, never asked for random numbers, so every player's layout stays the same.
     */
    private void addScar(Spike spike, double outX, double outZ, boolean big) {
        if (!spike.solidGround || style.scarAlpha <= 0 || style.scarRadius <= 0) {
            return;
        }
        double y = spike.ground;
        float inner = spike.radius * 1.05F + 0.03F;
        float reach = Math.max(inner + 0.1F, spike.radius * style.scarRadius + 0.12F);
        float[] dirX = new float[SCAR_POINTS], dirZ = new float[SCAR_POINTS], mid = new float[SCAR_POINTS], rim = new float[SCAR_POINTS];
        double turn = random.nextFloat() * 2 * Math.PI;
        for (int i = 0; i < SCAR_POINTS; i++) {
            double a = turn + (i + (random.nextFloat() - 0.5F) * 0.6F) * 2 * Math.PI / SCAR_POINTS;
            dirX[i] = (float) Math.cos(a);
            dirZ[i] = (float) Math.sin(a);
            float r = reach * (0.7F + 0.55F * random.nextFloat());
            float m = inner + (r - inner) * 0.45F;
            if (!level(spike.x + dirX[i] * r, spike.z + dirZ[i] * r, y)) {
                r = m;
                if (!level(spike.x + dirX[i] * r, spike.z + dirZ[i] * r, y)) {
                    r = m = inner;
                }
            }
            mid[i] = m;
            rim[i] = r;
        }
        // cracks running off it, out from the target
        Crack[] cracks = new Crack[style.crackLength > 0 ? style.cracks + (big ? 1 : 0) : 0];
        int made = 0;
        double base = Math.atan2(outZ, outX);
        for (int c = 0; c < cracks.length; c++) {
            double angle = base + (c - (cracks.length - 1) / 2.0) * (big ? 1.3 : 1.7) + (random.nextFloat() - 0.5) * 0.6;
            float length = style.crackLength * (0.7F + 0.6F * random.nextFloat()) * (big ? 1.3F : 1F) * (0.7F + spike.radius * 1.2F);
            float width = style.crackWidth * (0.8F + 0.4F * random.nextFloat()) * (big ? 1.25F : 1F);
            Crack crack = new Crack(spike.x, spike.z, angle, length, width, inner * 0.9F, random);
            int keep = 1;
            while (keep < crack.x.length && level(crack.x[keep], crack.z[keep], y)) {
                keep++;
            }
            if (keep >= 2) {
                crack.points = keep;
                cracks[made++] = crack;
            }
        }
        spike.scar = new Scar(y + SCAR_LIFT + 0.003 * (spikes.size() % 4), inner, dirX, dirZ, mid, rim, Arrays.copyOf(cracks, made));
    }

    /** Whether the ground at a point is level with {@code y}, so torn ground can lie flat on it there. */
    private boolean level(double x, double z, double y) {
        BlockHitResult hit = world.clip(new ClipContext(new Vec3(x, y + 0.25, z), new Vec3(x, y - 0.25, z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() != HitResult.Type.MISS && !hit.isInside() && Math.abs(hit.getLocation().y - y) < 0.03;
    }

    private Stone stone() {
        float total = 0;
        for (SpikeStyle.Stone stone : style.stones) {
            total += stone.weight();
        }
        float pick = random.nextFloat() * total;
        SpikeStyle.Stone chosen = style.stones.get(style.stones.size() - 1);
        for (SpikeStyle.Stone stone : style.stones) {
            pick -= stone.weight();
            if (pick <= 0) {
                chosen = stone;
                break;
            }
        }
        BlockState state = BuiltInRegistries.BLOCK.get(chosen.block()).defaultBlockState();
        if (state.isAir()) {
            state = BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace("stone")).defaultBlockState();
        }
        TextureAtlasSprite sprite = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
        // each rock a little lighter or darker than the next
        float vary = 0.9F + 0.14F * random.nextFloat();
        float[] tint = {chosen.tint()[0] * vary, chosen.tint()[1] * vary, chosen.tint()[2] * vary};
        return new Stone(state, sprite, tint);
    }

    // ================================================================= events
    /** The dust a spike throws up as it breaks out of the ground. */
    private void eruptDust(Minecraft client, Spike spike) {
        ResourceLocation dust = spike.big ? style.particleEruptBig : style.particleErupt;
        if (dust != null) {
            spawn(client, dust, new Vec3(spike.x, spike.ground, spike.z));
        }
    }

    /** Bits of rock and of the ground a spike breaks through. */
    private void eruptDebris(Spike spike) {
        Vec3 base = new Vec3(spike.x, spike.ground, spike.z);
        int debris = spike.big ? style.debrisEruptBig : style.debrisErupt;
        blockParticles(spike.stone.state, base, debris, spike.radius, spike.axisX * 0.6, 1.0, spike.axisZ * 0.6);
        if (spike.solidGround) {
            // bits of the ground it breaks through (Minecraft's block particles keep low and short-lived)
            int bits = spike.big ? style.groundBitsBig : style.groundBits;
            blockParticles(spike.groundState, base, bits, spike.radius * 1.2, 0, 0.6, 0);
        }
    }

    /** Dust off a spike as it starts to crumble. */
    private void crumbleDust(Minecraft client, Spike spike) {
        if (style.particleCrumble != null) {
            spawn(client, style.particleCrumble, new Vec3(spike.x, spike.ground, spike.z));
        }
    }

    /** Grit off a spike as it starts to crumble. */
    private void crumbleDebris(Spike spike) {
        blockParticles(spike.stone.state, new Vec3(spike.x + spike.axisX * spike.length * 0.3, spike.ground + spike.axisY * spike.length * 0.3,
                spike.z + spike.axisZ * spike.length * 0.3), style.debrisCrumble, spike.radius, 0, 0.6, 0);
    }

    /** The spike breaks into chunks along its length, which tumble off it while it sinks into the ground. */
    private void crumble(Spike spike) {
        int count = Math.min(style.maxChunks, Math.max(1, Math.round(style.chunksPerBlock * spike.length)));
        // out from the spike, away from the target
        double ox = spike.x - (targetCentre == null ? spike.x : targetCentre.x);
        double oz = spike.z - (targetCentre == null ? spike.z : targetCentre.z);
        double out = Math.hypot(ox, oz);
        if (out < 1.0E-3) {
            ox = 1;
            oz = 0;
            out = 1;
        }
        ox /= out;
        oz /= out;
        for (int c = 0; c < count; c++) {
            float f = (c + 0.35F + 0.3F * random.nextFloat()) / count * 0.85F;
            double along = f * spike.length;
            double px = spike.x + spike.axisX * along, py = spike.ground + spike.axisY * along, pz = spike.z + spike.axisZ * along;
            if (py < spike.ground + 0.05) {
                continue;
            }
            float local = spike.radius * (float) Math.pow(1 - f, 0.9);
            float size = clamp(local * (1.5F + 0.6F * random.nextFloat()), 0.06F, 0.42F);
            Chunk chunk = new Chunk(Rock.chunk(random, size, style.texelBlocks), spike.stone, size, px, py, pz, spike.ground, spike.light);
            double speed = 0.5 + 1.2 * random.nextFloat();
            double sideways = (random.nextFloat() - 0.5) * 1.4;
            chunk.vx = (ox - oz * sideways) * speed;
            chunk.vz = (oz + ox * sideways) * speed;
            chunk.vy = 0.6 + 1.6 * random.nextFloat();
            chunk.spin(random);
            chunk.restFor = style.chunkRest * (0.6F + 0.8F * random.nextFloat());
            chunks.add(chunk);
        }
    }

    /**
     * A big spike hits: a burst where it goes into the target's body, unless another one already went off right
     * there. The burst and the grit and chips flying back off the spike (below) all start at that point, not at
     * the tip, which is out of sight inside the body.
     */
    private void strikeBurst(Minecraft client, Strike strike) {
        Vec3 at = strike.point();
        for (Vec3 burst : bursts) {
            if (burst.distanceToSqr(at) < style.burstSpacing * style.burstSpacing) {
                return;
            }
        }
        bursts.add(at);
        burst(client, at);
    }

    /** Grit off the spike: the rock itself always breaks. */
    private void strikeDebris(Strike strike) {
        Spike spike = strike.spike;
        int debris = strikes.isEmpty() ? 0 : Math.max(1, style.debrisImpact / strikes.size());
        blockParticles(spike.stone.state, strike.point(), debris, 0.15, -spike.axisX, 0.8, -spike.axisZ);
    }

    /** Stone chips off the spike, sized by it. */
    private void strikeChips(Strike strike) {
        Spike spike = strike.spike;
        Vec3 at = strike.point();
        double hitX = at.x, hitY = at.y, hitZ = at.z;
        int count = style.tipChips + (strikes.isEmpty() ? 0 : style.impactChunks / strikes.size());
        for (int c = 0; c < count; c++) {
            float size = clamp(spike.radius * (0.45F + 0.5F * random.nextFloat()), 0.05F, 0.22F);
            Chunk chunk = new Chunk(Rock.chunk(random, size, style.texelBlocks), random.nextInt(3) == 0 ? stone() : spike.stone, size,
                    hitX, hitY, hitZ, spike.ground, spike.light);
            // back along the spike and out to the sides, plus up
            double speed = 1.6 + 2.4 * random.nextFloat();
            double sx = (random.nextFloat() - 0.5) * 2.2, sz = (random.nextFloat() - 0.5) * 2.2;
            chunk.vx = -spike.axisX * speed + sx;
            chunk.vz = -spike.axisZ * speed + sz;
            chunk.vy = 1.4 + 2.8 * random.nextFloat();
            chunk.spin(random);
            chunk.restFor = style.chunkRest * (0.6F + 0.8F * random.nextFloat());
            chunks.add(chunk);
        }
    }

    /** A strike's chips, dust and flash at its burst point. */
    private void burst(Minecraft client, Vec3 at) {
        for (ResourceLocation effect : style.particleStrike) {
            spawn(client, effect, at);
        }
        if (style.particleStrikeFlash.isEmpty()) {
            return;
        }
        // the flash comes a little towards this player's camera, so the target's body (which can stick out
        // well past its hitbox) doesn't hide it from wherever the fight is watched
        Vec3 toEye = client.gameRenderer.getMainCamera().getPosition().subtract(at);
        double distance = toEye.length();
        Vec3 flashAt = distance < 1.0E-3 ? at : at.add(toEye.scale(Math.min(style.flashPull, distance * 0.3) / distance));
        for (ResourceLocation effect : style.particleStrikeFlash) {
            spawn(client, effect, flashAt);
        }
    }

    private void blockParticles(BlockState state, Vec3 at, int count, double spread, double dx, double dy, double dz) {
        if (count <= 0) {
            return;
        }
        BlockParticleOption option = new BlockParticleOption(ParticleTypes.BLOCK, state);
        for (int i = 0; i < count; i++) {
            world.addParticle(option,
                    at.x + (effects.nextDouble() - 0.5) * 2 * spread, at.y + 0.05 + effects.nextDouble() * 0.2, at.z + (effects.nextDouble() - 0.5) * 2 * spread,
                    dx + (effects.nextDouble() - 0.5), dy + effects.nextDouble() * 0.5, dz + (effects.nextDouble() - 0.5));
        }
    }

    private static void spawn(Minecraft client, ResourceLocation effect, Vec3 at) {
        SpawnSnowstormParticleHandler.INSTANCE.handle(new SpawnSnowstormParticlePacket(effect, at), client);
    }

    // ================================================================= the torn ground
    private void drawScar(VertexConsumer buffer, PoseStack.Pose pose, Vec3 camera, Spike spike, float t) {
        Scar scar = spike.scar;
        // it tears open as the spike breaks through, and fades away once the spike has sunk back
        float open = smooth((t - (spike.riseStart - 0.03F)) / 0.12F);
        float fade = 1 - smooth((t - (spike.crumbleStart + style.crumbleTime)) / SCAR_FADE);
        float alpha = style.scarAlpha * fade;
        if (open <= 0 || alpha <= 0.004F) {
            return;
        }
        Matrix4f matrix = pose.pose();
        float dark = style.scarShade, edge = Math.min(1F, dark + 0.3F), between = (dark + edge) * 0.5F;
        float grow = 0.3F + 0.7F * open;
        float inner = scar.inner * Math.min(1F, 0.5F + open);
        int n = scar.rim.length;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double ix0 = spike.x + scar.dirX[i] * inner, iz0 = spike.z + scar.dirZ[i] * inner;
            double ix1 = spike.x + scar.dirX[j] * inner, iz1 = spike.z + scar.dirZ[j] * inner;
            double mx0 = spike.x + scar.dirX[i] * scar.mid[i] * grow, mz0 = spike.z + scar.dirZ[i] * scar.mid[i] * grow;
            double mx1 = spike.x + scar.dirX[j] * scar.mid[j] * grow, mz1 = spike.z + scar.dirZ[j] * scar.mid[j] * grow;
            double rx0 = spike.x + scar.dirX[i] * scar.rim[i] * grow, rz0 = spike.z + scar.dirZ[i] * scar.rim[i] * grow;
            double rx1 = spike.x + scar.dirX[j] * scar.rim[j] * grow, rz1 = spike.z + scar.dirZ[j] * scar.rim[j] * grow;
            // counter-clockwise seen from above, so the faces point up: the hole the spike came out of...
            patchVertex(buffer, matrix, pose, camera, spike, spike.x, spike.z, dark, alpha);
            patchVertex(buffer, matrix, pose, camera, spike, ix1, iz1, dark, alpha);
            patchVertex(buffer, matrix, pose, camera, spike, ix0, iz0, dark, alpha);
            patchVertex(buffer, matrix, pose, camera, spike, ix0, iz0, dark, alpha);
            // ... the dark broken ground round it ...
            patchVertex(buffer, matrix, pose, camera, spike, ix0, iz0, dark, alpha);
            patchVertex(buffer, matrix, pose, camera, spike, ix1, iz1, dark, alpha);
            patchVertex(buffer, matrix, pose, camera, spike, mx1, mz1, between, alpha * 0.7F);
            patchVertex(buffer, matrix, pose, camera, spike, mx0, mz0, between, alpha * 0.7F);
            // ... fading out to the ragged edge
            patchVertex(buffer, matrix, pose, camera, spike, mx0, mz0, between, alpha * 0.7F);
            patchVertex(buffer, matrix, pose, camera, spike, mx1, mz1, between, alpha * 0.7F);
            patchVertex(buffer, matrix, pose, camera, spike, rx1, rz1, edge, 0);
            patchVertex(buffer, matrix, pose, camera, spike, rx0, rz0, edge, 0);
        }
        TextureAtlasSprite sprite = spike.groundSprite;
        for (Crack crack : scar.cracks) {
            // a jagged line narrowing and fading out as it runs off, opening outward as the spike comes up
            int segments = crack.points - 1;
            for (int s = 0; s < segments; s++) {
                double s0 = s / (double) segments, s1 = (s + 1) / (double) segments;
                if (s0 >= open) {
                    break;
                }
                double k = Math.min(1, (open - s0) / (s1 - s0));
                double e1 = s0 + (s1 - s0) * k;
                double x0 = crack.x[s], z0 = crack.z[s];
                double x1 = x0 + (crack.x[s + 1] - x0) * k, z1 = z0 + (crack.z[s + 1] - z0) * k;
                double w0 = crack.width * (1 - s0), w1 = crack.width * (1 - e1);
                double ex = z1 - z0, ez = -(x1 - x0);
                double el = Math.hypot(ex, ez);
                if (el < 1.0E-5) {
                    continue;
                }
                ex /= el;
                ez /= el;
                float a0 = alpha * (float) Math.pow(1 - s0, 1.4), a1 = alpha * (float) Math.pow(1 - e1, 1.4);
                float c0 = dark + 0.12F * (float) s0, c1 = dark + 0.12F * (float) e1;
                float u0 = sprite.getU(crack.u), u1 = sprite.getU(crack.u + 0.15F);
                float v0 = sprite.getV((float) (0.1 + 0.8 * s0)), v1 = sprite.getV((float) (0.1 + 0.8 * e1));
                scarVertex(buffer, matrix, pose, camera, x0 - ex * w0, scar.y, z0 - ez * w0, u0, v0, c0, a0, spike.light);
                scarVertex(buffer, matrix, pose, camera, x1 - ex * w1, scar.y, z1 - ez * w1, u0, v1, c1, a1, spike.light);
                scarVertex(buffer, matrix, pose, camera, x1 + ex * w1, scar.y, z1 + ez * w1, u1, v1, c1, a1, spike.light);
                scarVertex(buffer, matrix, pose, camera, x0 + ex * w0, scar.y, z0 + ez * w0, u1, v0, c0, a0, spike.light);
            }
        }
    }

    /** A point of the patch: the ground's texture laid once across the whole patch. */
    private static void patchVertex(VertexConsumer buffer, Matrix4f matrix, PoseStack.Pose pose, Vec3 camera, Spike spike,
                                    double x, double z, float shade, float alpha) {
        Scar scar = spike.scar;
        TextureAtlasSprite sprite = spike.groundSprite;
        float u = sprite.getU(0.5F + (float) ((x - spike.x) / scar.span));
        float v = sprite.getV(0.5F + (float) ((z - spike.z) / scar.span));
        scarVertex(buffer, matrix, pose, camera, x, scar.y, z, u, v, shade, alpha, spike.light);
    }

    private static void scarVertex(VertexConsumer buffer, Matrix4f matrix, PoseStack.Pose pose, Vec3 camera,
                                   double x, double y, double z, float u, float v, float shade, float alpha, int light) {
        // over 1 a channel would wrap round to black (see Rock.draw)
        float c = Math.min(1F, shade);
        buffer.addVertex(matrix, (float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z))
                .setColor(c, c, c, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, 0, 1, 0);
    }

    // ================================================================= the world
    /**
     * The ground under a point: its height, its block, whether that is solid (not water), and whether any was
     * found at all.
     */
    private record Ground(double y, BlockState state, boolean solid, boolean found) {
        /** Ground a rock can stand on: found, and not too far above or below {@code level}. */
        boolean near(double level) {
            return found && Math.abs(y - level) <= MAX_STEP;
        }
    }

    /**
     * The ground (or water surface) under a point, looked for from {@code fromY} down; not found (at
     * {@code fallback}) if there is none within reach or the point is inside a block (a wall, a hillside).
     */
    private Ground ground(double x, double fromY, double z, double fallback) {
        Vec3 from = new Vec3(x, fromY, z);
        Vec3 to = new Vec3(x, fromY - MAX_DROP, z);
        BlockHitResult hit = world.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        if (hit.getType() == HitResult.Type.MISS || hit.isInside()) {
            return new Ground(fallback, null, false, false);
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = world.getBlockState(pos);
        boolean solid = world.getFluidState(pos).isEmpty() && !state.isAir();
        return new Ground(hit.getLocation().y, state, solid, true);
    }

    /** Light where a rock stands: the air just over the ground there (the ground block itself is dark). */
    private int light(double x, double groundY, double z) {
        BlockPos pos = BlockPos.containing(x, groundY + 0.5, z);
        for (int i = 0; i < 3 && world.getBlockState(pos).isSolidRender(world, pos); i++) {
            pos = pos.above();
        }
        return LevelRenderer.getLightColor(world, pos);
    }

    // ================================================================= maths
    static float clamp(float x, float min, float max) {
        return x < min ? min : Math.min(x, max);
    }

    static float lerp(float a, float b, float k) {
        return a + (b - a) * k;
    }

    static float smooth(float x) {
        x = clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    // ================================================================= parts
    /** The block a rock is made of: its texture on the block atlas, and a tint. */
    record Stone(BlockState state, TextureAtlasSprite sprite, float[] tint) {
    }

    private final class Spike {
        final Rock rock;
        final Stone stone;
        final double x;
        final double z;
        final double ground;
        final BlockState groundState;
        final TextureAtlasSprite groundSprite;
        final boolean solidGround;
        final float axisX;
        final float axisY;
        final float axisZ;
        final Quaternionf rotation = new Quaternionf();
        final float length;
        final float radius;
        final boolean big;
        float riseStart;
        float riseTime;
        float crumbleStart;
        double order;
        int light;
        // what of its eruption and crumbling has been set off (see tick)
        boolean eruptDust;
        boolean erupted;
        boolean crumbleDust;
        boolean crumbleDebris;
        boolean crumbled;
        Scar scar;

        Spike(Rock rock, Stone stone, double x, Ground ground, double z, float axisX, float axisY, float axisZ,
              float twist, float length, float radius, boolean big) {
            this.rock = rock;
            this.stone = stone;
            this.x = x;
            this.z = z;
            this.ground = ground.y();
            this.groundState = ground.state();
            this.solidGround = ground.solid();
            this.groundSprite = ground.solid()
                    ? Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(ground.state()) : stone.sprite();
            float norm = (float) Math.sqrt(axisX * axisX + axisY * axisY + axisZ * axisZ);
            this.axisX = axisX / norm;
            this.axisY = axisY / norm;
            this.axisZ = axisZ / norm;
            // the rock is built along +y: turn +y onto the axis, after a twist about its own length
            rotation.rotationTo(0, 1, 0, this.axisX, this.axisY, this.axisZ).rotateY(twist);
            this.length = length;
            this.radius = radius;
            this.big = big;
        }

        /** How far out of the ground the spike is (0 = buried, 1 = all the way), overshooting as it bursts out. */
        float extension(float t, SpikeStyle style) {
            if (t < riseStart) {
                return 0;
            }
            if (t < riseStart + riseTime) {
                float k = (t - riseStart) / riseTime;
                if (big) {
                    // a thrust that stops dead at the target
                    float m = 1 - k;
                    return 1 - m * m * m;
                }
                // bursts out past its height and settles back (ease-out-back)
                float m = k - 1;
                return 1 + 2.6F * m * m * m + 1.6F * m * m;
            }
            if (t < crumbleStart) {
                if (big && hit) {
                    // shudders from the blow
                    float since = t - (riseStart + riseTime);
                    return 1 + 0.025F * (float) (Math.sin(since * 2 * Math.PI * 13) * Math.exp(-since * 7));
                }
                return 1;
            }
            float k = (t - crumbleStart) / style.crumbleTime;
            return k >= 1 ? 0 : 1 - k * k;
        }

        float scale(float t, SpikeStyle style) {
            if (t < crumbleStart) {
                return 1;
            }
            return 1 - 0.3F * Math.min(1, (t - crumbleStart) / style.crumbleTime);
        }
    }

    /** A big spike's tip reaching the target. */
    private static final class Strike {
        final Spike spike;
        final float arrive;
        /** How far along the spike, from its foot, its burst goes off (just outside the target's body). */
        final float contact;
        // what of it has been set off (see tick)
        boolean burst;
        boolean debris;
        boolean done;

        Strike(Spike spike, float arrive, float contact) {
            this.spike = spike;
            this.arrive = arrive;
            this.contact = contact;
        }

        /** Where its burst goes off. */
        Vec3 point() {
            return new Vec3(spike.x + spike.axisX * contact, spike.ground + spike.axisY * contact, spike.z + spike.axisZ * contact);
        }
    }

    /** The ground torn open round a spike's foot: a dark patch fading out to a ragged edge, and cracks running off it. */
    private static final class Scar {
        /** The height it lies at, a hair over the ground. */
        final double y;
        /** The radius of the dark middle, round the spike's foot. */
        final float inner;
        /** Round the edge: the direction of each point, how far out the patch is still dark, and its edge. */
        final float[] dirX;
        final float[] dirZ;
        final float[] mid;
        final float[] rim;
        final Crack[] cracks;
        /** The width the ground's texture is laid across, once, from edge to edge. */
        final float span;

        Scar(double y, float inner, float[] dirX, float[] dirZ, float[] mid, float[] rim, Crack[] cracks) {
            this.y = y;
            this.inner = inner;
            this.dirX = dirX;
            this.dirZ = dirZ;
            this.mid = mid;
            this.rim = rim;
            this.cracks = cracks;
            float most = inner;
            for (float r : rim) {
                most = Math.max(most, r);
            }
            this.span = 2 * most;
        }
    }

    /** A crack in the ground: a jagged line out from a spike's foot. */
    private static final class Crack {
        final double[] x = new double[4];
        final double[] z = new double[4];
        final float width;
        final float u;
        /** How many of its points it keeps (it stops where the ground does). */
        int points = 4;

        Crack(double cx, double cz, double angle, float length, float width, float startRadius, RandomSource random) {
            double a = angle;
            double r = startRadius;
            x[0] = cx + Math.cos(a) * r;
            z[0] = cz + Math.sin(a) * r;
            for (int i = 1; i < x.length; i++) {
                a += (random.nextFloat() - 0.5F) * 0.9F;
                r = length / (x.length - 1);
                x[i] = x[i - 1] + Math.cos(a) * r;
                z[i] = z[i - 1] + Math.sin(a) * r;
            }
            this.width = width;
            this.u = random.nextFloat() * 0.8F;
        }
    }

    /** A loose rock: a pebble round the user, a chip off a spike's tip, a chunk of a crumbling spike. */
    private final class Chunk {
        final Rock rock;
        final Stone stone;
        final float size;
        final double ground;
        final int light;
        double x;
        double y;
        double z;
        double lastX;
        double lastY;
        double lastZ;
        double vx;
        double vy;
        double vz;
        final Quaternionf rotation = new Quaternionf();
        final Quaternionf lastRotation = new Quaternionf();
        final Quaternionf drawRotation = new Quaternionf();
        final Vector3f spinAxis = new Vector3f(0, 1, 0);
        float spinRate;
        int bounces;
        boolean resting;
        float restedAt = -1;
        float restFor;
        float scale = 1;
        float lastScale = 1;
        boolean gone;
        // a pebble hangs round the user (scripted) until the user slams the ground
        boolean pebble;
        boolean dropped;
        float appear;
        float hover;
        float phase;

        Chunk(Rock rock, Stone stone, float size, double x, double y, double z, double ground, int light) {
            this.rock = rock;
            this.stone = stone;
            this.size = size;
            this.x = this.lastX = x;
            this.y = this.lastY = y;
            this.z = this.lastZ = z;
            this.ground = ground;
            this.light = light;
        }

        void spin(RandomSource random) {
            spinAxis.set(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F);
            if (spinAxis.lengthSquared() < 1.0E-4F) {
                spinAxis.set(0, 1, 0);
            }
            spinAxis.normalize();
            spinRate = 4 + 8 * random.nextFloat();
            rotation.rotationXYZ(random.nextFloat() * 6.28F, random.nextFloat() * 6.28F, random.nextFloat() * 6.28F);
            lastRotation.set(rotation);
        }

        /** The user slammed the ground: a hovering pebble is driven straight down into it. */
        void release() {
            if (pebble && !dropped) {
                dropped = true;
                vy = -7;
                spinRate *= 0.5F;
                restFor = 0.05F;
            }
        }

        void tick(SpikeSequence sequence, float t) {
            lastX = x;
            lastY = y;
            lastZ = z;
            lastRotation.set(rotation);
            lastScale = scale;
            if (pebble && !dropped) {
                hoverAt(t + (float) SECONDS_PER_TICK);
                rotation.rotateAxis(spinRate * 0.15F * (float) SECONDS_PER_TICK, spinAxis);
                return;
            }
            if (!resting) {
                vy -= sequence.style.gravity * SECONDS_PER_TICK;
                x += vx * SECONDS_PER_TICK;
                y += vy * SECONDS_PER_TICK;
                z += vz * SECONDS_PER_TICK;
                rotation.rotateAxis(spinRate * (float) SECONDS_PER_TICK, spinAxis);
                double floor = ground + size * 0.35;
                if (y < floor) {
                    y = floor;
                    if (Math.abs(vy) > 1.5 && bounces < 2 && !pebble) {
                        vy = -vy * sequence.style.restitution;
                        vx *= 0.55;
                        vz *= 0.55;
                        spinRate *= 0.6F;
                        bounces++;
                    } else {
                        vy = 0;
                        resting = true;
                        restedAt = t;
                        if (pebble) {
                            sequence.landed(this);
                        }
                    }
                }
            } else if (t > restedAt + restFor) {
                // sinks into the ground and is gone
                scale = Math.max(0, scale - (float) (SECONDS_PER_TICK / 0.25));
                y -= size * 0.5 * SECONDS_PER_TICK / 0.25;
                if (scale <= 0) {
                    gone = true;
                }
            }
        }

        /** A pebble's place while it hangs in the air: out of the ground, up to its height, trembling. */
        private void hoverAt(float t) {
            float k = smooth((t - appear) / Math.max(0.05F, sequence().style.gatherPeak - appear));
            double tremble = 0.025 * Math.sin(t * 2 * Math.PI * 9 + phase) * k;
            y = ground - size + (hover + size) * k + tremble;
        }

        private SpikeSequence sequence() {
            return SpikeSequence.this;
        }

        void draw(SpikeSequence sequence, VertexConsumer buffer, PoseStack.Pose pose, Vec3 camera, float tickDelta, float t) {
            if (pebble && t < appear) {
                return;
            }
            float drawScale = lastScale + (scale - lastScale) * tickDelta;
            if (drawScale <= 0) {
                return;
            }
            Rock.Placement at = sequence.placement;
            lastRotation.slerp(rotation, tickDelta, drawRotation);
            at.rotation.set(drawRotation);
            at.x = lastX + (x - lastX) * tickDelta;
            at.y = lastY + (y - lastY) * tickDelta;
            at.z = lastZ + (z - lastZ) * tickDelta;
            at.scale = drawScale;
            at.clipY = ground;
            at.sprite = stone.sprite();
            at.red = stone.tint()[0];
            at.green = stone.tint()[1];
            at.blue = stone.tint()[2];
            at.light = light;
            at.footHeight = 0;
            rock.draw(buffer, pose, camera, at);
        }
    }

    /** A pebble hit the ground: a puff of grit where it went in. */
    private void landed(Chunk pebble) {
        if (style.particlePebble != null) {
            spawn(Minecraft.getInstance(), style.particlePebble, new Vec3(pebble.x, pebble.ground, pebble.z));
        }
        blockParticles(pebble.stone.state(), new Vec3(pebble.x, pebble.ground, pebble.z), 1, 0.05, 0, 0.5, 0);
    }
}
