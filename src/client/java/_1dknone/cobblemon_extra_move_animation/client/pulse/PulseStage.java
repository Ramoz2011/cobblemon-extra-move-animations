package _1dknone.cobblemon_extra_move_animation.client.pulse;

import _1dknone.cobblemon_extra_move_animation.pulse.PulseOutcome;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where a pulse happens: the sphere's place in front of the user, the line it flies along, where it bursts.
 * Everything comes from the two Pokemon's positions and hitboxes, never from bones, so it fits any model.
 */
final class PulseStage {
    /** One Pokemon: its feet, its hitbox and the height of the ground under it. */
    record Body(Vec3 feet, double width, double height, double ground) {
        Vec3 at(double share) {
            return new Vec3(feet.x, feet.y + height * share, feet.z);
        }
    }

    final Body user;
    /** The Pokemon the pulse is aimed at; null when there is none, and the sphere then just flies ahead. */
    final Body target;
    final PulseOutcome outcome;

    /** The full-grown sphere's radius. */
    final double radius;
    /** Where the sphere forms, in front of the user. */
    final Vec3 hold;
    /** Where its flight ends: at the target's body, or (missing it) past the target. */
    final Vec3 end;
    /** The middle of the burst. */
    final Vec3 burst;
    /** How far the burst reaches. */
    final double blast;
    /** The way the sphere flies (length 1), and two directions across it: to the right and up. */
    final Vec3 forward;
    final Vec3 right;
    final Vec3 up;
    /** Length of the whole flight, and the share of it at which the sphere is level with the target. */
    final double distance;
    final double arrival;

    PulseStage(PulseStyle style, Body user, Vec3 facing, Body target, PulseOutcome outcome) {
        this.user = user;
        this.target = target;
        this.outcome = outcome;
        radius = style.sphereSize.of((float) user.height);

        Vec3 to = target == null ? facing : target.feet.subtract(user.feet);
        double flat = Math.sqrt(to.x * to.x + to.z * to.z);
        // straight above or below each other: any direction will do
        Vec3 ahead = flat < 1.0E-3 ? new Vec3(0, 0, 1) : new Vec3(to.x / flat, 0, to.z / flat);

        double reach = user.width * 0.5 + radius + style.sphereGap;
        // never so far forward that it forms inside the target
        if (target != null) {
            reach = Math.min(reach, Math.max(0.3, flat - target.width * 0.5 - radius * 0.5));
        }
        double y = Math.max(user.feet.y + user.height * style.sphereHeight, user.ground + radius * 1.15);
        hold = new Vec3(user.feet.x + ahead.x * reach, y, user.feet.z + ahead.z * reach);

        Vec3 aim = target == null ? hold.add(ahead.scale(6)) : target.at(0.52);
        // keep clear of the ground on the way to a tiny target
        if (target != null) {
            aim = new Vec3(aim.x, Math.max(aim.y, target.ground + radius * 0.6), aim.z);
        }
        Vec3 side = new Vec3(-ahead.z, 0, ahead.x);   // to the right, looking from the user to the target
        double half = target == null ? 0 : target.width * 0.5;
        if (outcome == PulseOutcome.MISSED) {
            // it goes by on the side the target doesn't jump to
            aim = aim.add(side.scale(-(half * 0.7 + radius * 0.5 + style.missSide))).add(0, style.missUp, 0);
        }
        Vec3 path = aim.subtract(hold);
        double length = Math.max(0.5, path.length());
        forward = path.lengthSqr() < 1.0E-4 ? ahead : path.scale(1 / path.length());
        right = cross(forward, Math.abs(forward.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0));
        up = cross(right, forward);
        double size = target == null ? user.height : Math.max(target.height, target.width);
        double full = style.blastSize.of((float) size);
        blast = outcome == PulseOutcome.HIT ? full : full * style.blockedSize;
        switch (outcome) {
            case HIT -> {
                // into the body a little way, not to its middle, where the model would hide it; and on a very
                // wide body the burst stays near the front, or it would never come out of it
                end = hold.add(forward.scale(Math.max(0.3, length - half + Math.min(half * 0.4, radius * 1.2))));
                burst = target == null ? end : aim.subtract(forward.scale(half - Math.min(half * 0.8, blast * 0.35)));
                arrival = 1;
            }
            case BLOCKED -> {
                // against whatever guards the target, just outside its body
                end = hold.add(forward.scale(Math.max(0.3, length - half - style.blockedGap - radius * 0.5)));
                burst = end;
                arrival = 1;
            }
            default -> {
                end = hold.add(forward.scale(length + style.missPast));
                burst = end;
                arrival = length / (length + style.missPast);
            }
        }
        distance = end.distanceTo(hold);
    }

    /** The point {@code share} of the way along the flight. */
    Vec3 along(double share) {
        return new Vec3(Mth.lerp(share, hold.x, end.x), Mth.lerp(share, hold.y, end.y), Mth.lerp(share, hold.z, end.z));
    }

    private static Vec3 cross(Vec3 a, Vec3 b) {
        return a.cross(b).normalize();
    }
}
