package _1dknone.cobblemon_extra_move_animation.client.slash;

import _1dknone.cobblemon_extra_move_animation.battle.MoveOutcome;
import _1dknone.cobblemon_extra_move_animation.client.render.Body;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where a move's slashes happen: the way the user rushes along, where the blades cross, how long they are.
 * Everything comes from the two Pokemon's positions and hitboxes, never from bones, so it fits any model.
 */
final class SlashStage {
    final Body user;
    /** The Pokemon being cut; null when there is none, and the blades then cut the air in front of the user. */
    final Body target;
    final MoveOutcome outcome;

    /** Level directions (length 1): from the user to the target, and to the user's right. */
    final Vec3 ahead;
    final Vec3 right;
    /** How far the user rushes. */
    final double dash;

    /** The crossing: the point every blade passes through exactly. Each player's camera then pulls it towards itself. */
    final Vec3 middle;
    /** ... by this much at most, to get it out of the target's body. */
    final double pull;
    /** ... and by this much more on the far side, which the target is thrown to. */
    final double behind;
    /** Length of a blade from the crossing to its upper end and to its lower end. */
    final double reach;
    final double lower;
    /** Half of a blade's width where it is widest. */
    final double width;
    /** Height of the ground under the cross. */
    final double ground;

    SlashStage(SlashStyle style, Body user, Vec3 facing, Body target, MoveOutcome outcome) {
        this.user = user;
        this.target = target;
        this.outcome = outcome;

        Vec3 to = target == null ? facing : target.feet().subtract(user.feet());
        double flat = Math.sqrt(to.x * to.x + to.z * to.z);
        // straight above or below each other: any direction will do
        ahead = flat < 1.0E-3 ? new Vec3(0, 0, 1) : new Vec3(to.x / flat, 0, to.z / flat);
        right = new Vec3(-ahead.z, 0, ahead.x);

        double userSize = Math.max(user.width(), user.height());
        double size = target == null ? userSize : Math.max(target.height(), 0.75 * target.width());
        reach = style.reach.of((float) size) * (outcome == MoveOutcome.BLOCKED ? style.blockedSize : 1);
        width = style.width.of((float) reach);
        double rise = Math.sin(Math.toRadians(style.angle));

        Body at = target == null ? user : target;
        ground = at.ground();
        // high enough for lower arms that still make it an X, even on a target much smaller than the cross
        double y = Math.max(at.feet().y + at.height() * style.height, ground + 0.08 + reach * style.lowest * rise);
        lower = Mth.clamp((y - ground - 0.05) / rise, reach * style.lowest, reach * style.lower);

        double half = at.width() * 0.5;
        Vec3 spot = new Vec3(at.feet().x, y, at.feet().z);
        if (target == null) {
            spot = spot.add(ahead.scale(half + reach * 0.5 + 0.5));
        } else if (outcome == MoveOutcome.MISSED) {
            spot = spot.add(right.scale(-reach * style.missSide));
        }
        middle = spot;
        pull = target == null ? 0 : half + style.gap.of((float) size) + (outcome == MoveOutcome.BLOCKED ? style.blockedGap : 0);
        behind = outcome == MoveOutcome.HIT && target != null ? style.behind.of((float) size) : 0;
        dash = target == null ? 0 : Math.max(0, flat - half - style.stop * userSize);
    }
}
