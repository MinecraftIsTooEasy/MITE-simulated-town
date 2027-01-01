package com.trhsy.sim.event;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.BlueprintRegistry;
import com.trhsy.sim.data.SimNpcRebuildScheduler;
import com.trhsy.sim.data.SimSaveScheduler;
import com.trhsy.sim.material.SimWorkbenchGate;
import com.trhsy.sim.worldgen.TinOreDistributionReport;
import com.trhsy.sim.entity.EntityDinkEmpty;
import moddedmite.rustedironcore.api.event.Handlers;
import moddedmite.rustedironcore.api.event.listener.IInitializationListener;
import moddedmite.rustedironcore.api.util.IdUtilExtra;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.EntityThrowable;
import net.minecraft.Packet23VehicleSpawn;
import net.minecraft.server.MinecraftServer;

/**
 * RustedIronCore（RIC）事件枢纽。
 *
 * <p>FishModLoader 的 Guava 事件在 FML v4 中会被移除，服务端生命周期相关的钩子
 * （Tick 调度、服务器启动、世界数据载入/落盘）统一改走 RIC 的 {@link Handlers}。</p>
 *
 * <p>本类负责：
 * <ol>
 *   <li>把市民补生成调度器挂到 {@code Handlers.Tick}；</li>
 *   <li>把定时保存 / 建筑推进 / 城市经济调度器挂到 {@code Handlers.Tick}；</li>
 *   <li>在 {@code onServerStarted} 里重置调度器静态态 + 跑锡矿分布诊断。</li>
 * </ol>
 *
 * <p>城市数据的<b>完整落盘</b>（世界卸载 / 服务器停止）由 {@code MinecraftServerMixin.stopServer}
 * 负责；本类只在世界就绪后负责<b>载入</b>（见 {@link SimNpcRebuildScheduler}）。</p>
 */
public final class SimEventRIC {

    private SimEventRIC() {
    }

    /**
     * 生成包必须带真实投掷者 id（&gt;0）：MITE {@code Packet23VehicleSpawn} 仅当
     * {@code throwerEntityId>0} 才写/读 {@code approx_motion_x/y/z}，RIC 客户端处理器
     * 也仅此时给实体设置初速，否则前 0.5s 原地不动（混沌之地 ErebusEvent.java:2311-2317）。
     */
    private static int spawnPacketThrowerId(Entity e) {
        if (e instanceof EntityThrowable) {
            EntityLivingBase thrower = ((EntityThrowable) e).getThrower();
            if (thrower != null && thrower.entityId > 0) {
                return thrower.entityId;
            }
        }
        return e == null ? 1 : Math.max(1, e.entityId);
    }

    /** 挂载到 RIC 事件总线。 */
    public static void register() {
        // 市民补生成（等玩家进世界后再补实体，保证落点可见且可持久化）
        SimNpcRebuildScheduler.register();
        // 周期保存 + 建筑任务推进 + 城市经济（城市玩法开启时）
        SimSaveScheduler.register();
        // 空酒瓶投掷物追踪与生成包（MITE EntityTracker 硬编码链不含自定义 EntityThrowable，
        // 写法对齐混沌之地 ErebusEvent.java:2359-2454）。
        Handlers.EntityTracker.register(event -> {
            // 投射物 64/10/true（照原版雪球/史莱姆球）
            event.registerEntityTracker(e -> e instanceof EntityDinkEmpty, 64, 10, true);
            int dinkType = IdUtilExtra.getNextPacket23Type();
            event.registerEntityPacket(
                    e -> e instanceof EntityDinkEmpty,
                    dinkType,
                    e -> new Packet23VehicleSpawn(e, dinkType, spawnPacketThrowerId(e)),
                    (world, x, y, z, packet) -> new EntityDinkEmpty(world, x, y, z));
            SimMod.LOGGER.info("[Sim] 空酒瓶投掷物追踪与生成包已注册（type={}）", dinkType);
        });
        // 服务器启动：重置静态调度态 + 锡矿分布诊断采样
        Handlers.Initialization.register(new IInitializationListener() {
            @Override
            public void onServerStarted(MinecraftServer server) {
                // ⚠ 专用服不会执行 SimClient（client entrypoint），而蓝图表此前只在
                // SimClient/`/sim build` 里 ensureLoaded。结果：专用服上 BlueprintRegistry.all()
                // 恒为空，C2SBuildBlueprint 拿序号 0 就被判越界，所有建筑盒请求一律被拒。
                // 必须在服务端启动完成、方块表已注册后把蓝图载进来（与存档 BuildJob 恢复同源）。
                BlueprintRegistry.ensureLoaded();
                // 锡工作台强制过渡：把铁工作台配方的门槛由铜(4.0)抬升到锡(4.5)。
                // ⚠ 2027-01-01 实证：FML v4 入口重构时漏掉了 SimWorkbenchGate.apply()，
                // 导致主树铜工作台能直接合成铁工作台（fml142 分支在 postInit 有调用）。
                // 必须放在服务端就绪后：main 入口提前触碰 CraftingManager 会触发
                // Block.<clinit> → StatList.initCraftableStats NPE。此处幂等，
                // 只抬升门槛弱于锡的配方，不降级其它 mod 的设定。
                SimWorkbenchGate.apply();
                com.trhsy.sim.config.SimServerConfig.load();
                SimMod.LOGGER.info("[Sim] 服务端蓝图已就绪：{} 个", BlueprintRegistry.all().size());
                SimNpcRebuildScheduler.reset();
                SimSaveScheduler.reset();
                if (server != null && server.worldServers != null && server.worldServers.length > 0) {
                    TinOreDistributionReport.logOnce(server.worldServers[0]);
                }
                SimMod.LOGGER.info("[Sim] RIC 服务端事件已挂载");
            }
        });
        SimMod.LOGGER.info("[Sim] RIC 事件已挂载");
    }
}
