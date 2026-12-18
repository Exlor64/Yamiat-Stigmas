package dev.yamiat.stigmas;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.BlockPos;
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

    public record BuildStart(int token) implements CustomPacketPayload {
        public static final Type<BuildStart> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YamiatStigmas.ID, "build_start"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BuildStart> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, BuildStart::token, BuildStart::new);
        @Override public Type<BuildStart> type() { return TYPE; }
    }
    public record BuildReady(int token, BlockPos start, int face, double reach, int maxDepth, int maxBlocks) implements CustomPacketPayload {
        public static final Type<BuildReady> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YamiatStigmas.ID, "build_ready"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BuildReady> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BuildReady::token, BlockPos.STREAM_CODEC, BuildReady::start, ByteBufCodecs.VAR_INT, BuildReady::face,
            ByteBufCodecs.DOUBLE, BuildReady::reach, ByteBufCodecs.VAR_INT, BuildReady::maxDepth, ByteBufCodecs.VAR_INT, BuildReady::maxBlocks,
            BuildReady::new);
        @Override public Type<BuildReady> type() { return TYPE; }
    }
    public record BuildPoint(int token, BlockPos point, int face) implements CustomPacketPayload {
        public static final Type<BuildPoint> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YamiatStigmas.ID, "build_point"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BuildPoint> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BuildPoint::token, BlockPos.STREAM_CODEC, BuildPoint::point, ByteBufCodecs.VAR_INT, BuildPoint::face, BuildPoint::new);
        @Override public Type<BuildPoint> type() { return TYPE; }
    }
    public record BuildFinish(int token, int depth, int mode) implements CustomPacketPayload {
        public static final Type<BuildFinish> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YamiatStigmas.ID, "build_finish"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BuildFinish> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BuildFinish::token, ByteBufCodecs.VAR_INT, BuildFinish::depth, ByteBufCodecs.VAR_INT, BuildFinish::mode, BuildFinish::new);
        @Override public Type<BuildFinish> type() { return TYPE; }
    }
    public record BuildCancel(int token) implements CustomPacketPayload {
        public static final Type<BuildCancel> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(YamiatStigmas.ID, "build_cancel"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BuildCancel> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, BuildCancel::token, BuildCancel::new);
        @Override public Type<BuildCancel> type() { return TYPE; }
    }

    // Used on the client game thread only; no client-only Minecraft classes appear in common code.
    private static final Set<UUID> CLIENT_WISPS = new HashSet<>();
    public static boolean clientIsWisp(UUID player) { return CLIENT_WISPS.contains(player); }
    private static BuildReady clientReady;
    public static BuildReady takeBuildReady() { BuildReady ready = clientReady; clientReady = null; return ready; }
    public static void clearClientState() { CLIENT_WISPS.clear(); clientReady = null; }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("3");
        registrar.playToServer(Toggle.TYPE, Toggle.CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player) StigmaController.toggle(player);
        });
        registrar.playToServer(BuildStart.TYPE, BuildStart.CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player) StigmaController.beginBuild(player, message.token());
        });
        registrar.playToServer(BuildPoint.TYPE, BuildPoint.CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player) StigmaController.buildPoint(player, message.token(), message.point(), message.face());
        });
        registrar.playToServer(BuildFinish.TYPE, BuildFinish.CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player) StigmaController.finishBuild(player, message.token(), message.depth(), message.mode());
        });
        registrar.playToServer(BuildCancel.TYPE, BuildCancel.CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player) StigmaController.cancelBuild(player, message.token());
        });
        registrar.playToClient(BuildReady.TYPE, BuildReady.CODEC, (message, context) -> clientReady = message);
        registrar.playToClient(WispState.TYPE, WispState.CODEC, (message, context) -> {
            if (message.active()) CLIENT_WISPS.add(message.player());
            else CLIENT_WISPS.remove(message.player());
        });
    }
}
