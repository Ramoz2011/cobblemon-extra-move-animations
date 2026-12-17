package _1dknone.cobblemon_extra_move_animation.pulse;

import _1dknone.cobblemon_extra_move_animation.battle.MoveOutcome;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Sent to nearby clients when a move's action effect releases a pulse (Dark Pulse): which pulse style to
 * draw, who attacks whom, what became of it, and the seed that lays its strands and rings out. Every client
 * builds the same pulse from the same seed, and times it from the moment this arrives, the same moment the
 * move's animations start.
 *
 * @param style    the pulse style, a client resource at {@code assets/<namespace>/pulse_effects/<path>.json}
 * @param userId   entity id of the attacking Pokemon
 * @param targetId entity id of the Pokemon it is aimed at, or -1 for none
 * @param outcome  whether the battle says it hurt the target, missed it or was blocked
 * @param seed     lays out the strands, rings and shards the same way on every client
 */
public record PulsePayload(ResourceLocation style, int userId, int targetId, MoveOutcome outcome, int seed) implements CustomPacketPayload {

    public static final Type<PulsePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("cobblemon_extra_move_animation", "pulse"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PulsePayload> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, PulsePayload::style,
            ByteBufCodecs.VAR_INT, PulsePayload::userId,
            ByteBufCodecs.VAR_INT, PulsePayload::targetId,
            MoveOutcome.STREAM_CODEC, PulsePayload::outcome,
            ByteBufCodecs.INT, PulsePayload::seed,
            PulsePayload::new
    );

    @Override
    public Type<PulsePayload> type() {
        return ID;
    }
}
