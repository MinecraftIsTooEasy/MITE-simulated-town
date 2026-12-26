package com.trhsy.sim.building;

import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.npc.NpcData;
import net.minecraft.EntityPlayer;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 进行中的建筑任务登记表（对应原版"边建边扣、料尽续建、建筑箱破坏才终止"的需求）。
 *
 * <p>服务端每个 tick 由 {@code SimSaveScheduler} 驱动 {@link #tickAll(World)}，
 * 把每个任务推进一步。任务随城市存档持久化（见 {@link SimWorldData}），重载世界后继续。
 */
public final class BuildJobManager {

    /** 全部进行中的任务。 */
    private static final List<BuildJob> JOBS = new ArrayList<>();

    private BuildJobManager() {
    }

    /** 当前进行中的任务数（命令/调试用）。 */
    public static int count() {
        return JOBS.size();
    }

    /** 当前进行中的任务快照（供命令展示，返回副本避免并发修改）。 */
    public static List<BuildJob> snapshot() {
        return new ArrayList<>(JOBS);
    }

    /** 按锚点查找进行中的任务（供 {@code EntityConBox} 自检绑定）。 */
    public static BuildJob activeJobAt(int x, int y, int z) {
        for (BuildJob j : JOBS) {
            if (!j.done && j.anchorX == x && j.anchorY == y && j.anchorZ == z) {
                return j;
            }
        }
        return null;
    }

    /**
     * 开始一个建筑任务（取代原先"一锤子买卖"的 {@link BuildingPlacer#build}）。
     *
     * <p>仅做<b>开始前的权威校验</b>（城市是否开启、余额是否够扣建造费、建筑师是否可用）；
     * 材料是否齐全留到 tick 里边建边判定。同一建筑箱上已有未完成任务时拒绝重复开启。</p>
     */
    public static void start(World world, EntityPlayer player, Blueprint bp, int bx, int by, int bz) {
        start(world, player, bp, bx, by, bz, "");
    }

    /**
     * 开建（带建筑师）。原版流程：玩家在确认页选定一名市民当建筑师，
     * 他的 {@code skillBuilding} 决定建造速度（见 {@link BuildJob#budgetPerTick()}）。
     *
     * @param builderUuid 建筑师市民的 UUID 字符串；空串 = 不指定（玩家自建，默认速度）
     */
    public static void start(World world, EntityPlayer player, Blueprint bp, int bx, int by, int bz,
                             String builderUuid) {
        if (!SimData.running) {
            player.addChatMessage("§7[模拟城市] §f城市玩法尚未开启，请先用§e模拟城市启动卷轴§f开启。");
            return;
        }
        // 落位校验：高度越界 / 控制箱已存在（含已落成建筑，避免覆盖旧建筑登记产生幽灵建筑）
        String placementErr = BuildingPlacer.placementError(player, bp, bx, by, bz);
        if (placementErr != null) {
            player.addChatMessage(placementErr);
            return;
        }
        float cost = BuildingPlacer.costOf(bp); // 仅用于诊断日志；开工门槛已改为逐块（见下）
        // 对齐原版 JobBuilder:261：开工只需够放下一块（0.02），不足则逐块停工而非一次拦死；
        // 创造模式（gamemode==1）完全免费用，跳过余额检查。
        boolean creative = com.trhsy.sim.SimData.gameMode == com.trhsy.sim.SimData.MODE_CREATIVE;
        if (!creative && !SimEconomy.has(BuildingPlacer.COST_PER_BLOCK)) {
            player.addChatMessage(String.format(
                    "§c[模拟城市] §f余额不足：建造至少需要 §e%.2f§f，当前 §e%.2f§f。",
                    BuildingPlacer.COST_PER_BLOCK, SimEconomy.money()));
            return;
        }
        // 同一建筑箱已有未完成任务 → 拒绝重复开启（避免双份放置）。
        for (BuildJob j : JOBS) {
            if (!j.done && j.anchorX == bx && j.anchorY == by && j.anchorZ == bz) {
                player.addChatMessage("§e[模拟城市] §f这个建筑箱已经在建造「§e" + j.blueprintName
                        + "§f」了，别急着再开一栋。");
                return;
            }
        }

        BuildJob job = new BuildJob(world, player, bp, bx, by, bz);
        // 建筑师校验：必须是现存、活着的市民；同一市民不能同时负责两个工地
        if (builderUuid != null && !builderUuid.isEmpty()) {
            NpcData builder = null;
            try {
                builder = SimWorldData.npcs().get(java.util.UUID.fromString(builderUuid));
            } catch (Throwable ignored) {
                builder = null;
            }
            if (builder == null || builder.isDead()) {
                player.addChatMessage("§c[模拟城市] §f所选建筑师已不存在，请重新选择。");
                return;
            }
            for (BuildJob j : JOBS) {
                if (!j.done && builderUuid.equals(j.builderId)) {
                    player.addChatMessage("§c[模拟城市] §f§e" + builder.getFullName()
                            + "§f 正在建造「§e" + j.blueprintName + "§f」，请换一名建筑师。");
                    return;
                }
            }
            job.builderId = builderUuid;
            job.builderName = builder.getFullName();
        }

        JOBS.add(job);
        // 原版 EntityConBox：建筑师在场时生成悬浮构建箱（无碰撞、显示施工进度）
        if (!world.isRemote && !job.builderName.isEmpty()) {
            com.trhsy.sim.entity.EntityConBox conBox = new com.trhsy.sim.entity.EntityConBox(
                    world, bx, by, bz, bp.name);
            try {
                world.spawnEntityInWorld(conBox);
            } catch (Throwable ignored) {
                // 表现实体失败不影响施工任务
            }
        }
        SimWorldData.markDirty();
        // 诊断埋点：服务端日志确认收到建造申请并成功开建
        SimMod.LOGGER.info("[Sim] 玩家 {} 在 ({},{},{}) 开建蓝图「{}」（成本 {}，建筑师 {}，当前任务数 {}）",
                player.getEntityName(), bx, by, bz, bp.name, cost,
                job.builderName.isEmpty() ? "无" : job.builderName, JOBS.size());
        if (job.builderName.isEmpty()) {
            player.addChatMessage("§a[模拟城市] §f已开始建造「§e" + bp.name + "§f」§7（未指派建筑师，按默认速度施工）。");
        } else {
            int lv = job.builderLevel();
            player.addChatMessage("§a[模拟城市] §f已开始建造「§e" + bp.name + "§f」，建筑师 §e"
                    + job.builderName + "§f（" + BuildJob.levelTitle(Math.max(0, lv))
                    + " Lv." + (Math.max(0, lv) + 1) + "，每 tick " + job.budgetPerTick() + " 块）。");
        }
        player.addChatMessage("§7建造会持续进行：料不够会自动停在缺料处并提示缺什么，补料后续建；挖掉建筑盒才会终止。");
    }

    /** 服务端每个 tick 调用：推进所有任务，并移除已结束的。 */
    public static void tickAll(World world) {
        if (!SimData.running || JOBS.isEmpty()) {
            return;
        }
        Iterator<BuildJob> it = JOBS.iterator();
        boolean changed = false;
        while (it.hasNext()) {
            BuildJob j = it.next();
            boolean stillWorking;
            try {
                stillWorking = j.tick(world);
            } catch (Throwable t) {
                // ⚠ 防护（2026-11-01）：tickAll 在服务端主 tick 里跑（MinecraftServerMixin），
                // 这里一抛异常整个服务端 tick 崩 → 单机直接弹"断开连接"页面。
                // 单个任务失败只终止该任务，绝不上抛。
                SimMod.LOGGER.error("[Sim] 建造任务异常终止（蓝图 {} @ {},{},{}）",
                        j.blueprintName, j.anchorX, j.anchorY, j.anchorZ, t);
                it.remove();
                changed = true;
                continue;
            }
            if (!stillWorking) {
                it.remove();
                changed = true;
            }
        }
        // 每 5 秒清理"没有对应任务却仍挂着工地"的市民，避免异常终止后市民永远站在工地发呆
        if (++orphanCounter >= 100) {
            orphanCounter = 0;
            cleanupOrphanBuildSites();
        }
        if (changed) {
            SimWorldData.markDirty();
        }
    }

    /** 上一条 tickAll 里的清理节拍计数。 */
    private static int orphanCounter = 0;

    /**
     * 清理孤儿工地：市民身上挂着工地坐标，但没有任何进行中的任务指向它 → 解除派遣。
     *
     * <p>触发场景：任务因异常被 {@code tickAll} 移除、玩家挖掉建筑盒导致中止、或旧存档残留。</p>
     */
    private static void cleanupOrphanBuildSites() {
        for (NpcData npc : SimWorldData.npcs().values()) {
            if (!npc.hasBuildSite()) {
                continue;
            }
            boolean matched = false;
            for (BuildJob j : JOBS) {
                if (!j.done && j.builderId != null && !j.builderId.isEmpty()
                        && j.builderId.equals(npc.getId().toString())) {
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                npc.clearBuildSite();
            }
        }
    }

    /** 写进 NBT（城市存档）。 */
    public static void writeToNbt(NBTTagList list) {
        for (BuildJob j : JOBS) {
            if (j.done) {
                continue;
            }
            NBTTagCompound tag = new NBTTagCompound();
            j.writeToNbt(tag);
            list.appendTag(tag);
        }
    }

    /** 从 NBT 恢复（重载世界时）。 */
    public static void readFromNbt(NBTTagList list) {
        JOBS.clear();
        if (list == null) {
            return;
        }
        int bad = 0;
        for (int i = 0; i < list.tagCount(); i++) {
            // 单条坏档隔离：与建筑/市民读档同一口径。这里若抛异常会连带吞掉
            // SimWorldData.fromNbt 后续的所有状态恢复（时间/星期/存档标志），危害更大。
            try {
                NBTTagCompound tag = (NBTTagCompound) list.tagAt(i);
                BuildJob job = BuildJob.fromNbt(tag);
                if (job != null) {
                    JOBS.add(job);
                }
            } catch (Exception e) {
                bad++;
                SimMod.LOGGER.warn("[Sim] 跳过 1 个损坏的建筑任务记录（第 {} 条）：{}", i, e.toString());
            }
        }
        if (bad > 0) {
            SimMod.LOGGER.warn("[Sim] 共跳过 {} 个损坏建筑任务，其余存档正常载入", bad);
        }
        SimMod.LOGGER.info("[Sim] 恢复了 {} 个进行中的建筑任务", JOBS.size());
    }

    /** 清空（切换世界/重新载入前）。 */
    public static void clear() {
        JOBS.clear();
    }
}
