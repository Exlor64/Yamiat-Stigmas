package dev.yamiat.stigmas;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class StigmaEvents {
    private StigmaEvents() {}

    @SubscribeEvent public static void commands(RegisterCommandsEvent event) { StigmaCommands.register(event.getDispatcher()); }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) StigmaController.tick(player);
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) StigmaController.login(player);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) StigmaController.logout(player);
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) StigmaController.stop(player, null);
    }
    @SubscribeEvent public static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) StigmaController.stop(player, null);
    }
    @SubscribeEvent public static void shutdown(ServerStoppingEvent event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) StigmaController.stop(player, null);
        StigmaController.clear();
    }

    private static boolean blocked(PlayerEvent event) {
        return event.getEntity() instanceof ServerPlayer player && StigmaController.blocksInteraction(player);
    }
    @SubscribeEvent public static void attack(AttackEntityEvent event) { if (blocked(event)) event.setCanceled(true); }
    @SubscribeEvent public static void mine(PlayerInteractEvent.LeftClickBlock event) { if (blocked(event)) event.setCanceled(true); }
    @SubscribeEvent public static void useBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && blocked(event) && !StigmaController.permitsBuildClick(player, event)) event.setCanceled(true);
    }
    @SubscribeEvent public static void buildPlacement(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) StigmaController.validateBuildPlacement(player, event);
    }
    @SubscribeEvent public static void useItem(PlayerInteractEvent.RightClickItem event) { if (blocked(event)) event.setCanceled(true); }
    @SubscribeEvent public static void interact(PlayerInteractEvent.EntityInteract event) { if (blocked(event)) event.setCanceled(true); }
    @SubscribeEvent public static void interactSpecific(PlayerInteractEvent.EntityInteractSpecific event) { if (blocked(event)) event.setCanceled(true); }
}
