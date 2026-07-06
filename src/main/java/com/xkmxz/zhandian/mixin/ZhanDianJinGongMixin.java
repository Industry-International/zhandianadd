package com.xkmxz.zhandian.mixin;

import net.mcreator.zhandian.entity.ZhanDianEntity;
import net.mcreator.zhandian.network.ZhandianModVariables;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin - 在 ZhanDianJinGongProcedure.execute() 尾部注入解锁触发。
 * <p>
 * 逻辑：已完全占领的小站点，若其所属大站点未被完全攻陷，
 * 且防守方玩家进入站点范围，则将 YiZhanLing 翻回 false。
 * 原模组的争夺逻辑会自动接手处理后续的进度压制、归零、归还。
 * <p>
 * 不改 ZhanLing 值、不改 Team、不改任何列表 —— 只翻一个开关。
 */
@Mixin(targets = "net.mcreator.zhandian.procedures.ZhanDianJinGongProcedure")
public class ZhanDianJinGongMixin {

    @Inject(
            method = "execute",
            at = @At("RETURN"),
            remap = false
    )
    private static void onExecuteEnd(
            LevelAccessor level, double x, double y, double z,
            Entity entity, CallbackInfo ci
    ) {
        // 只处理占点实体
        if (!(entity instanceof ZhanDianEntity point)) return;
        var data = point.getEntityData();

        // 只有已完全占领的小站点才需要"解锁"
        if (!data.get(ZhanDianEntity.DATA_YiZhanLing)) return;

        // 与原始方法同步，每 20 tick 一次
        if (level.dayTime() % 20 != 0) return;

        // 获取所属大站点名
        String bigPointName = data.get(ZhanDianEntity.DATA_DaZhanDianName);
        if (bigPointName == null || bigPointName.isEmpty()) return;

        // 大站点已被完全占领 → 该区域已锁定，不解锁
        var mapVars = ZhandianModVariables.MapVariables.get(level);
        if (mapVars.ZhanLingDaZHanDian.contains(bigPointName)) return;

        // 获取防守方队伍
        String defendTeam = mapVars.FangShouTeam;
        if (defendTeam == null || defendTeam.isEmpty() || defendTeam.equals("\"\"")) return;

        // 扫描范围内玩家，只看有没有防守方
        int range = data.get(ZhanDianEntity.DATA_ZhanDianFanWei);
        double scanRange = range * 2.0 + 1.0;
        AABB aabb = new AABB(new Vec3(x, y, z), new Vec3(x, y, z)).inflate(scanRange / 2.0);

        boolean defenderPresent = false;
        for (Player player : level.getEntitiesOfClass(Player.class, aabb, LivingEntity::isAlive)) {
            String teamName = getPlayerTeamName(player);
            if (defendTeam.equals(teamName)) {
                defenderPresent = true;
                break;
            }
        }

        // 防守方在场 → 解锁，让原模组争夺逻辑接手
        if (defenderPresent) {
            data.set(ZhanDianEntity.DATA_YiZhanLing, false);
            // 不改 ZhanLing、不改 Team、不改任何列表
            // 下个 Tick 原始代码看到 YiZhanLing = false，自动走争夺流程
        }
    }

    /**
     * 获取存活实体对应的计分板队伍名称。
     */
    private static String getPlayerTeamName(LivingEntity entity) {
        Scoreboard scoreboard = entity.level().getScoreboard();
        String name = (entity instanceof Player player)
                ? player.getGameProfile().getName()
                : entity.getStringUUID();
        PlayerTeam team = scoreboard.getPlayersTeam(name);
        return team != null ? team.getName() : "";
    }
}
