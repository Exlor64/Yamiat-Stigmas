package dev.yamiat.stigmas;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server-authoritative drawing session, tied to one Skybound activation. */
final class SkyboundBuilding {
    private Session session;
    private long lastStart = Long.MIN_VALUE;
    private long lastPointTick = Long.MIN_VALUE;
    private int pointsThisTick;
    private BlockPos permittedPlacement;
    private PlayerInteractEvent.RightClickBlock permittedClick;

    private record Session(int token, BlockPos start, Direction face, ItemStack template,
                           double reach, int maxDepth, int maxBlocks, ArchitectStroke stroke, ArchitectSurfaceStroke surface) {}

    void begin(ServerPlayer player, int token) {
        long now = player.serverLevel().getGameTime();
        if (token <= 0 || (lastStart != Long.MIN_VALUE && now - lastStart < 3)) {
            reject(player, token, "Wait a moment before starting another drawing.");
            return;
        }
        lastStart = now;
        session = null;
        if (!player.getAbilities().mayBuild || !(player.getMainHandItem().getItem() instanceof BlockItem)) {
            reject(player, token, "Hold a block in your main hand to draw.");
            return;
        }
        double reach = StigmaConfig.buildReach();
        HitResult hit = player.pick(reach, 1.0f, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) {
            reject(player, token, "Look at a block face within building reach.");
            return;
        }
        BlockPos start = block.getBlockPos().relative(block.getDirection());
        if (!ArchitectGeometry.within(player.getEyePosition(), start, reach) || !player.serverLevel().hasChunkAt(start)) {
            reject(player, token, "The starting cell is outside building reach.");
            return;
        }
        int depth = StigmaConfig.BUILD_MAX_DEPTH.get(), cap = StigmaConfig.BUILD_MAX_BLOCKS.get();
        session = new Session(token, start, block.getDirection(), player.getMainHandItem().copyWithCount(1),
            reach, depth, cap, new ArchitectStroke(ArchitectGeometry.cell(start), ArchitectGeometry.axis(block.getDirection()), cap),
            new ArchitectSurfaceStroke(ArchitectGeometry.surface(start, block.getDirection()), cap));
        PacketDistributor.sendToPlayer(player, new StigmaNetwork.BuildReady(token, start, block.getDirection().get3DDataValue(), reach, depth, cap));
    }

    private static void reject(ServerPlayer player, int token, String message) {
        PacketDistributor.sendToPlayer(player, new StigmaNetwork.BuildReady(token, BlockPos.ZERO, 0, 0, 0, 0));
        player.displayClientMessage(Component.literal(message), true);
    }

    void point(ServerPlayer player, int token, BlockPos target, int face) {
        Session s = session;
        if (s == null || s.token() != token) return;
        long now = player.serverLevel().getGameTime();
        if (now != lastPointTick) { lastPointTick = now; pointsThisTick = 0; }
        if (++pointsThisTick > 8) return;
        double reach = Math.min(s.reach(), StigmaConfig.buildReach());
        Vec3 eye = player.getEyePosition();
        if (!ArchitectGeometry.within(eye, target, reach)) return;
        if (face == -1) {
            s.stroke().append(ArchitectGeometry.cell(target), c -> ArchitectGeometry.within(eye, ArchitectGeometry.pos(c), reach));
        } else if (face >= 0 && face < 6) {
            var sample = ArchitectGeometry.surface(target, Direction.from3DDataValue(face));
            s.surface().append(sample, c -> ArchitectGeometry.surfaceAllowed(player.serverLevel(), eye, c, reach));
        }
    }

    void cancel(int token) {
        if (session != null && session.token() == token) session = null;
    }

