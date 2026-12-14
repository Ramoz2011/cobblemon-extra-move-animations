package _1dknone.cobblemon_extra_move_animation.client.fabric.mixin;

import _1dknone.cobblemon_extra_move_animation.client.ExtraMoveAnimationsClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the mod's camera shakes (Stone Edge's impact) to the camera once Minecraft has placed it for the
 * frame. Only the view turns: where the player looks, aims and walks is untouched. NeoForge does the same
 * from its camera-angle event.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow
    public abstract float getXRot();

    @Shadow
    public abstract float getYRot();

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"))
    private void cobblemon_extra_move_animation$shake(BlockGetter level, Entity entity, boolean detached, boolean thirdPersonReverse,
                                                     float partialTick, CallbackInfo info) {
        float[] shake = ExtraMoveAnimationsClient.cameraShake(partialTick);
        if (shake != null) {
            setRotation(getYRot() + shake[0], getXRot() + shake[1]);
        }
    }
}
