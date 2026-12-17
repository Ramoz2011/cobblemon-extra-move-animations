package _1dknone.cobblemon_extra_move_animation.client.render;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * One Pokemon as the moves' effects see it: its feet, its hitbox and the height of the ground under it.
 * None of it comes from bones, so an effect placed by it fits any model.
 */
public record Body(Vec3 feet, double width, double height, double ground) {
    /** How far below a Pokemon the ground is looked for (fliers hover above it). */
    private static final double MAX_DROP = 6;

    /** Where a Pokemon is this frame. */
    public static Body of(Level world, Entity entity, float tickDelta) {
        Vec3 feet = entity.getPosition(tickDelta);
        double height = Math.max(0.3, entity.getBbHeight());
        return new Body(feet, Math.max(0.2, entity.getBbWidth()), height, ground(world, feet, height));
    }

    /** The point this share of its height up, in its middle. */
    public Vec3 at(double share) {
        return new Vec3(feet.x, feet.y + height * share, feet.z);
    }

    /** The ground (or water surface) under a Pokemon, which may be hovering. */
    private static double ground(Level world, Vec3 feet, double height) {
        BlockHitResult hit = look(world, feet.x, feet.y + Math.min(0.5, height * 0.5), feet.z, MAX_DROP + 0.5);
        return hit == null ? feet.y : hit.getLocation().y;
    }

    /** The first surface straight down from a point, or null if there is none or the point is inside a block. */
    public static BlockHitResult look(Level world, double x, double fromY, double z, double depth) {
        BlockHitResult hit = world.clip(new ClipContext(new Vec3(x, fromY, z), new Vec3(x, fromY - depth, z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS || hit.isInside() ? null : hit;
    }
}
