package dev.yamiat.stigmas;

import java.util.EnumMap;
import java.util.Map;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class StigmaConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue GLOBAL_SCALE;
    public static final ModConfigSpec.DoubleValue SKYBOUND_RADIUS;
    public static final ModConfigSpec.DoubleValue BUILD_REACH;
    public static final ModConfigSpec.DoubleValue BUILD_COST;
    public static final ModConfigSpec.IntValue BUILD_MAX_DEPTH;
    public static final ModConfigSpec.IntValue BUILD_MAX_BLOCKS;
    public static final Map<StigmaType, Settings> STIGMAS = new EnumMap<>(StigmaType.class);

    public record Settings(ModConfigSpec.DoubleValue scale, ModConfigSpec.DoubleValue capacity,
                           ModConfigSpec.DoubleValue drain, ModConfigSpec.DoubleValue regen, ModConfigSpec.DoubleValue cooldown) {
        public double multiplier() { return StigmaRules.effectiveMultiplier(GLOBAL_SCALE.get(), scale.get()); }
    }

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        GLOBAL_SCALE = builder.comment("Multiplies the potency of every Stigma; combines multiplicatively with each individual scale.")
            .defineInRange("globalScale", 1.0, 0.1, 10.0);
        builder.push("skybound_architect");
        STIGMAS.put(StigmaType.SKYBOUND_ARCHITECT, new Settings(
            builder.comment("Individual power scale.").defineInRange("scale", 1.0, 0.1, 10.0),
            builder.comment("Maximum Stigma energy.").defineInRange("energyCapacity", 100.0, 1.0, 100000.0),
            builder.comment("Energy drained per second while active.").defineInRange("drainPerSecond", StigmaRules.SKYBOUND_DEFAULT_DRAIN, 0.0, 100000.0),
            builder.comment("Energy restored per second while inactive.").defineInRange("regenPerSecond", 2.5, 0.0, 100000.0),
            builder.comment("Seconds before reactivation after any end of the active form (including damage).")
                .defineInRange("reactivationCooldownSeconds", StigmaRules.SKYBOUND_DEFAULT_COOLDOWN_SECONDS, 0.0, StigmaRules.MAX_COOLDOWN_SECONDS)
        ));
        SKYBOUND_RADIUS = builder.comment("Base spherical movement radius in blocks, before scale multipliers.")
            .defineInRange("radius", 24.0, 1.0, 128.0);
        BUILD_REACH = builder.comment("Base building reach from the wisp, in blocks, before power scaling (effective reach capped at 128).")
            .defineInRange("buildReach", 24.0, 1.0, 128.0);
        BUILD_COST = builder.comment("Stigma energy consumed by each successfully placed block.")
            .defineInRange("buildCostPerBlock", 0.1, 0.0, 100000.0);
        BUILD_MAX_DEPTH = builder.comment("Maximum layers of a drawn footprint, including the first layer.")
            .defineInRange("buildMaxDepth", 32, 1, 128);
        BUILD_MAX_BLOCKS = builder.comment("Maximum proposed blocks per released drawing; limits server work.")
            .defineInRange("buildMaxBlocks", 1024, 1, 4096);
        builder.pop();
        SPEC = builder.build();
    }

    private StigmaConfig() {}

    public static Settings settings(StigmaType type) { return STIGMAS.get(type); }
    public static double buildReach() { return Math.min(128, BUILD_REACH.get() * settings(StigmaType.SKYBOUND_ARCHITECT).multiplier()); }
    public static double skyboundRadius() { return SKYBOUND_RADIUS.get() * settings(StigmaType.SKYBOUND_ARCHITECT).multiplier(); }
}
