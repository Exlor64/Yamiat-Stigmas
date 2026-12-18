package dev.yamiat.stigmas;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class StigmaCommands {
    private StigmaCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("stigma")
            .executes(ctx -> status(ctx.getSource(), ctx.getSource().getPlayerOrException()))
            .then(Commands.literal("status").executes(ctx -> status(ctx.getSource(), ctx.getSource().getPlayerOrException())))
            .then(Commands.literal("inspect").requires(src -> src.hasPermission(2))
                .then(Commands.argument("player", EntityArgument.player())
                    .executes(ctx -> status(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
            .then(Commands.literal("energy").requires(src -> src.hasPermission(2))
                .then(Commands.argument("player", EntityArgument.player())
                    .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0, 100000))
                        .executes(ctx -> energy(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), DoubleArgumentType.getDouble(ctx, "amount"))))));

        LiteralArgumentBuilder<CommandSourceStack> scale = Commands.literal("scale").requires(src -> src.hasPermission(2))
            .then(setting("global", StigmaConfig.GLOBAL_SCALE, 0.1, 10));
        LiteralArgumentBuilder<CommandSourceStack> config = Commands.literal("config").requires(src -> src.hasPermission(2));
        LiteralArgumentBuilder<CommandSourceStack> assign = Commands.literal("assign").requires(src -> src.hasPermission(2));
        LiteralArgumentBuilder<CommandSourceStack> revoke = Commands.literal("revoke").requires(src -> src.hasPermission(2));
        LiteralArgumentBuilder<CommandSourceStack> owner = Commands.literal("owner").requires(src -> src.hasPermission(2));

        LiteralArgumentBuilder<CommandSourceStack> test = Commands.literal("test").requires(src -> src.hasPermission(2))
            .then(Commands.literal("clear").executes(ctx -> clearTest(ctx.getSource(), ctx.getSource().getPlayerOrException())));

        for (StigmaType type : StigmaType.values()) {
            test.then(Commands.literal(type.id).executes(ctx -> test(ctx.getSource(), ctx.getSource().getPlayerOrException(), type)));
            StigmaConfig.Settings settings = StigmaConfig.settings(type);
            scale.then(setting(type.id, settings.scale(), 0.1, 10));
            LiteralArgumentBuilder<CommandSourceStack> cfg = Commands.literal(type.id)
                .executes(ctx -> configStatus(ctx.getSource(), type))
                .then(setting("capacity", settings.capacity(), 1, 100000))
                .then(setting("drain", settings.drain(), 0, 100000))
                .then(setting("regen", settings.regen(), 0, 100000))
                .then(setting("cooldown", settings.cooldown(), 0, StigmaRules.MAX_COOLDOWN_SECONDS));
            if (type == StigmaType.SKYBOUND_ARCHITECT) cfg
                .then(setting("radius", StigmaConfig.SKYBOUND_RADIUS, 1, 128))
                .then(setting("build_reach", StigmaConfig.BUILD_REACH, 1, 128))
                .then(setting("build_cost", StigmaConfig.BUILD_COST, 0, 100000))
                .then(intSetting("build_max_depth", StigmaConfig.BUILD_MAX_DEPTH, 1, 128))
                .then(intSetting("build_max_blocks", StigmaConfig.BUILD_MAX_BLOCKS, 1, 4096));
            config.then(cfg);
            assign.then(Commands.literal(type.id).then(Commands.argument("player", EntityArgument.player())
                .executes(ctx -> assign(ctx.getSource(), type, EntityArgument.getPlayer(ctx, "player")))));
            revoke.then(Commands.literal(type.id).executes(ctx -> revoke(ctx.getSource(), type)));
            owner.then(Commands.literal(type.id).executes(ctx -> owner(ctx.getSource(), type)));
        }
        dispatcher.register(root.then(scale).then(config).then(assign).then(revoke).then(owner).then(test));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> setting(String name, ModConfigSpec.DoubleValue value, double min, double max) {
        return Commands.literal(name)
            .executes(ctx -> report(ctx.getSource(), name + " = " + value.get()))
            .then(Commands.argument("value", DoubleArgumentType.doubleArg(min, max)).executes(ctx -> {
                double number = DoubleArgumentType.getDouble(ctx, "value");
                if (!Double.isFinite(number)) { ctx.getSource().sendFailure(Component.literal("Value must be finite.")); return 0; }
                value.set(number);
                StigmaConfig.SPEC.save();
                return report(ctx.getSource(), name + " set to " + number);
            }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> intSetting(String name, ModConfigSpec.IntValue value, int min, int max) {
        return Commands.literal(name)
            .executes(ctx -> report(ctx.getSource(), name + " = " + value.get()))
            .then(Commands.argument("value", IntegerArgumentType.integer(min, max)).executes(ctx -> {
                int number = IntegerArgumentType.getInteger(ctx, "value");
                value.set(number);
                StigmaConfig.SPEC.save();
                return report(ctx.getSource(), name + " set to " + number);
            }));
    }

    private static int report(CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    private static int status(CommandSourceStack source, ServerPlayer player) {
        StigmaData data = StigmaData.get(source.getServer());
        StigmaType type = StigmaController.effectiveType(player, data);
        if (type == null) return report(source, player.getGameProfile().getName() + " has no Stigma.");
        StigmaConfig.Settings cfg = StigmaConfig.settings(type);
        long remaining = StigmaController.cooldownRemaining(player, type);
        String state = StigmaController.active(player) ? "active" : remaining > 0
            ? String.format(Locale.ROOT, "cooldown %.1fs", remaining / 20.0) : "inactive";
        return report(source, String.format(Locale.ROOT, "%s: %s | %s | energy %.1f/%.1f | scale %.2fx",
            player.getGameProfile().getName(), (StigmaController.testing(player) ? "[Test] " : "") + type.displayName, state,
            StigmaController.energy(player, data, type), cfg.capacity().get(), cfg.multiplier()));
    }

    private static int configStatus(CommandSourceStack source, StigmaType type) {
        StigmaConfig.Settings cfg = StigmaConfig.settings(type);
        String text = String.format(Locale.ROOT, "%s: scale %.2fx (effective %.2fx), capacity %.1f, drain %.2f/s, regen %.2f/s, cooldown %.2fs",
            type.displayName, cfg.scale().get(), cfg.multiplier(), cfg.capacity().get(), cfg.drain().get(), cfg.regen().get(), cfg.cooldown().get());
        if (type == StigmaType.SKYBOUND_ARCHITECT) text += String.format(Locale.ROOT,
            ", radius %.2f blocks (effective %.2f), build reach %.2f, cost %.2f/block, maximum %d layers/%d blocks",
            StigmaConfig.SKYBOUND_RADIUS.get(), StigmaConfig.skyboundRadius(), StigmaConfig.buildReach(), StigmaConfig.BUILD_COST.get(),
            StigmaConfig.BUILD_MAX_DEPTH.get(), StigmaConfig.BUILD_MAX_BLOCKS.get());
        return report(source, text);
    }

    private static int energy(CommandSourceStack source, ServerPlayer player, double amount) {
        StigmaData data = StigmaData.get(source.getServer());
        StigmaType type = StigmaController.effectiveType(player, data);
        if (type == null) { source.sendFailure(Component.literal("Player has no Stigma.")); return 0; }
        StigmaController.setEnergy(player, data, type, amount);
        double energy = StigmaController.energy(player, data, type);
        if (energy <= 0) StigmaController.stop(player, "Stigma energy depleted.");
        return report(source, (StigmaController.testing(player) ? "Test Stigma" : "Stigma") + " energy set to " + energy + ".");
    }

    private static int test(CommandSourceStack source, ServerPlayer player, StigmaType type) {
        StigmaController.grantTest(player, type);
        return report(source, "Testing " + type.displayName + " with full test energy. Toggle it normally; /stigma test clear ends the test.");
    }

    private static int clearTest(CommandSourceStack source, ServerPlayer player) {
        return report(source, StigmaController.clearTest(player)
            ? "Test Stigma removed. Normal ownership restored."
            : "You are not testing a Stigma.");
    }

    private static int assign(CommandSourceStack source, StigmaType type, ServerPlayer player) {
        StigmaData data = StigmaData.get(source.getServer());
        StigmaType already = data.ownedBy(player.getUUID());
        if (already == type) return report(source, player.getGameProfile().getName() + " already owns " + type.displayName + ".");
        if (already != null) { source.sendFailure(Component.literal("Player already possesses a Stigma.")); return 0; }
        stopPreviousOwner(source, data.owner(type));
        data.assign(type, player.getUUID());
        return report(source, type.displayName + " assigned to " + player.getGameProfile().getName() + ".");
    }

    private static int revoke(CommandSourceStack source, StigmaType type) {
        StigmaData data = StigmaData.get(source.getServer());
        stopPreviousOwner(source, data.owner(type));
        data.assign(type, null);
        return report(source, type.displayName + " revoked. Automatic name binding is disabled for it.");
    }

    private static int owner(CommandSourceStack source, StigmaType type) {
        UUID id = StigmaData.get(source.getServer()).owner(type);
        if (id == null) return report(source, type.displayName + " has no bound owner.");
        ServerPlayer online = source.getServer().getPlayerList().getPlayer(id);
        return report(source, type.displayName + " owner: " + (online == null ? "" : online.getGameProfile().getName() + " ") + id);
    }

    private static void stopPreviousOwner(CommandSourceStack source, UUID id) {
        if (id == null) return;
        ServerPlayer player = source.getServer().getPlayerList().getPlayer(id);
        if (player != null && !StigmaController.testing(player)) StigmaController.stop(player, "Your Stigma was revoked.");
    }
}
