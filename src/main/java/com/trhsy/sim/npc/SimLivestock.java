package com.trhsy.sim.npc;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.SimBuilding;
import net.minecraft.Entity;
import net.minecraft.EntityChicken;
import net.minecraft.EntityCow;
import net.minecraft.EntityPig;
import net.minecraft.EntitySheep;
import net.minecraft.World;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 畜牧场活体动物生成（原版 {@code JobLivestockFarmer} → {@code JobTaskSpawnLivestock} 的忠实移植）。
 *
 * <h3>原版对照</h3>
 * <ul>
 *   <li>{@code JobLivestockFarmer.onUpdate():61-66}：工人 {@code atWork} 后第二阶段挂
 *       {@code JobTaskSpawnLivestock}；</li>
 *   <li>{@code JobTaskSpawnLivestock:32-38}：圈内同类动物 {@code < 6} 只时补齐到 6；</li>
 *   <li>{@code JobTaskSpawnLivestock.spawnAnimals():57-77}：按 livestock 名生成
 *       猪/牛/鸡/羊/兔，{@code setLocationAndAngles(controlBox)} 后 {@code spawnEntity}。</li>
 * </ul>
 *
 * <h3>主树适配</h3>
 * <p>MITE 1.6.4 <b>无 {@code EntityRabbit}</b>（全局源码搜索确认）。按 mcnb 的决定：
 * 养兔场<b>不生成任何活体</b>（连鸡也不出），收益走 {@code SimShopRegistry} 的 FACTORY 配方
 * （小麦→鸡肉）照常结算；首次检测到有人上岗时向在线玩家广播一条说明。其余猪/牛/羊/鸡
 * 一一对应。判定"有人在岗"直接复用 {@link SimShop#workersOnDuty(SimBuilding)}
 * （等价原版 {@code atWork}，见该方法注释）。皮革/羊毛/蛋等产出仍走既有 FACTORY 配方，
 * 本类只补活体动物，不重复产出。</p>
 */
public final class SimLivestock {

    /** 圈内目标数量——原版 {@code JobTaskSpawnLivestock:34,38} 的 6 只。 */
    private static final int TARGET_COUNT = 6;

    /** 养兔场说明只播一次，按「世界.控制箱坐标」去重，避免每 400 tick 刷屏。 */
    private static final Set<String> RABBIT_NOTICE_SENT = new HashSet<String>();

    /** 切档 / 重启时清掉去重集合（旧世界坐标在新档里可能恰好重合，导致提示被吞）。 */
    public static void reset() {
        RABBIT_NOTICE_SENT.clear();
    }

    /** 生成间隔：与 {@code SimSaveScheduler} 的经济周期（400 tick = 20 秒）对齐。 */
    public static void tickRanches(World world) {
        if (world == null || world.isRemote || !com.trhsy.sim.SimData.running) {
            return;
        }
        for (SimBuilding b : com.trhsy.sim.building.BuildingManager.all()) {
            // 养兔场：MITE 无兔实体，不出活体；有人上岗时播一次说明，收益仍走 FACTORY 配方
            if (isRabbitRanch(b.blueprintName)) {
                List<NpcData> rabbitWorkers = SimShop.workersOnDuty(b);
                if (!rabbitWorkers.isEmpty()) {
                    String key = world.getWorldInfo().getWorldName() + "." + b.controlX + "," + b.controlY + "," + b.controlZ;
                    if (RABBIT_NOTICE_SENT.add(key)) {
                        noticeRabbitRanch(world);
                    }
                }
                continue;
            }
            Class<? extends Entity> animal = animalClass(b.blueprintName);
            if (animal == null) {
                continue;
            }
            // 原版 atWork 才跑任务；主树以"有工人在岗"等价（SimShop.workersOnDuty 已过滤 state/位置）
            List<NpcData> onDuty = SimShop.workersOnDuty(b);
            if (onDuty.isEmpty()) {
                continue;
            }
            int have = countInPen(world, b, animal);
            if (have >= TARGET_COUNT) {
                continue;
            }
            int spawn = TARGET_COUNT - have;
            for (int i = 0; i < spawn; i++) {
                Entity e = newAnimal(world, animal);
                if (e == null) {
                    continue;
                }
                // 原版 :73 落在控制箱 (x, y+1, z)；用控制箱坐标（= blueprint 的控制箱锚点）
                double px = b.controlX + 0.5D;
                double py = b.controlY + 1.0D;
                double pz = b.controlZ + 0.5D;
                e.setLocationAndAngles(px, py, pz, 0.0F, 0.0F);
                world.spawnEntityInWorld(e);
            }
            SimMod.LOGGER.info("[Sim] 畜牧场「{}」补生成 {} 只{}（圈内原 {} 只，工人 {} 名）",
                    b.blueprintName, spawn, animal.getSimpleName(), have, onDuty.size());
        }
    }

    /** 统计圈内同类动物——原版 {@code JobTaskSpawnLivestock.getAnimalsInPen():41-55} 的 ±4/y~y+2 AABB。 */
    private static int countInPen(World world, SimBuilding b, Class<? extends Entity> animal) {
        List<Entity> list = world.getEntitiesWithinAABB(animal,
                net.minecraft.AxisAlignedBB.getBoundingBoxFromPool(
                        b.controlX - 4.0D, b.controlY, b.controlZ - 4.0D,
                        b.controlX + 4.0D, b.controlY + 2.0D, b.controlZ + 4.0D));
        return list == null ? 0 : list.size();
    }

    /** 按蓝图名推断动物类型——原版按 livestock 名分派（JobLivestockFarmer:30-45）。 */
    private static Class<? extends Entity> animalClass(String blueprintName) {
        if (blueprintName == null) {
            return null;
        }
        String n = blueprintName;
        if (n.contains("养牛") || n.contains("奶牛")) {
            return EntityCow.class;
        }
        if (n.contains("养猪")) {
            return EntityPig.class;
        }
        if (n.contains("养羊") || n.contains("羊毛")) {
            return EntitySheep.class;
        }
        if (n.contains("养鸡") || n.contains("鸡蛋")) {
            return EntityChicken.class;
        }
        if ("牧场".equals(n) || n.contains("牧场")) {
            return EntityCow.class; // 原版"牧场"默认养牛户（SimShopRegistry:120）
        }
        return null; // 养兔场走 isRabbitRanch() 早分支，不出活体
    }

    /** 养兔场判定——与蓝图 industrial/养兔场.txt 对齐。 */
    private static boolean isRabbitRanch(String blueprintName) {
        return blueprintName != null && blueprintName.contains("养兔");
    }

    /** 向在线玩家广播一次养兔场说明（收益照常，只是 MITE 没兔子）。 */
    private static void noticeRabbitRanch(World world) {
        String msg = "§6[模拟城市] §f孩子们，MITE 没有兔子 §c[悲] §7——养兔场不出活体，小麦照常换算成鸡肉收益。";
        if (world.playerEntities != null) {
            for (Object o : world.playerEntities) {
                if (o instanceof net.minecraft.EntityPlayer) {
                    ((net.minecraft.EntityPlayer) o).addChatMessage(msg);
                }
            }
        }
        SimMod.LOGGER.info("[Sim] 养兔场说明：MITE 无 EntityRabbit，不出活体，收益走 FACTORY 配方。");
    }

    private static Entity newAnimal(World world, Class<? extends Entity> cls) {
        if (cls == EntityCow.class) {
            return new EntityCow(world);
        }
        if (cls == EntityPig.class) {
            return new EntityPig(world);
        }
        if (cls == EntitySheep.class) {
            return new EntitySheep(world);
        }
        if (cls == EntityChicken.class) {
            return new EntityChicken(world);
        }
        return null;
    }
}
