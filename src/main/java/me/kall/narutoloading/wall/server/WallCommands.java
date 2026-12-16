package me.kall.narutoloading.wall.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.AdminOpenMessage;
import me.kall.narutoloading.network.message.WallRemoveMessage;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.data.WallStorage;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

public final class WallCommands {
    private WallCommands() {}

    public static void register(@NotNull CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("narutoloading")
                .then(Commands.literal("admin")
                        .requires(source -> source.hasPermission(ServerConfig.adminReadPermissionLevel()))
                        .executes(WallCommands::admin))
                .then(Commands.literal("config")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("reload").executes(WallCommands::reloadConfig)))
                .then(Commands.literal("wall")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("list").executes(WallCommands::list))
                        .then(Commands.literal("info")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(WallCommands::info)))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(WallCommands::remove)))
                        .then(Commands.literal("clear").executes(WallCommands::clear))
                        .then(Commands.literal("export")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(WallCommands::export)))
                        .then(Commands.literal("import")
                                .then(Commands.argument("file", StringArgumentType.string()).executes(WallCommands::importWall)))
                        .then(Commands.literal("add")
                                .then(Commands.argument("from", BlockPosArgument.blockPos())
                                        .then(Commands.argument("to", BlockPosArgument.blockPos())
                                                .executes(context -> add(context, ""))
                                                .then(Commands.argument("media", StringArgumentType.greedyString())
                                                        .executes(context -> add(context, StringArgumentType.getString(context, "media")))))))));
    }

    private static int admin(@NotNull CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        boolean writeAllowed = player.hasPermissions(ServerConfig.adminWritePermissionLevel());
        NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AdminOpenMessage(writeAllowed));
        return 1;
    }

    private static int add(@NotNull CommandContext<CommandSourceStack> context, @NotNull String media) throws CommandSyntaxException {
        BlockPos from = BlockPosArgument.getLoadedBlockPos(context, "from");
        BlockPos to = BlockPosArgument.getLoadedBlockPos(context, "to");

        ServerLevel level = context.getSource().getLevel();
        Wall wall = WallBuilder.build(level, from, to, media.trim());

        if (wall == null) {
            context.getSource().sendFailure(Component.translatable("narutoloading.message.wall.invalid"));
            WallAudit.log(WallPolicy.Action.BUILD, null, null, false, "command-invalid");
            return 0;
        }

        WallAudit.log(WallPolicy.Action.BUILD, null, wall, true, "command");
        context.getSource().sendSuccess(() -> Component.translatable("narutoloading.message.wall.built", from.toShortString(), to.toShortString()), true);
        return 1;
    }

    private static int list(@NotNull CommandContext<CommandSourceStack> context) {
        List<Wall> walls = WallStorage.get(context.getSource().getLevel()).all();

        if (walls.isEmpty()) {
            context.getSource().sendSuccess(() -> Component.translatable("narutoloading.message.wall.list.empty"), false);
            return 0;
        }

        int count = walls.size();
        context.getSource().sendSuccess(() -> Component.translatable("narutoloading.message.wall.list", count), false);

        for (int index = 0; index < count; index++) {
            Wall wall = walls.get(index);
            String text = "#" + (index + 1) + " " + wall.identity().leftBottom().toShortString() + " -> " + wall.identity().rightBottom().toShortString()
                    + ", media='" + (wall.settings().media().isBlank() ? "<current>" : wall.settings().media()) + "'"
                    + ", volume=" + String.format(Locale.ROOT, "%.2f", wall.settings().volume())
                    + ", size=" + wall.shape().widthX() + "x" + wall.shape().widthY() + "x" + wall.shape().widthZ();

            context.getSource().sendSuccess(() -> Component.literal(text), false);
        }

        return count;
    }

    private static int info(@NotNull CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Wall wall = find(context);
        if (wall == null) {
            context.getSource().sendFailure(Component.translatable("narutoloading.message.wall.missing"));
            return 0;
        }

        String text = wall.identity().leftBottom().toShortString() + " -> " + wall.identity().rightBottom().toShortString()
                + ", media='" + (wall.settings().media().isBlank() ? "<current>" : wall.settings().media()) + "'"
                + ", volume=" + String.format(Locale.ROOT, "%.2f", wall.settings().volume())
                + ", size=" + wall.shape().widthX() + "x" + wall.shape().widthY() + "x" + wall.shape().widthZ()
                + ", area=" + wall.areaInvolved().size();

        context.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int remove(@NotNull CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Wall wall = find(context);
        if (wall == null) {
            context.getSource().sendFailure(Component.translatable("narutoloading.message.wall.missing"));
            return 0;
        }

        ServerLevel level = context.getSource().getLevel();
        WallStorage.get(level).remove(wall);
        WallAudit.log(WallPolicy.Action.REMOVE, null, wall, true, "command");

        NarutoNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new WallRemoveMessage(wall.toLongArray()));
        context.getSource().sendSuccess(() -> Component.translatable("narutoloading.message.wall.removed"), true);
        return 1;
    }

    private static int clear(@NotNull CommandContext<CommandSourceStack> context) {
        ServerLevel level = context.getSource().getLevel();
        WallStorage storage = WallStorage.get(level);

        List<Wall> walls = storage.all();
        for (Wall wall : walls) {
            storage.remove(wall);
            WallAudit.log(WallPolicy.Action.REMOVE, null, wall, true, "command-clear");
        }

        WallSync.syncDimension(level, List.of());

        int count = walls.size();
        context.getSource().sendSuccess(() -> Component.translatable("narutoloading.message.wall.cleared", count), true);
        return count;
    }

    private static int export(@NotNull CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Wall wall = find(context);
        if (wall == null) {
            context.getSource().sendFailure(Component.translatable("narutoloading.message.wall.missing"));
            return 0;
        }

        Path file = WallTransfer.export(wall);
        if (file == null) {
            context.getSource().sendFailure(Component.translatable("narutoloading.message.wall.exportFailed"));
            return 0;
        }

        String path = WallTransfer.directory().resolve(file.getFileName()).toString().replace('\\', '/');
        context.getSource().sendSuccess(() -> Component.translatable("narutoloading.message.wall.exported", path), false);
        return 1;
    }

    private static int importWall(@NotNull CommandContext<CommandSourceStack> context) {
        MinecraftServer server = context.getSource().getServer();
        String fileName = StringArgumentType.getString(context, "file");

        WallTransfer.Result result = WallTransfer.importWall(server, fileName);
        if (!result.success() || result.wall() == null) {
            context.getSource().sendFailure(Component.translatable("narutoloading.message.wall.importFailed", result.message()));
            return 0;
        }

        BlockPos anchor = result.wall().identity().leftBottom();
        context.getSource().sendSuccess(() -> Component.translatable("narutoloading.message.wall.imported", anchor.toShortString(), result.wall().identity().dimension().toString()), true);
        return 1;
    }

    private static int reloadConfig(CommandContext<CommandSourceStack> context) {
        ServerConfig.reload();
        context.getSource().sendSuccess(() -> Component.literal("NarutoLoading server config reloaded."), true);
        return 1;
    }

    private static @Nullable Wall find(@NotNull CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
        return WallStorage.get(context.getSource().getLevel()).get(pos.asLong());
    }
}
