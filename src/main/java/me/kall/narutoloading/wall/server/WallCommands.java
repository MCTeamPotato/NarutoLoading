package me.kall.narutoloading.wall.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import me.kall.narutoloading.network.NarutoNetwork;
import me.kall.narutoloading.network.message.OpenAdminWallScreenMessage;
import me.kall.narutoloading.network.message.WallPutMessage;
import me.kall.narutoloading.network.message.WallRemoveMessage;
import me.kall.narutoloading.network.message.WallSyncMessage;
import me.kall.narutoloading.wall.Wall;
import me.kall.narutoloading.wall.data.WallStorage;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class WallCommands {
    private WallCommands() {}

    public static void register(@NotNull CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("narutoloading")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("wall")
                        .then(Commands.literal("list").executes(WallCommands::list))
                        .then(Commands.literal("info")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(WallCommands::info)))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(WallCommands::remove)))
                        .then(Commands.literal("claim")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(WallCommands::claim)))
                        .then(Commands.literal("clear").executes(WallCommands::clear))
                        .then(Commands.literal("add")
                                .then(Commands.argument("from", BlockPosArgument.blockPos())
                                        .then(Commands.argument("to", BlockPosArgument.blockPos())
                                                .executes(context -> add(context, ""))
                                                .then(Commands.argument("media", StringArgumentType.greedyString())
                                                        .executes(context -> add(context, StringArgumentType.getString(context, "media"))))))))
                .then(Commands.literal("admin").executes(WallCommands::openAdmin))
                .then(Commands.literal("reload").executes(WallCommands::reload)));
    }

    private static int openAdmin(@NotNull CommandContext<CommandSourceStack> context) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(Component.translatable("narutoloading.message.wall.claim.playerOnly"));
            return 0;
        }

        if (!WallPolicy.isAdmin(player)) {
            context.getSource().sendFailure(Component.translatable("narutoloading.message.wall.denied.admin"));
            return 0;
        }

        NarutoNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new OpenAdminWallScreenMessage());
        WallAudit.record(player, "openAdmin", null, "ok");
        return 1;
    }

    private static int reload(@NotNull CommandContext<CommandSourceStack> context) {
        ServerConfig.reload();
        WallInteractions.broadcastPolicy(context.getSource().getServer());
        context.getSource().sendSuccess(() -> Component.translatable("narutoloading.message.reload"), true);
        return 1;
    }

    private static int add(@NotNull CommandContext<CommandSourceStack> context, @NotNull String media) throws CommandSyntaxException {
        BlockPos from = BlockPosArgument.getLoadedBlockPos(context, "from");
        BlockPos to = BlockPosArgument.getLoadedBlockPos(context, "to");

        ServerLevel level = context.getSource().getLevel();
        WallBuilder.Result result = WallBuilder.build(level, from, to, media.trim(), context.getSource().getPlayer());

        if (result.denialKey() != null) {
            context.getSource().sendFailure(Component.translatable(result.denialKey()));
            return 0;
        }

        if (result.wall() == null) {
            context.getSource().sendFailure(Component.translatable("narutoloading.message.wall.invalid"));
            return 0;
        }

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
            String text = "#" + (index + 1) + " " + wall.leftBottom().toShortString() + " -> " + wall.rightBottom().toShortString()
                    + ", media='" + (wall.media().isBlank() ? "<current>" : wall.media()) + "'"
                    + ", volume=" + String.format(Locale.ROOT, "%.2f", wall.volume())
                    + ", owner=" + ownerText(wall)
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

        String text = wall.leftBottom().toShortString() + " -> " + wall.rightBottom().toShortString()
                + ", media='" + (wall.media().isBlank() ? "<current>" : wall.media()) + "'"
                + ", volume=" + String.format(Locale.ROOT, "%.2f", wall.volume())
                + ", owner=" + ownerText(wall)
                + ", size=" + wall.shape().widthX() + "x" + wall.shape().widthY() + "x" + wall.shape().widthZ()
                + ", area=" + wall.shape().areaInvolved().size();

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

        NarutoNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new WallRemoveMessage(wall.toLongArray()));
        audit(context, "remove", wall, "ok");
        context.getSource().sendSuccess(() -> Component.translatable("narutoloading.message.wall.removed"), true);
        return 1;
    }

    private static int claim(@NotNull CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Wall wall = find(context);
        if (wall == null) {
            context.getSource().sendFailure(Component.translatable("narutoloading.message.wall.missing"));
            return 0;
        }

        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            context.getSource().sendFailure(Component.translatable("narutoloading.message.wall.claim.playerOnly"));
            return 0;
        }

        if (wall.settings().owner() != null && !wall.settings().owner().equals(player.getUUID().toString())) {
            context.getSource().sendFailure(Component.translatable("narutoloading.message.wall.claim.owned", ownerText(wall)));
            return 0;
        }

        wall.settings().owner(player.getUUID().toString());
        if (wall.settings().createdAt() <= 0L) wall.settings().createdAt(System.currentTimeMillis());
        wall.settings().updatedBy(player.getUUID().toString());

        ServerLevel level = player.serverLevel();
        WallStorage.get(level).update(wall);
        NarutoNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new WallPutMessage(wall.toTag()));

        audit(context, "claim", wall, "ok");
        context.getSource().sendSuccess(() -> Component.translatable("narutoloading.message.wall.claim.done", player.getGameProfile().getName()), true);
        return 1;
    }

    private static int clear(@NotNull CommandContext<CommandSourceStack> context) {
        ServerLevel level = context.getSource().getLevel();
        WallStorage storage = WallStorage.get(level);

        List<Wall> walls = storage.all();
        for (Wall wall : walls) storage.remove(wall);

        NarutoNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new WallSyncMessage(new ListTag()));

        int count = walls.size();
        ServerPlayer player = context.getSource().getPlayer();
        if (player != null) WallAudit.record(player, "clearAll(" + count + ")", null, "ok");
        context.getSource().sendSuccess(() -> Component.translatable("narutoloading.message.wall.cleared", count), true);
        return count;
    }

    private static @Nullable Wall find(@NotNull CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
        return WallStorage.get(context.getSource().getLevel()).get(pos.asLong());
    }

    private static @NotNull String ownerText(@NotNull Wall wall) {
        String owner = wall.settings().owner();
        return owner == null ? "<unowned>" : owner;
    }

    private static void audit(@NotNull CommandContext<CommandSourceStack> context, @NotNull String action, @NotNull Wall wall, @NotNull String result) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player != null) WallAudit.record(player, action, wall, result);
    }
}
