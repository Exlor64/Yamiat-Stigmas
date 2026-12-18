package dev.yamiat.stigmas;

import net.minecraft.server.level.ServerPlayer;

/** Per-activation behavior; the controller owns authorization, energy and teardown. */
public interface ActiveStigma {
    StigmaType type();
    /** Return false to end the transformation safely. */
    boolean tick(ServerPlayer player);
    void stop(ServerPlayer player);
    default boolean blocksInteraction() { return false; }
}
