package com.trhsy.sim.mixin;

import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.data.SimWorldData;
import net.minecraft.World;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 服务端生命周期钩子。
 *
 * <p>RIC 的 Handler 里**没有"服务端停止"事件**（36 个 Handler 已逐一核对），
 * 而世界数据的完整落盘必须发生在服务端停止之前，因此这里 Mixin {@code MinecraftServer}。
 *
 * <p>注意：{@code startServer()} 是 {@code protected abstract}——**抽象方法没有方法体，
 * 不能作为 @Inject 目标**（实测会 NPE 崩溃），服务端启动日志走 RIC 的 onServerStarted。
 *
 * <p>命名约定：成员方法加 {@code sim$} 前缀，避免与原版成员冲突。
 */
@Mixin(MinecraftServer.class)
public class MinecraftServerMixin {

    /**
     * 服务端停止前落盘。
     *
     * <p>{@code stopServer()} 是 {@code public void} 具体方法（R196 源码 :273），
     * 在 HEAD 注入时世界仍然存在，可以安全写入 {@code city.dat}。
     */
    @Inject(method = "stopServer", at = @At("HEAD"))
    private void sim$onStopServer(CallbackInfo ci) {
        if (!SimData.running) {
            SimMod.LOGGER.info("[Sim] 城市玩法未开启，跳过数据落盘");
            return;
        }
        // 与 SimSaveScheduler / SimNpcRebuildScheduler 同一层防御：stopServer 阶段
        // 世界可能已被卸载，worldServers 为 null 或空数组；直接取 [0] 会越界打断停止流程。
        MinecraftServer server = (MinecraftServer) (Object) this;
        if (server.worldServers == null || server.worldServers.length == 0) {
            SimMod.LOGGER.info("[Sim] 服务端停止时无已加载世界，跳过数据落盘");
            return;
        }
        World world = server.worldServers[0];
        if (world == null) {
            return;
        }
        SimMod.LOGGER.info("[Sim] 服务端停止，写入城市数据…");
        SimWorldData.save(world);
        // 落盘后清实体注册表：stopServer 后本生命周期不再有市民实体，
        // 留着只有强引用泄漏（下一次 onServerStarted 才是新生命周期）。
        com.trhsy.sim.entity.NpcRegistry.clear();
    }
}
