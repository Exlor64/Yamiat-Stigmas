package dev.yamiat.stigmas;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(YamiatStigmas.ID)
public final class YamiatStigmas {
    public static final String ID = "yamiat_stigmas";

    public YamiatStigmas(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, StigmaConfig.SPEC);
        modBus.addListener(StigmaNetwork::register);
        NeoForge.EVENT_BUS.register(StigmaEvents.class);
    }
}
