package dev.yamiat.stigmas;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** All authoritative power transitions run on the server thread. */
public final class StigmaController {
    private static final Map<UUID, ActiveStigma> ACTIVE = new HashMap<>();
    private static final Map<UUID, Long> LAST_TOGGLE = new HashMap<>();
    private StigmaController() {}

    public static boolean active(ServerPlayer player) { return ACTIVE.containsKey(player.getUUID()); }

    public static boolean blocksInteraction(ServerPlayer player) {
        ActiveStigma activation = ACTIVE.get(player.getUUID());
        return activation != null && activation.blocksInteraction();
    }

    public static void login(ServerPlayer player) {
        SkyboundArchitect.recoverFlight(player);
        StigmaData.get(player.server).bindInitialOwner(player);
        for (var e : ACTIVE.entrySet()) {
            if (e.getValue().type() == StigmaType.SKYBOUND_ARCHITECT) {
                PacketDistributor.sendToPlayer(player, new StigmaNetwork.WispState(e.getKey(), true));
            }
        }
    }

    public static void toggle(ServerPlayer player) {
        if (!player.isAlive()) return;
        long now = player.server.overworld().getGameTime();
        Long last = LAST_TOGGLE.putIfAbsent(player.getUUID(), now);
        if (last != null && now - last < 5) return;
        LAST_TOGGLE.put(player.getUUID(), now);
        if (active(player)) {
            stop(player, "Stigma deactivated.");
            return;
        }
        StigmaData data = StigmaData.get(player.server);
        StigmaType type = data.ownedBy(player.getUUID());
        if (type == null) {
            player.displayClientMessage(Component.literal("You do not possess a Stigma."), true);
            return;
        }
        StigmaConfig.Settings settings = StigmaConfig.settings(type);
        data.setEnergy(type, data.energy(type));
        if (data.energy(type) <= 0 || data.energy(type) < settings.drain().get() / 20.0) {
            player.displayClientMessage(Component.literal("Not enough Stigma energy."), true);
            return;
        }
        if (player.isPassenger() || player.isSpectator() || player.isSleeping()) return;
        ActiveStigma activation = switch (type) {
            case SKYBOUND_ARCHITECT -> new SkyboundArchitect(player);
        };
        ACTIVE.put(player.getUUID(), activation);
        if (type == StigmaType.SKYBOUND_ARCHITECT) {
            PacketDistributor.sendToAllPlayers(new StigmaNetwork.WispState(player.getUUID(), true));
        }
        player.displayClientMessage(Component.literal(type.displayName + " activated."), true);
    }

    public static void tick(ServerPlayer player) {
        StigmaData data = StigmaData.get(player.server);
        StigmaType type = data.ownedBy(player.getUUID());
        ActiveStigma activation = ACTIVE.get(player.getUUID());
        if (activation != null && (activation.type() != type || !player.isAlive())) {
            stop(player, null);
            activation = null;
        }
        if (type == null || !player.isAlive()) return;
        StigmaConfig.Settings cfg = StigmaConfig.settings(type);
        double energy = StigmaRules.clampEnergy(data.energy(type), cfg.capacity().get());
        if (activation != null) {
            if (energy <= 0 || energy < cfg.drain().get() / 20.0) {
                data.setEnergy(type, energy);
                stop(player, "Stigma energy depleted.");
            } else if (!activation.tick(player)) {
                stop(player, "Stigma ended.");
            } else {
                energy = StigmaRules.tickEnergy(energy, cfg.capacity().get(), true, cfg.drain().get(), cfg.regen().get());
                data.setEnergy(type, energy);
                if (energy <= 0) stop(player, "Stigma energy depleted.");
            }
        } else {
            data.setEnergy(type, StigmaRules.tickEnergy(energy, cfg.capacity().get(), false, cfg.drain().get(), cfg.regen().get()));
        }

        if (player.tickCount % 10 == 0 && (active(player) || data.energy(type) < cfg.capacity().get())) {
            player.displayClientMessage(Component.literal(String.format(Locale.ROOT, "%s %s | Stigma energy %.1f / %.1f",
                type.displayName, active(player) ? "[Active]" : "[Inactive]", data.energy(type), cfg.capacity().get())), true);
        }
    }

    public static void stop(ServerPlayer player, String reason) {
        ActiveStigma activation = ACTIVE.remove(player.getUUID());
        if (activation == null) return;
        activation.stop(player);
        if (activation.type() == StigmaType.SKYBOUND_ARCHITECT) {
            PacketDistributor.sendToAllPlayers(new StigmaNetwork.WispState(player.getUUID(), false));
        }
        if (reason != null) player.displayClientMessage(Component.literal(reason), true);
    }

    public static void logout(ServerPlayer player) {
        stop(player, null);
        LAST_TOGGLE.remove(player.getUUID());
    }

    public static void clear() {
        ACTIVE.clear();
        LAST_TOGGLE.clear();
    }
}
