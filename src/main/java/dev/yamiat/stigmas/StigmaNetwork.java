package dev.yamiat.stigmas;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class StigmaNetwork {
    private StigmaNetwork() {}

    /** No client-supplied identity or effect parameters are accepted. */
    public record Toggle() implements CustomPacketPayload {
        public static final Type<Toggle> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YamiatStigmas.ID, "toggle"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Toggle> CODEC = StreamCodec.unit(new Toggle());
        @Override public Type<Toggle> type() { return TYPE; }
    }

    public record WispState(UUID player, boolean active) implements CustomPacketPayload {
        public static final Type<WispState> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YamiatStigmas.ID, "wisp_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WispState> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, WispState::player,
            ByteBufCodecs.BOOL, WispState::active,
            WispState::new
        );
        @Override public Type<WispState> type() { return TYPE; }
    }

    // Used on the client game thread only; no client-only Minecraft classes appear in common code.
    private static final Set<UUID> CLIENT_WISPS = new HashSet<>();
    public static boolean clientIsWisp(UUID player) { return CLIENT_WISPS.contains(player); }
    public static void clearClientState() { CLIENT_WISPS.clear(); }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(Toggle.TYPE, Toggle.CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player) StigmaController.toggle(player);
        });
        registrar.playToClient(WispState.TYPE, WispState.CODEC, (message, context) -> {
            if (message.active()) CLIENT_WISPS.add(message.player());
            else CLIENT_WISPS.remove(message.player());
        });
    }
}
