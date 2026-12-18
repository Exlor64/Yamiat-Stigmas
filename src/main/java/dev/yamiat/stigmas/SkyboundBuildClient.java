package dev.yamiat.stigmas;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Local drawing feedback. The server owns the clicked anchor and final placement. */
final class SkyboundBuildClient {
    private static ArchitectShapes.Mode mode = ArchitectShapes.Mode.FREEHAND;
    private static int counter, token, depth = 1, awaitTicks;
    private static boolean requireRelease, releasedWhilePending;
    private static StigmaNetwork.BuildReady ready;
    private static ArchitectStroke stroke;
    private static ArchitectSurfaceStroke surface;
    private static ArchitectSurfaceStroke.Plan plan;
    private static ItemStack template = ItemStack.EMPTY;

    private SkyboundBuildClient() {}

    private static boolean active(Minecraft mc) {
        return mc.player != null && mc.level != null && StigmaNetwork.clientIsWisp(mc.player.getUUID());
    }

    static void begin(Minecraft mc) {
        if (!active(mc) || mc.screen != null || requireRelease || token != 0 || !(mc.player.getMainHandItem().getItem() instanceof BlockItem)) return;
        requireRelease = true;
        counter = counter == Integer.MAX_VALUE ? 1 : counter + 1;
        token = counter;
        depth = 1;
        awaitTicks = 0;
        releasedWhilePending = false;
        template = mc.player.getMainHandItem().copyWithCount(1);
        PacketDistributor.sendToServer(new StigmaNetwork.BuildStart(token));
    }