    void finish(ServerPlayer player, int token, int layers, int modeId) {
        Session s = session;
        if (s == null || s.token() != token) return;
        session = null; // Consume the session before doing work; duplicate finish packets are harmless.
        if (!player.isAlive() || player.isSpectator() || !player.getAbilities().mayBuild
            || !ItemStack.isSameItemSameComponents(s.template(), player.getMainHandItem())) {
            player.displayClientMessage(Component.literal("Drawing canceled: held block changed or building is unavailable."), true);
            return;
        }
        int depthCap = Math.min(s.maxDepth(), StigmaConfig.BUILD_MAX_DEPTH.get());
        int countCap = Math.min(s.maxBlocks(), StigmaConfig.BUILD_MAX_BLOCKS.get());
        ArchitectShapes.Mode mode = ArchitectShapes.Mode.byId(modeId);
        ArchitectSurfaceStroke.Plan plan = mode == ArchitectShapes.Mode.FREEHAND
            ? s.surface().plan(layers, depthCap, countCap)
            : ArchitectSurfaceStroke.Plan.planar(ArchitectShapes.plan(s.stroke(), ArchitectGeometry.cell(s.start()), ArchitectGeometry.axis(s.face()),
                ArchitectGeometry.sign(s.face()), layers, depthCap, countCap, mode), ArchitectGeometry.axis(s.face()), ArchitectGeometry.sign(s.face()));
        if (!plan.valid()) {
            player.displayClientMessage(Component.literal("Drawing exceeds the build limits. Reduce its size or depth."), true);
            return;
        }
        double reach = Math.min(s.reach(), StigmaConfig.buildReach()), cost = StigmaConfig.BUILD_COST.get();
        StigmaData data = StigmaData.get(player.server);
        StigmaType type = StigmaType.SKYBOUND_ARCHITECT;
        int placed = 0;
        String shortage = "";
        Vec3 eye = player.getEyePosition();
        for (ArchitectSurfaceStroke.FaceCell cell : plan.placements()) {
            if (!StigmaController.active(player) || !player.isAlive()) { shortage = " (Stigma interrupted)"; break; }
            BlockPos target = ArchitectGeometry.pos(cell.cell());
            Direction placementFace = ArchitectGeometry.face(cell);
            // Never load chunks, replace existing blocks, place through spawn protection, or exceed reach.
            ServerLevel level = player.serverLevel();
            if (!ArchitectGeometry.within(eye, target, reach) || !level.hasChunkAt(target) || level.isOutsideBuildHeight(target)
                || !level.getWorldBorder().isWithinBounds(target) || !level.mayInteract(player, target) || !level.getBlockState(target).isAir()) continue;
            double energy = StigmaController.energy(player, data, type);
            if (energy <= 0 || energy + 1e-8 < cost) { shortage = " (energy depleted)"; break; }
            ItemStack material = findMaterial(player, s.template());
            if (material.isEmpty()) { shortage = " (out of blocks)"; break; }
            if (!player.mayUseItemAt(target, placementFace, material)) continue;
            if (place(player, target, placementFace, material)) {
                StigmaController.setEnergy(player, data, type, Math.max(0, energy - cost));
                placed++;
            }
        }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        player.displayClientMessage(Component.literal("Skybound Architect: placed " + placed + " / " + plan.placements().size() + " blocks" + shortage + "."), true);
        if (StigmaController.energy(player, data, type) <= 1e-8) StigmaController.stop(player, "Stigma energy depleted.");
    }

    /** Preserve the selected stack until every matching reserve stack has been exhausted. */
    private static ItemStack findMaterial(ServerPlayer player, ItemStack template) {
        Inventory inventory = player.getInventory();
        int slot = ArchitectStroke.firstReserveSlot(inventory.items.size(), inventory.selected, i -> {
            ItemStack stack = inventory.getItem(i);
            return !stack.isEmpty() && ItemStack.isSameItemSameComponents(template, stack);
        });
        if (slot >= 0) return inventory.getItem(slot);
        ItemStack offhand = player.getOffhandItem();
        if (!offhand.isEmpty() && ItemStack.isSameItemSameComponents(template, offhand)) return offhand;
        ItemStack held = player.getMainHandItem();
        return !held.isEmpty() && ItemStack.isSameItemSameComponents(template, held) ? held : ItemStack.EMPTY;
    }

    private boolean place(ServerPlayer player, BlockPos target, Direction face, ItemStack material) {
        Vec3 click = Vec3.atCenterOf(target).subtract(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
        BlockHitResult hit = new BlockHitResult(click, face, target, false);
        BlockPlaceContext context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, material, hit);
        if (!context.getClickedPos().equals(target)) return false;
        PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, target, hit);
        int before = material.getCount();
        permittedPlacement = target;
        permittedClick = event;
        try {
            // Deliberately allow only our exact synthetic click through the normal wisp interaction guard.
            NeoForge.EVENT_BUS.post(event);
            if (event.isCanceled() || event.getUseItem() == TriState.FALSE) return false;
            // NeoForge handles block snapshots, placement events, cancellation, rollback, consumption and stats.
            InteractionResult result = CommonHooks.onPlaceItemIntoWorld(context);
            if (!result.consumesAction() || player.serverLevel().getBlockState(target).isAir()) return false;
            // Even creative testers must supply physical blocks to this power.
            if (material.getCount() == before) material.shrink(1);
            return true;
        } finally {
            permittedPlacement = null;
            permittedClick = null;
        }
    }

    boolean permitsClick(PlayerInteractEvent.RightClickBlock event) { return event == permittedClick; }

    // A single planned cell cannot be used to place another position or a multi-block item.
    void validatePlacement(BlockEvent.EntityPlaceEvent event) {
        if (permittedPlacement == null) return;
        if (!event.getPos().equals(permittedPlacement)
            || (event instanceof BlockEvent.EntityMultiPlaceEvent multi && multi.getReplacedBlockSnapshots().stream()
                .anyMatch(s -> !s.getPos().equals(permittedPlacement)))) {
            event.setCanceled(true);
        }
    }
}
