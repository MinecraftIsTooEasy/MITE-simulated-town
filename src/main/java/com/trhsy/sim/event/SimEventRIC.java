package com.trhsy.sim.event;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.BlueprintRegistry;
import com.trhsy.sim.data.SimNpcRebuildScheduler;
import com.trhsy.sim.data.SimSaveScheduler;
import com.trhsy.sim.worldgen.TinOreDistributionReport;
import moddedmite.rustedironcore.api.event.Handlers;
import moddedmite.rustedironcore.api.event.listener.IInitializationListener;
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

    /** 挂载到 RIC 事件总线。 */
    public static void register() {
        // 市民补生成（等玩家进世界后再补实体，保证落点可见且可持久化）
        SimNpcRebuildScheduler.register();
        // 周期保存 + 建筑任务推进 + 城市经济（城市玩法开启时）
        SimSaveScheduler.register();
        // 服务器启动：重置静态调度态 + 锡矿分布诊断采样
        Handlers.Initialization.register(new IInitializationListener() {
            @Override
            public void onServerStarted(MinecraftServer server) {
                // ⚠ 专用服不会执行 SimClient（client entrypoint），而蓝图表此前只在
                // SimClient/`/sim build` 里 ensureLoaded。结果：专用服上 BlueprintRegistry.all()
                // 恒为空，C2SBuildBlueprint 拿序号 0 就被判越界，所有建筑盒请求一律被拒。
                // 必须在服务端启动完成、方块表已注册后把蓝图载进来（与存档 BuildJob 恢复同源）。
                BlueprintRegistry.ensureLoaded();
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
