package _1dknone.cobblemon_extra_move_animation.client.tint;

import _1dknone.cobblemon_extra_move_animation.client.clock.MoveClock;
import _1dknone.cobblemon_extra_move_animation.client.render.ModelOverlay;
import _1dknone.cobblemon_extra_move_animation.tint.ModelTintPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Client half of the model tint: keeps the tints in progress and draws each one as a coloured shell of
 * the Pokemon's own model after the world's entities. Time runs on a {@link MoveClock}, like the move
 * animations the tint plays alongside.
 *
 * <p>If drawing ever fails (Cobblemon's model classes aren't a stable API), tints switch off for the
 * session and moves keep their particles and animations.
 */
public final class ModelTintClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("cobblemon_extra_move_animation");
    // rows of the vanilla overlay texture: below 8 the red hurt flash, from 8 the white wash
    private static final int RED_ROW = 3;
    private static final int WHITE_ROW = 10;

    private static final List<Tint> TINTS = new ArrayList<>();
    private static final ModelOverlay OVERLAY = new ModelOverlay();
    private static boolean disabled;

    private ModelTintClient() {
    }

    /** Forgets the tints in progress, e.g. when the player leaves the world. */
    public static void clear() {
        TINTS.clear();
    }

    public static void start(Minecraft client, ModelTintPayload payload) {
        if (!disabled && client.level != null) {
            TINTS.add(new Tint(client.level, payload));
        }
    }

    public static void tick(Minecraft client) {
        if (TINTS.isEmpty() || client.isPaused()) {
            return;
        }
        TINTS.removeIf(tint -> {
            tint.clock.tick();
            return client.level != tint.world || tint.clock.now() > tint.payload.end();
        });
    }

    public static void render(PoseStack poseStack, MultiBufferSource consumers, Vec3 camera, float tickDelta) {
        if (TINTS.isEmpty() || consumers == null) {
            return;
        }
        try {
            for (Tint tint : TINTS) {
                float strength = tint.strength((float) tint.clock.seconds(tickDelta));
                Entity entity = tint.world.getEntity(tint.payload.entityId());
                if (strength <= 0 || entity == null || entity.isInvisible()) {
                    continue;
                }
                int color = tint.payload.color();
                float alpha = (color >>> 24) / 255F * strength;
                float flash = tint.payload.flash();
                int overlay = flash < 0 ? OverlayTexture.pack(0, RED_ROW) : OverlayTexture.pack(Math.round(flash * 15), WHITE_ROW);
                OVERLAY.render(poseStack, consumers, camera, entity, tickDelta,
                        (int) (alpha * 255) << 24 | color & 0xFFFFFF, overlay);
            }
        } catch (Throwable t) {
            disabled = true;
            TINTS.clear();
            LOGGER.warn("Couldn't draw a model tint; tints are off for this session", t);
        }
    }

    private static final class Tint {
        final ClientLevel world;
        final ModelTintPayload payload;
        final MoveClock clock = new MoveClock();

        Tint(ClientLevel world, ModelTintPayload payload) {
            this.world = world;
            this.payload = payload;
        }

        /** 0..1: eases in over `rise`, holds, then eases out over `fall`. */
        float strength(float seconds) {
            float since = seconds - payload.delay();
            if (since < 0) {
                return 0;
            }
            if (since < payload.rise()) {
                return smooth(since / payload.rise());
            }
            since -= payload.rise();
            if (since < payload.hold()) {
                return 1;
            }
            since -= payload.hold();
            return payload.fall() <= 0 ? 0 : 1 - smooth(since / payload.fall());
        }

        private static float smooth(float x) {
            x = Mth.clamp(x, 0F, 1F);
            return x * x * (3 - 2 * x);
        }
    }
}
