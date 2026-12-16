package _1dknone.cobblemon_extra_move_animation.pulse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;

/** What the battle says became of a pulse. The order is part of the network format. */
public enum PulseOutcome {
    /** It hurt the target. */
    HIT,
    /** It missed: the sphere flies past. */
    MISSED,
    /** It reached the target without hurting it (Protect, a substitute): it bursts against its guard. */
    BLOCKED;

    public static final StreamCodec<ByteBuf, PulseOutcome> STREAM_CODEC = ByteBufCodecs.idMapper(
            ByIdMap.continuous(PulseOutcome::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), PulseOutcome::ordinal);
}
