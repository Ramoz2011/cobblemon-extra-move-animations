package _1dknone.cobblemon_extra_move_animation.slash;

import _1dknone.cobblemon_extra_move_animation.battle.MoveOutcome;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Sent to nearby clients when a move's action effect cuts with blades of energy (X-Scissor): which slash style
 * to draw, who attacks whom, what became of it, and the seed that lays out its sparks and splinters. Every
 * client draws the same slashes from the same seed, and times them from the moment this arrives, the same
 * moment the move's animations start.
 *
 * @param style    the slash style, a client resource at {@code assets/<namespace>/slash_effects/<path>.json}
 * @param userId   entity id of the attacking Pokemon
 * @param targetId entity id of the Pokemon it cuts at, or -1 for none
 * @param outcome  whether the battle says it hurt the target, missed it or was blocked
 * @param seed     lays out the sparks and splinters the same way on every client
 */
public record SlashPayload(ResourceLocation style, int userId, int targetId, MoveOutcome outcome, int seed) implements CustomPacketPayload {

    public static final Type<SlashPayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("cobblemon_extra_move_animation", "slash"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SlashPayload> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, SlashPayload::style,
            ByteBufCodecs.VAR_INT, SlashPayload::userId,
            ByteBufCodecs.VAR_INT, SlashPayload::targetId,
            MoveOutcome.STREAM_CODEC, SlashPayload::outcome,
            ByteBufCodecs.INT, SlashPayload::seed,
            SlashPayload::new
    );

    @Override
    public Type<SlashPayload> type() {
        return ID;
    }
}
