package dev.spongerend.pregen;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
//? if >=1.21.11 {
import net.minecraft.server.permissions.Permissions;
//?}

/** Registers {@code /spongerend pregen} and drives it from the server tick. */
public final class PregenCommands {
    private PregenCommands() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> register(dispatcher));
        ServerTickEvents.END_SERVER_TICK.register(server -> PregenManager.tick());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> PregenManager.stop());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("spongerend")
                .then(Commands.literal("pregen")
                        .requires(source -> {
                            //? if >=1.21.11 {
                            return source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
                            //?} else {
                            //return source.hasPermission(2);
                            //?}
                        })
                        .then(Commands.literal("status")
                                .executes(ctx -> PregenManager.status(ctx.getSource())))
                        .then(Commands.literal("cancel")
                                .executes(ctx -> PregenManager.cancel(ctx.getSource())))
                        .then(Commands.literal("pause")
                                .executes(ctx -> PregenManager.pause(ctx.getSource(), true)))
                        .then(Commands.literal("resume")
                                .executes(ctx -> PregenManager.pause(ctx.getSource(), false)))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(16, 100_000))
                                .executes(ctx -> PregenManager.start(ctx.getSource(),
                                        ctx.getArgument("radius", Integer.class), false))
                                .then(Commands.literal("circle")
                                        .executes(ctx -> PregenManager.start(ctx.getSource(),
                                                ctx.getArgument("radius", Integer.class), true))))));
    }
}
