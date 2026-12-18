package dev.yamiat.stigmas;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** All authoritative power transitions run on the server thread. */
public final class StigmaController {
    private static final Map<UUID, ActiveStigma> ACTIVE = new HashMap<>();
    private static final Map<UUID, Long> LAST_TOGGLE = new HashMap<>();
    private static final TestStigmaSessions TESTS = new TestStigmaSessions();
    private StigmaController() {}

    public static boolean active(ServerPlayer player) { return ACTIVE.containsKey(player.getUUID()); }

    public static boolean testing(ServerPlayer player) { return TESTS.get(player.getUUID()) != null; }

    public static StigmaType effectiveType(ServerPlayer player, StigmaData data) {
        return TESTS.effectiveType(player.getUUID(), data.ownedBy(player.getUUID()));
    }

    public static double energy(ServerPlayer player, StigmaData data, StigmaType type) {
        TestStigmaSessions.Session test = TESTS.get(player.getUUID());
        return test != null ? test.energy() : data.energy(type);
    }

    public static void setEnergy(ServerPlayer player, StigmaData data, StigmaType type, double value) {
        TestStigmaSessions.Session test = TESTS.get(player.getUUID());
        if (test != null) test.setEnergy(value, StigmaConfig.settings(type).capacity().get());
        else data.setEnergy(type, value);
    }

    public static void grantTest(ServerPlayer player, StigmaType type) {
        stop(player, null);
        TESTS.grant(player.getUUID(), type, StigmaConfig.settings(type).capacity().get());
        LAST_TOGGLE.remove(player.getUUID());
    }

    public static boolean clearTest(ServerPlayer player) {
        if (!testing(player)) return false;
        stop(player, null);
        TESTS.clear(player.getUUID());
        LAST_TOGGLE.remove(player.getUUID());
        return true;
    }

    private static void verifyTestPermission(ServerPlayer player) {
        if (testing(player) && !player.createCommandSourceStack().hasPermission(2)) {
            clearTest(player);
            player.displayClientMessage(Component.literal("Stigma test access removed."), true);
        }
    }

    private static SkyboundBuilding building(ServerPlayer player) {
        verifyTestPermission(player);
        if (!player.isAlive() || effectiveType(player, StigmaData.get(player.server)) != StigmaType.SKYBOUND_ARCHITECT) return null;
        return ACTIVE.get(player.getUUID()) instanceof SkyboundArchitect skybound ? skybound.building : null;
    }

    public static void beginBuild(ServerPlayer player, int token) {
        SkyboundBuilding building = building(player);
        if (building != null) building.begin(player, token);
        else PacketDistributor.sendToPlayer(player, new StigmaNetwork.BuildReady(token, BlockPos.ZERO, 0, 0, 0, 0));
    }
    public static void buildPoint(ServerPlayer player, int token, BlockPos target, int face) {
        SkyboundBuilding building = building(player);
        if (building != null) building.point(player, token, target, face);
    }
    public static void finishBuild(ServerPlayer player, int token, int depth, int mode) {
        SkyboundBuilding building = building(player);
        if (building != null) building.finish(player, token, depth, mode);
    }
    public static void cancelBuild(ServerPlayer player, int token) {
        SkyboundBuilding building = building(player);
        if (building != null) building.cancel(token);
    }
    public static boolean permitsBuildClick(ServerPlayer player, PlayerInteractEvent.RightClickBlock event) {
        return ACTIVE.get(player.getUUID()) instanceof SkyboundArchitect skybound && skybound.building.permitsClick(event);
    }
    public static void validateBuildPlacement(ServerPlayer player, BlockEvent.EntityPlaceEvent event) {
        if (ACTIVE.get(player.getUUID()) instanceof SkyboundArchitect skybound) skybound.building.validatePlacement(event);
    }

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
        verifyTestPermission(player);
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
        StigmaType type = effectiveType(player, data);
        if (type == null) {
            player.displayClientMessage(Component.literal("You do not possess a Stigma."), true);
            return;
        }
        StigmaConfig.Settings settings = StigmaConfig.settings(type);
        setEnergy(player, data, type, energy(player, data, type));
        if (energy(player, data, type) <= 0 || energy(player, data, type) < settings.drain().get() / 20.0) {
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
        verifyTestPermission(player);
        StigmaData data = StigmaData.get(player.server);
        StigmaType type = effectiveType(player, data);
        ActiveStigma activation = ACTIVE.get(player.getUUID());
        if (activation != null && (activation.type() != type || !player.isAlive())) {
            stop(player, null);
            activation = null;
        }
        if (type == null || !player.isAlive()) return;
        StigmaConfig.Settings cfg = StigmaConfig.settings(type);
        double energy = StigmaRules.clampEnergy(energy(player, data, type), cfg.capacity().get());
        if (activation != null) {
            if (energy <= 0 || energy < cfg.drain().get() / 20.0) {
                setEnergy(player, data, type, energy);
                stop(player, "Stigma energy depleted.");
            } else if (!activation.tick(player)) {
                stop(player, "Stigma ended.");
            } else {
                energy = StigmaRules.tickEnergy(energy, cfg.capacity().get(), true, cfg.drain().get(), cfg.regen().get());
                setEnergy(player, data, type, energy);
                if (energy <= 0) stop(player, "Stigma energy depleted.");
            }
        } else {
            setEnergy(player, data, type, StigmaRules.tickEnergy(energy, cfg.capacity().get(), false, cfg.drain().get(), cfg.regen().get()));
        }

        if (player.tickCount % 10 == 0 && (active(player) || energy(player, data, type) < cfg.capacity().get())) {
            player.displayClientMessage(Component.literal(String.format(Locale.ROOT, "%s %s | Stigma energy %.1f / %.1f",
                (testing(player) ? "[Test] " : "") + type.displayName, active(player) ? "[Active]" : "[Inactive]", energy(player, data, type), cfg.capacity().get())), true);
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
        TESTS.clear(player.getUUID());
        LAST_TOGGLE.remove(player.getUUID());
    }

    public static void clear() {
        ACTIVE.clear();
        LAST_TOGGLE.clear();
        TESTS.clearAll();
    }
}
