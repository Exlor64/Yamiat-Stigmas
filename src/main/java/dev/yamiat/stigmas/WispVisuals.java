package dev.yamiat.stigmas;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * A small world-space flame sculpture and its spark particles. Rendering them together, rather
 * than spawning anonymous vanilla particles, allows instant camera-specific visibility and
 * prevents the owner's leftover particles from obscuring first-person building.
 */
final class WispVisuals {
    private static final int SIDES = 12;
    private static final double CENTER_HEIGHT = 0.95;
    private static final double MAX_DISTANCE_SQUARED = 96 * 96;
    private static final Map<UUID, Trail> TRAILS = new HashMap<>();
    private static ClientLevel level;
    private static long tick;

    // The curved, tapered flame silhouette, from bottom to tip. Radius is in blocks.
    private static final float[] HEIGHT = {-.32f, -.24f, -.10f, .06f, .20f, .32f, .45f};
    private static final float[] RADIUS = {0f, .13f, .235f, .25f, .18f, .095f, 0f};
    private static final float[] CURVE = {0f, -.02f, -.025f, 0f, .045f, .09f, .145f};
    private static final int[][] COLORS = {
        {255, 160, 52}, {255, 191, 78}, {255, 237, 155}, {255, 255, 229},
        {255, 245, 171}, {255, 206, 92}, {255, 176, 62}
    };

    private WispVisuals() {}
    private record Spark(Vec3 position, long born, double phase) {}
    private static final class Trail {
        Vec3 previous;
        final ArrayDeque<Spark> sparks = new ArrayDeque<>();
    }

    static void clear() {
        TRAILS.clear();
        level = null;
        tick = 0;
    }

    static void tick(Minecraft mc) {
        if (level != mc.level) {
            clear();
            level = mc.level;
        }
        if (level == null) return;
        tick++;
        // Discard all visual history when a form ends or its player stops being tracked.
        TRAILS.keySet().removeIf(id -> !StigmaNetwork.clientIsWisp(id) || level.getPlayerByUUID(id) == null);
        for (Player player : level.players()) {
            if (!StigmaNetwork.clientIsWisp(player.getUUID()) || !player.isAlive()) {
                TRAILS.remove(player.getUUID());
                continue;
            }
            Trail trail = TRAILS.computeIfAbsent(player.getUUID(), id -> new Trail());
            Vec3 position = player.position().add(0, CENTER_HEIGHT, 0);
            if (trail.previous != null && WispVisualRules.breaksTrail(position.distanceToSqr(trail.previous))) {
                trail.sparks.clear(); // Teleports/corrections should not streak across the map.
            }
            trail.previous = position;
            while (!trail.sparks.isEmpty() && tick - trail.sparks.getFirst().born() >= WispVisualRules.TRAIL_LIFETIME) {
                trail.sparks.removeFirst();
            }
            if (tick % 2 == 0) {
                double phase = tick * 1.27 + player.getId();
                Vec3 offset = new Vec3(Math.cos(phase) * .21, -.12 + Math.sin(phase * .67) * .11, Math.sin(phase) * .21);
                trail.sparks.addLast(new Spark(position.add(offset), tick, phase));
                // A second smaller fleck gives the body a gently scattered tail.
                trail.sparks.addLast(new Spark(position.add(offset.scale(-.72)), tick, phase + 2.3));
            }
        }
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 camera = event.getCamera().getPosition();
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack pose = event.getPoseStack();
        var source = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.debugQuads();
        VertexConsumer buffer = null;
        for (Player player : mc.level.players()) {
            if (!player.isAlive() || !WispVisualRules.visible(StigmaNetwork.clientIsWisp(player.getUUID()),
                (event.getCamera().getEntity() == player || mc.player == player), firstPerson)) continue;
            Vec3 center = player.getPosition(partial).add(0, CENTER_HEIGHT, 0);
            if (camera.distanceToSqr(center) > MAX_DISTANCE_SQUARED) continue;
            if (buffer == null) buffer = source.getBuffer(type);
            double time = player.tickCount + partial + player.getId() * .37;
            pose.pushPose();
            pose.translate(center.x - camera.x, center.y - camera.y + .045 * Math.sin(time * .19), center.z - camera.z);
            flame(pose.last().pose(), buffer, time);
            // Two solid, floating gold flecks orbit the bright core.
            for (int i = 0; i < 2; i++) {
                double phase = time * .15 + i * Math.PI;
                spark(pose.last().pose(), buffer, Math.cos(phase) * .35, Math.sin(phase * 1.4) * .13,
                    Math.sin(phase) * .35, .037 + .006 * Math.sin(time * .4 + i), 255, 229, 140);
            }
            pose.popPose();

            Trail trail = level == mc.level ? TRAILS.get(player.getUUID()) : null;
            if (trail == null) continue;
            pose.pushPose();
            pose.translate(-camera.x, -camera.y, -camera.z);
            for (Spark fleck : trail.sparks) {
                double age = Math.max(0, tick - fleck.born() + partial);
                double life = WispVisualRules.sparkSize(age);
                if (life <= 0) continue;
                Vec3 p = fleck.position();
                double angle = fleck.phase() + age * .19;
                spark(pose.last().pose(), buffer,
                    p.x + Math.cos(angle) * age * .008,
                    p.y - age * .011,
                    p.z + Math.sin(angle) * age * .008,
                    .049 * life, 255, 154 + (int)(90 * life), 45 + (int)(150 * life));
            }
            pose.popPose();
        }
        if (buffer != null) source.endBatch(type);
    }

