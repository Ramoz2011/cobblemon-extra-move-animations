package _1dknone.cobblemon_extra_move_animation.pulse;

import _1dknone.cobblemon_extra_move_animation.molang.PokemonEntityFunctions;
import _1dknone.cobblemon_extra_move_animation.platform.Platform;
import com.bedrockk.molang.runtime.MoParams;
import com.bedrockk.molang.runtime.value.DoubleValue;
import com.bedrockk.molang.runtime.value.MoValue;
import com.cobblemon.mod.common.api.molang.ObjectValue;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Server half of the pulse: a move's action effect calls
 * {@code q.user.pulse_effect('darkpulse', q.target, q.hurt(q.target.uuid) == true, q.missed(q.target.uuid) == true)}
 * in the same tick as its animations, and every nearby client gathers, launches and bursts that pulse style's
 * sphere (see {@code PulseClient}).
 *
 * <p>The first argument names the style ({@code cobblemon_extra_move_animation:<name>} when it has no
 * namespace), the second is the Pokemon it is aimed at. The last two are the battle's own answers: whether the
 * move hurt that Pokemon and whether it missed. A miss wins, because Cobblemon 1.7.3 also counts the target's
 * end-of-turn damage (a sandstorm's, say) towards the turn's last move, so a missed last move can read as hurt
 * too. Neither hurt nor missed means something stopped it, such as Protect.
 * If this hook is missing the call returns 0 and the move plays its JSON effects without the sphere.
 */
public final class PulseEffect {
    public static final String FUNCTION = "pulse_effect";

    private static final Logger LOGGER = LoggerFactory.getLogger("cobblemon_extra_move_animation");
    /** Same reach as Cobblemon's own entity_particles and entity_molang keyframes. */
    private static final double RANGE = 200;
    private static boolean warned;

    private PulseEffect() {
    }

    public static void register() {
        try {
            PokemonEntityFunctions.add(FUNCTION, PulseEffect::run);
        } catch (Throwable t) {
            LOGGER.warn("Couldn't hook into Cobblemon's MoLang functions; moves will play without their pulse", t);
        }
    }

    private static Object run(PokemonEntity user, MoParams params) {
        // Never let an exception escape: a throwing keyframe would cut the rest of the move's timeline short
        try {
            List<MoValue> args = params.getParams();
            if (!(user.level() instanceof ServerLevel world) || args.isEmpty()) {
                return DoubleValue.ZERO;
            }
            String name = params.getString(0).trim();
            ResourceLocation style = name.contains(":") ? ResourceLocation.tryParse(name) : ResourceLocation.tryBuild("cobblemon_extra_move_animation", name);
            if (style == null) {
                return DoubleValue.ZERO;
            }
            Entity target = args.size() > 1 && args.get(1) instanceof ObjectValue<?> object
                    && object.getObj() instanceof Entity entity && entity != user ? entity : null;
            boolean hurt = args.size() <= 2 || params.getDouble(2) != 0;
            boolean missed = args.size() > 3 && params.getDouble(3) != 0;
            PulseOutcome outcome = missed ? PulseOutcome.MISSED : hurt ? PulseOutcome.HIT : PulseOutcome.BLOCKED;
            PulsePayload payload = new PulsePayload(style, user.getId(), target == null ? -1 : target.getId(), outcome,
                    user.getRandom().nextInt());
            for (ServerPlayer player : world.players()) {
                if (player.distanceToSqr(user) <= RANGE * RANGE && Platform.get().canSend(player, PulsePayload.ID)) {
                    Platform.get().send(player, payload);
                }
            }
            return DoubleValue.ONE;
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                LOGGER.warn("A pulse effect failed; the move plays without it", t);
            }
            return DoubleValue.ZERO;
        }
    }
}
