package _1dknone.cobblemon_extra_move_animation.spike;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Sent to nearby clients when a move's action effect raises stone spikes (Stone Edge): which spike style to
 * draw, who attacks whom, whether the move really hurt the target, and the seed that lays the rocks out.
 * Every client builds the same rocks from the same seed, and times them from the moment this arrives, the
 * same moment the move's animations start.
 *
 * @param style    the spike style, a client resource at {@code assets/<namespace>/spike_effects/<path>.json}
 * @param userId   entity id of the attacking Pokemon
 * @param targetId entity id of the Pokemon the spikes surround, or -1 for none
 * @param hit      the battle says the move hurt the target (false for a miss, Protect, a substitute...)
 * @param seed     shapes and places the rocks the same way on every client
 */
public record SpikePayload(ResourceLocation style, int userId, int targetId, boolean hit, int seed) implements CustomPacketPayload {

    public static final Type<SpikePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("cobblemon_extra_move_animation", "spikes"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SpikePayload> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, SpikePayload::style,
            ByteBufCodecs.VAR_INT, SpikePayload::userId,
            ByteBufCodecs.VAR_INT, SpikePayload::targetId,
            ByteBufCodecs.BOOL, SpikePayload::hit,
            ByteBufCodecs.INT, SpikePayload::seed,
            SpikePayload::new
    );

    @Override
    public Type<SpikePayload> type() {
        return ID;
    }
}