    private static void flame(org.joml.Matrix4f matrix, VertexConsumer buffer, double time) {
        double spin = time * .065;
        double pulse = 1 + .045 * Math.sin(time * .32);
        for (int ring = 0; ring < HEIGHT.length - 1; ring++) {
            for (int side = 0; side < SIDES; side++) {
                // Adjacent facets have slightly different shades, so the luminous body still
                // has a physical 3D surface rather than reading as a flat white billboard.
                double shade = .91 + .09 * Math.cos((side + .5) * Math.PI * 2 / SIDES - .65);
                flameVertex(matrix, buffer, ring, side, spin, pulse, shade, time);
                flameVertex(matrix, buffer, ring + 1, side, spin, pulse, shade, time);
                flameVertex(matrix, buffer, ring + 1, side + 1, spin, pulse, shade, time);
                flameVertex(matrix, buffer, ring, side + 1, spin, pulse, shade, time);
            }
        }
    }

    private static void flameVertex(org.joml.Matrix4f matrix, VertexConsumer buffer, int ring, int side,
                                    double spin, double pulse, double shade, double time) {
        double angle = spin + side * Math.PI * 2 / SIDES;
        double curve = CURVE[ring] * (1 + .22 * Math.sin(time * .26));
        double x = (Math.cos(angle) * RADIUS[ring] + Math.cos(spin) * curve) * pulse;
        double z = (Math.sin(angle) * RADIUS[ring] + Math.sin(spin) * curve) * pulse;
        double y = HEIGHT[ring] * (2 - pulse);
        int[] color = COLORS[ring];
        vertex(matrix, buffer, x, y, z, (int)(color[0] * shade), (int)(color[1] * shade), (int)(color[2] * shade));
    }

    /** Tiny tapered octahedra; shrinking instead of alpha blending keeps the trail depth-correct. */
    private static void spark(org.joml.Matrix4f matrix, VertexConsumer buffer, double x, double y, double z,
                              double size, int r, int g, int b) {
        for (int side = 0; side < 4; side++) {
            double a = side * Math.PI / 2, next = (side + 1) * Math.PI / 2;
            double ax = x + Math.cos(a) * size, az = z + Math.sin(a) * size;
            double bx = x + Math.cos(next) * size, bz = z + Math.sin(next) * size;
            vertex(matrix, buffer, x, y + size * 1.5, z, r, g, b);
            vertex(matrix, buffer, bx, y, bz, r, g, b);
            vertex(matrix, buffer, ax, y, az, r, g, b);
            vertex(matrix, buffer, ax, y, az, r, g, b);
            vertex(matrix, buffer, x, y - size * 1.5, z, r, g, b);
            vertex(matrix, buffer, ax, y, az, r, g, b);
            vertex(matrix, buffer, bx, y, bz, r, g, b);
            vertex(matrix, buffer, bx, y, bz, r, g, b);
        }
    }

    private static void vertex(org.joml.Matrix4f matrix, VertexConsumer buffer, double x, double y, double z,
                               int r, int g, int b) {
        buffer.addVertex(matrix, (float)x, (float)y, (float)z).setColor(r, g, b, 255);
    }
}
