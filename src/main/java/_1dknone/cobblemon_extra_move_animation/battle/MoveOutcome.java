package _1dknone.cobblemon_extra_move_animation.battle;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;

/** What the battle says became of a move aimed at one Pokemon. The order is part of the network format. */
public enum MoveOutcome {
    /** It hurt the target. */
    HIT,
    /** It missed. */
    MISSED,
    /** It reached the target without hurting it (Protect, a substitute). */
    BLOCKED;

    public static final StreamCodec<ByteBuf, MoveOutcome> STREAM_CODEC = ByteBufCodecs.idMapper(
            ByIdMap.continuous(MoveOutcome::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), MoveOutcome::ordinal);

    /**
     * Reads the battle's two answers about a target. A miss wins, because Cobblemon 1.7.3 also counts the
     * target's end-of-turn damage (a sandstorm's, say) towards the turn's last move, so a missed last move can
     * read as hurt too. Neither hurt nor missed means something stopped the move.
     */
    public static MoveOutcome of(boolean hurt, boolean missed) {
        return missed ? MISSED : hurt ? HIT : BLOCKED;
    }
}