    static void tick(Minecraft mc) {
        if (!mc.options.keyUse.isDown()) requireRelease = false;
        StigmaNetwork.BuildReady received = StigmaNetwork.takeBuildReady();
        if (!active(mc) || mc.screen != null) {
            if (token != 0) cancel(mc);
            return;
        }
        if (token == 0) return;
        if (!ItemStack.isSameItemSameComponents(template, mc.player.getMainHandItem())) {
            cancel(mc);
            return;
        }
        if (received != null && received.token() == token) {
            if (received.maxBlocks() <= 0 || received.maxDepth() <= 0) {
                reset();
                return;
            }
            ready = received;
            depth = Math.min(depth, ready.maxDepth());
            stroke = new ArchitectStroke(ArchitectGeometry.cell(ready.start()), ArchitectGeometry.axis(face()), ready.maxBlocks());
            surface = new ArchitectSurfaceStroke(ArchitectGeometry.surface(ready.start(), face()), ready.maxBlocks());
            refresh();
        }
        if (ready == null) {
            if (!mc.options.keyUse.isDown()) releasedWhilePending = true;
            if (++awaitTicks > 60) cancel(mc);
            return;
        }
        if (!releasedWhilePending) {
            Vec3 eye = mc.player.getEyePosition();
            // Track the original plane for geometrical modes and the actual hit faces for
            // freehand. Both stay current so Ctrl+scroll can switch modes mid-drawing.
            BlockPos target = ArchitectGeometry.project(eye, mc.player.getLookAngle(), ready.start(), face(), ready.reach());
            boolean changed = false;
            if (target != null && !ArchitectGeometry.cell(target).equals(stroke.last())) {
                ArchitectStroke.Cell last = stroke.last();
                stroke.append(ArchitectGeometry.cell(target), c -> ArchitectGeometry.within(eye, ArchitectGeometry.pos(c), ready.reach()));
                if (!last.equals(stroke.last())) {
                    PacketDistributor.sendToServer(new StigmaNetwork.BuildPoint(token, target, -1));
                    changed = true;
                }
            }
            HitResult hit = mc.player.pick(ready.reach(), 1.0f, false);
            if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
                var sample = ArchitectGeometry.surface(block);
                if (!sample.equals(surface.last()) && surface.append(sample, c -> ArchitectGeometry.surfaceAllowed(mc.level, eye, c, ready.reach()))) {
                    PacketDistributor.sendToServer(new StigmaNetwork.BuildPoint(token, ArchitectGeometry.pos(sample.cell()), block.getDirection().get3DDataValue()));
                    changed = true;
                }
            }
            if (changed) refresh();
        }
        if (!mc.options.keyUse.isDown() || releasedWhilePending) {
            if (plan != null && plan.valid()) PacketDistributor.sendToServer(new StigmaNetwork.BuildFinish(token, depth, mode.ordinal()));
            else {
                PacketDistributor.sendToServer(new StigmaNetwork.BuildCancel(token));
                mc.player.displayClientMessage(Component.literal("Drawing exceeds the build limits."), true);
            }
            reset();
        }
    }

    static void scroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!active(mc) || mc.screen != null || event.getScrollDeltaY() == 0) return;
        int direction = event.getScrollDeltaY() > 0 ? 1 : -1;
        int steps = Math.min(10, Math.max(1, (int) Math.round(Math.abs(event.getScrollDeltaY()))));
        long window = mc.getWindow().getWindow();
        boolean control = InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL) || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL);
        if (control) {
            for (int i = 0; i < steps; i++) mode = mode.step(direction);
            if (ready != null) refresh();
            mc.player.displayClientMessage(Component.literal("Skybound Architect | " + mode.label), true);
            event.setCanceled(true);
        } else if (token != 0) {
            int max = ready == null ? 32 : ready.maxDepth();
            depth = Math.max(1, Math.min(max, depth + direction * steps));
            if (ready != null) refresh();
            event.setCanceled(true);
        }
    }

    private static Direction face() { return Direction.from3DDataValue(ready.face()); }

    private static void refresh() {
        plan = mode == ArchitectShapes.Mode.FREEHAND
            ? surface.plan(depth, ready.maxDepth(), ready.maxBlocks())
            : ArchitectSurfaceStroke.Plan.planar(ArchitectShapes.plan(stroke, ArchitectGeometry.cell(ready.start()), ArchitectGeometry.axis(face()),
                ArchitectGeometry.sign(face()), depth, ready.maxDepth(), ready.maxBlocks(), mode), ArchitectGeometry.axis(face()), ArchitectGeometry.sign(face()));
    }

    static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !active(mc) || plan == null || ready == null) return;
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition(), eye = mc.player.getEyePosition();
        var source = mc.renderBuffers().bufferSource();
        var buffer = source.getBuffer(RenderType.lines());
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        // Per-block preview shows curved outlines, sloped roofs and empty interiors accurately.
        for (var placement : plan.placements()) {
            BlockPos pos = ArchitectGeometry.pos(placement.cell());
            boolean allowed = plan.valid() && ArchitectGeometry.within(eye, pos, ready.reach())
                && mc.level.hasChunkAt(pos) && mc.level.getBlockState(pos).isAir();
            LevelRenderer.renderLineBox(pose, buffer, new AABB(pos).inflate(0.002), 1f, allowed ? 0.84f : 0.18f, allowed ? 0.34f : 0.18f, 0.8f);
        }
        pose.popPose();
        source.endBatch(RenderType.lines());
    }

    static void hud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!active(mc) || mc.screen != null || mc.options.hideGui || !(mc.player.getMainHandItem().getItem() instanceof BlockItem)) return;
        var gui = event.getGuiGraphics();
        int center = gui.guiWidth() / 2, y = gui.guiHeight() - 66;
        String label = "Skybound Architect: " + mode.label;
        if (token != 0) label += " | Depth " + depth + (ready == null ? " | Selecting face..." : " | " + plan.placements().size() + (plan.valid() ? "" : "+") + " blocks");
        gui.drawCenteredString(mc.font, label, center, y, plan == null || plan.valid() ? 0xffffd579 : 0xffff5555);
        gui.drawCenteredString(mc.font, token == 0 ? "Hold use to draw | Ctrl + scroll: mode" : "Scroll: depth | Ctrl + scroll: mode | Release: build",
            center, y + 11, 0xffdddddd);
    }

    private static void cancel(Minecraft mc) {
        if (mc.getConnection() != null && token != 0) PacketDistributor.sendToServer(new StigmaNetwork.BuildCancel(token));
        reset();
    }
    private static void reset() {
        token = 0;
        ready = null;
        stroke = null;
        surface = null;
        plan = null;
        template = ItemStack.EMPTY;
        releasedWhilePending = false;
    }
    static void logout() { reset(); requireRelease = false; mode = ArchitectShapes.Mode.FREEHAND; }
}
