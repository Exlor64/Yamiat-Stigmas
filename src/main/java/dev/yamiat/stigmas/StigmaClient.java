package dev.yamiat.stigmas;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class StigmaClient {
    private StigmaClient() {}

    private static final KeyMapping TOGGLE = new KeyMapping(
        "key.yamiat_stigmas.toggle", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G,
        "key.categories.yamiat_stigmas");

    @EventBusSubscriber(modid = YamiatStigmas.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) { event.register(TOGGLE); }
    }

    @EventBusSubscriber(modid = YamiatStigmas.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
    public static final class Gameplay {
        @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            while (TOGGLE.consumeClick()) {
                if (mc.player != null && mc.screen == null) PacketDistributor.sendToServer(new StigmaNetwork.Toggle());
            }
        }
        @SubscribeEvent public static void renderPlayer(RenderPlayerEvent.Pre event) {
            if (StigmaNetwork.clientIsWisp(event.getEntity().getUUID())) event.setCanceled(true);
        }
        @SubscribeEvent public static void renderHand(RenderHandEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && StigmaNetwork.clientIsWisp(mc.player.getUUID())) event.setCanceled(true);
        }
        @SubscribeEvent public static void interaction(InputEvent.InteractionKeyMappingTriggered event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && StigmaNetwork.clientIsWisp(mc.player.getUUID())) {
                event.setCanceled(true);
                event.setSwingHand(false);
            }
        }
        @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { StigmaNetwork.clearClientState(); }
    }
}
