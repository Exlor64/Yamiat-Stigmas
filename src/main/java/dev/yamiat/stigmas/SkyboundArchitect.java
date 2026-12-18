package dev.yamiat.stigmas;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.GameType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** A collision-respecting wisp, tethered to a fixed activation center in three dimensions. */
public final class SkyboundArchitect implements ActiveStigma {
    private static final DustParticleOptions LIGHT = new DustParticleOptions(new Vector3f(1.0f, 0.95f, 0.70f), 1.35f);
    final SkyboundBuilding building = new SkyboundBuilding();
    private final ResourceKey<Level> dimension;
    private final Vec3 anchor;
    private Vec3 lastValid;
    private static final String FLIGHT_MARKER = "yamiat_stigmas_wisp_flight";
    private final GameType startingMode;

    public SkyboundArchitect(ServerPlayer player) {
        anchor = player.position();
        lastValid = anchor;
        dimension = player.level().dimension();
        Abilities abilities = player.getAbilities();
        startingMode = player.gameMode.getGameModeForPlayer();
        CompoundTag marker = new CompoundTag();
        marker.putBoolean("mayFly", abilities.mayfly);
        marker.putBoolean("flying", abilities.flying);
        marker.putString("gameMode", startingMode.getName());
        player.getPersistentData().put(FLIGHT_MARKER, marker);
        player.stopUsingItem();
        abilities.mayfly = true;
        abilities.flying = true;
        player.onUpdateAbilities();
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public StigmaType type() { return StigmaType.SKYBOUND_ARCHITECT; }

    @Override
    public boolean blocksInteraction() { return true; }

    @Override
    public boolean tick(ServerPlayer player) {
        if (!dimension.equals(player.level().dimension()) || player.isPassenger() || player.isSpectator() || startingMode != player.gameMode.getGameModeForPlayer()) return false;
        Abilities abilities = player.getAbilities();
        if (!abilities.mayfly || !abilities.flying) {
            abilities.mayfly = true;
            abilities.flying = true;
            player.onUpdateAbilities();
        }
        player.fallDistance = 0;
        double radius = StigmaConfig.skyboundRadius();
        Vec3 offset = player.position().subtract(anchor);
        double distance = offset.length();
        if (distance > radius) {
            Vec3 goal = anchor.add(offset.scale(StigmaRules.radiusFactor(distance, radius)));
            if (!player.level().noCollision(player, player.getBoundingBox().move(goal.subtract(player.position())))) {
                goal = lastValid.distanceTo(anchor) <= radius && player.level().noCollision(player, player.getBoundingBox().move(lastValid.subtract(player.position())))
                    ? lastValid : anchor;
                if (!player.level().noCollision(player, player.getBoundingBox().move(goal.subtract(player.position())))) {
                    // The anchor was blocked after activation; end instead of placing the player inside a block.
                    return false;
                }
            }
            player.teleportTo(goal.x, goal.y, goal.z);
            Vec3 radial = offset.normalize();
            Vec3 velocity = player.getDeltaMovement();
            double outward = velocity.dot(radial);
            if (outward > 0) player.setDeltaMovement(velocity.subtract(radial.scale(outward)));
            lastValid = goal;
        } else if (player.level().noCollision(player, player.getBoundingBox())) {
            lastValid = player.position();
        }
        if (player.tickCount % 2 == 0) {
            double y = player.getY() + 0.95;
            player.serverLevel().sendParticles(LIGHT, player.getX(), y, player.getZ(), 5, 0.10, 0.10, 0.10, 0);
            player.serverLevel().sendParticles(ParticleTypes.END_ROD, player.getX(), y, player.getZ(), 2, 0.06, 0.06, 0.06, 0.025);
        }
        return true;
    }

    /** Also called on login, recovering cleanly if a server stopped without sending teardown. */
    public static void recoverFlight(ServerPlayer player) {
        CompoundTag persistent = player.getPersistentData();
        if (!persistent.contains(FLIGHT_MARKER)) return;
        CompoundTag marker = persistent.getCompound(FLIGHT_MARKER);
        Abilities abilities = player.getAbilities();
        boolean sameMode = player.gameMode.getGameModeForPlayer().getName().equals(marker.getString("gameMode"));
        if (sameMode) {
            abilities.mayfly = marker.getBoolean("mayFly");
            abilities.flying = abilities.mayfly && marker.getBoolean("flying");
        } else {
            abilities.mayfly = player.isCreative() || player.isSpectator();
            abilities.flying = player.isSpectator();
        }
        persistent.remove(FLIGHT_MARKER);
        player.onUpdateAbilities();
    }

    @Override
    public void stop(ServerPlayer player) {
        recoverFlight(player);
        player.fallDistance = 0;
    }
}
