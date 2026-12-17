package _1dknone.cobblemon_extra_move_animation.client.slash;

import _1dknone.cobblemon_extra_move_animation.slash.SlashPayload;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Client half of the slash effects (X-Scissor): loads the slash styles, starts the blades when the server says a
 * move cuts with them, and draws the ones in progress after the world's entities.
 *
 * <p>The blades are an extra on top of the move's JSON effects (particles, animations, sounds), so if anything
 * here goes wrong they switch off for the session and the moves play on without them.
 */
public final class SlashClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("cobblemon_extra_move_animation");
    private static final String FOLDER = "slash_effects";
    /** More at once than any battle needs: a stray flood of packets can't pile up blades without end. */
    private static final int MAX_SEQUENCES = 16;

    private static final List<SlashSequence> SEQUENCES = new ArrayList<>();
    private static final Map<ResourceLocation, SlashStyle> STYLES = new HashMap<>();
    private static final Set<ResourceLocation> MISSING = new HashSet<>();
    private static boolean disabled;

    private SlashClient() {
    }

    /** Forgets the blades in progress, e.g. when the player leaves the world. */
    public static void clear() {
        SEQUENCES.clear();
    }

    /** Reads every {@code assets/<namespace>/slash_effects/<name>.json} as the style {@code <namespace>:<name>}. */
    public static void loadStyles(ResourceManager manager) {
        STYLES.clear();
        MISSING.clear();
        for (Map.Entry<ResourceLocation, Resource> entry : manager.listResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
            ResourceLocation file = entry.getKey();
            String path = file.getPath();
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), path.substring(FOLDER.length() + 1, path.length() - ".json".length()));
            try (Reader reader = entry.getValue().openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                STYLES.put(id, SlashStyle.parse(json));
            } catch (Exception e) {
                LOGGER.warn("Couldn't read the slash style {}; moves using it play without their blades", file, e);
            }
        }
    }

    public static void start(Minecraft client, SlashPayload payload) {
        if (disabled || client.level == null) {
            return;
        }
        SlashStyle style = STYLES.get(payload.style());
        if (style == null) {
            if (MISSING.add(payload.style())) {
                LOGGER.warn("No slash style {}; the move plays without its blades", payload.style());
            }
            return;
        }
        try {
            if (SEQUENCES.size() >= MAX_SEQUENCES) {
                SEQUENCES.remove(0);
            }
            SEQUENCES.add(new SlashSequence(client.level, style, payload));
        } catch (Throwable t) {
            fail(t);
        }
    }

    public static void tick(Minecraft client) {
        if (SEQUENCES.isEmpty() || client.isPaused()) {
            return;
        }
        try {
            SEQUENCES.removeIf(sequence -> !sequence.tick(client));
        } catch (Throwable t) {
            fail(t);
        }
    }

    public static void render(PoseStack poseStack, MultiBufferSource consumers, Vec3 camera, float tickDelta) {
        if (SEQUENCES.isEmpty() || consumers == null) {
            return;
        }
        try {
            for (SlashSequence sequence : SEQUENCES) {
                sequence.render(poseStack, consumers, camera, tickDelta);
            }
        } catch (Throwable t) {
            fail(t);
        }
    }

    private static void fail(Throwable t) {
        disabled = true;
        SEQUENCES.clear();
        LOGGER.warn("The slash effects ran into an error and are off for this session", t);
    }
}
