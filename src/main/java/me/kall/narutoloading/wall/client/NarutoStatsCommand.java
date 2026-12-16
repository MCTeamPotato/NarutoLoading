package me.kall.narutoloading.wall.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import me.kall.narutoloading.core.metrics.NarutoMetrics;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public final class NarutoStatsCommand {
    private NarutoStatsCommand() {}

    public static void register(@NotNull CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("narutoloading")
                .then(Commands.literal("stats").executes(NarutoStatsCommand::stats)));
    }

    private static int stats(@NotNull CommandContext<CommandSourceStack> context) {
        for (String line : NarutoMetrics.clientSummary().split("\n")) {
            context.getSource().sendSuccess(() -> Component.literal(line), false);
        }

        return 1;
    }
}
