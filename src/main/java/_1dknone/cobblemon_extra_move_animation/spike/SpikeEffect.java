package _1dknone.cobblemon_extra_move_animation.spike;

import _1dknone.cobblemon_extra_move_animation.battle.CurrentMove;
import _1dknone.cobblemon_extra_move_animation.molang.PokemonEntityFunctions;
import _1dknone.cobblemon_extra_move_animation.platform.Platform;
import com.bedrockk.molang.runtime.MoParams;
import com.bedrockk.molang.runtime.struct.VariableStruct;
import com.bedrockk.molang.runtime.value.DoubleValue;
import com.bedrockk.molang.runtime.value.MoValue;
import com.cobblemon.mod.common.api.molang.ObjectValue;
import com.cobblemon.mod.common.battles.interpreter.instructions.MoveInstruction;
import com.cobblemon.mod.common.battles.pokemon.BattlePokemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Server half of the stone spikes: a move's action effect calls
 * {@code q.user.spike_effect('stoneedge', q.target, q.hurt(q.target.uuid) == true && q.missed(q.target.uuid) == false)}
 * in the same tick as its animations, and every nearby client raises that spike style's rocks round the
 * target (see {@code SpikeClient}).
 *
 * <p>The first argument names the style ({@code cobblemon_extra_move_animation:<name>} when it has no
 * namespace), the second is the Pokemon to surround and the third says whether the move hurt it: the
 * battle's own answer, so a miss or a Protect never shakes the camera or knocks stone off the target.
 * (Cobblemon 1.7.3 also counts the target's end-of-turn damage, such as a sandstorm's, towards the turn's
 * last move, so a missed last move can read as hurt: hence the {@code q.missed} check.)
 * Without a target argument it takes the Pokemon the battle says the move was aimed at; without the third
 * argument it counts the move as a hit unless the battle log says it missed.
 * If this hook is missing the call returns 0 and the move plays its JSON effects without the rocks.
 */
public final class SpikeEffect {
    public static final String FUNCTION = "spike_effect";

    private static final Logger LOGGER = LoggerFactory.getLogger("cobblemon_extra_move_animation");
    /** Same reach as Cobblemon's own entity_particles and entity_molang keyframes. */
    private static final double RANGE = 200;
    private static boolean warned;

    private SpikeEffect() {
    }

    public static void register() {
        try {
            PokemonEntityFunctions.add(FUNCTION, SpikeEffect::run);
        } catch (Throwable t) {
            LOGGER.warn("Couldn't hook into Cobblemon's MoLang functions; moves will play without their stone spikes", t);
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
            Entity target = args.size() > 1 ? entity(args.get(1), user, 0) : null;
            MoveInstruction move = target == null || args.size() <= 2 ? CurrentMove.of(user.getBattle()) : null;
            if (target == null && move != null) {
                BattlePokemon aimed = move.getTargetPokemon();
                target = aimed == null || aimed.getEntity() == user ? null : aimed.getEntity();
            }
            boolean hit;
            if (args.size() > 2) {
                hit = params.getDouble(2) != 0;
            } else {
                hit = true;
                if (move != null) {
                    for (BattlePokemon missed : CurrentMove.missedTargets(move)) {
                        if (missed.getEntity() != null && missed.getEntity() == target) {
                            hit = false;
                        }
                    }
                }
            }
            SpikePayload payload = new SpikePayload(style, user.getId(), target == null ? -1 : target.getId(), hit,
                    user.getRandom().nextInt());
            for (ServerPlayer player : world.players()) {
                if (player.distanceToSqr(user) <= RANGE * RANGE && Platform.get().canSend(player, SpikePayload.ID)) {
                    Platform.get().send(player, payload);
                }
            }
            return DoubleValue.ONE;
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                LOGGER.warn("A stone spike effect failed; the move plays without it", t);
            }
            return DoubleValue.ZERO;
        }
    }

    /** The first entity in a MoLang value other than the user: an entity struct, or a list (q.targets) of them. */
    private static Entity entity(MoValue value, Entity user, int depth) {
        if (value instanceof ObjectValue<?> object) {
            return object.getObj() instanceof Entity entity && entity != user ? entity : null;
        }
        if (value instanceof VariableStruct list && depth < 2) {
            for (MoValue element : list.getMap().values()) {
                Entity found = entity(element, user, depth + 1);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
