package me.kall.narutoloading.wall.server;

import me.kall.narutoloading.core.util.log.NarutoLog;
import me.kall.narutoloading.wall.Wall;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 墙治理审计：玩家、墙身份、操作与结果写一行，便于还原完整操作链。
 */
public final class WallAudit {
    private WallAudit() {}

    public static void record(@NotNull ServerPlayer player, @NotNull String action, @Nullable Wall wall, @NotNull String result) {
        StringBuilder line = new StringBuilder();
        line.append("player=").append(player.getGameProfile().getName())
                .append("(").append(player.getUUID()).append(")")
                .append(" action=").append(action)
                .append(" result=").append(result)
                .append(" dimension=").append(player.serverLevel().dimension().location());

        if (wall != null) {
            line.append(" wall=").append(wall.id())
                    .append(" corners=").append(wall.leftBottom().toShortString()).append("->").append(wall.rightBottom().toShortString())
                    .append(" media='").append(wall.media()).append("'")
                    .append(" owner=").append(wall.settings().owner());
        }

        line.append(" at=").append(player.blockPosition().toShortString());
        NarutoLog.audit(line.toString());
    }
}
