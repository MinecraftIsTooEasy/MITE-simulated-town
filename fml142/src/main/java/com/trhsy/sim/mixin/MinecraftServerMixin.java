package com.trhsy.sim.mixin;

import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.data.SimNpcRebuildScheduler;
import com.trhsy.sim.data.SimSaveScheduler;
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
 * <p>FML 1.4.2 无 tick / 世界卸载事件，因此这里 Mixin {@code MinecraftServer} 承接
 * 服务端 tick 与停止前落盘。
 *
 * <h3>方法名命名空间（2026-10-31 javap + method.mapping 实证）</h3>
 * <p>FML 1.4.2 运行时把游戏类 remap 到 deobf 名空间后 mixin 才解析注解，
 * 因此 {@code method} 必须写 <b>deobf 名</b>（参照 mods 内 ITF mod 的 @Inject 写法）：
 * <ul>
 *   <li>{@code updateTimeLightAndEntities}：method.mapping 有映射（{@code MinecraftServer.t()V : DedicatedServer.updateTimeLightAndEntities}）→ 直接用可读名；</li>
 *   <li>{@code stopServer}：method.mapping <b>无条目</b> → deobf 空间保持混淆名 {@code m()}（运行时 jar + tiny 双重实证 {@code m → stopServer}）。</li>
 * </ul>
 *
 * <p>注意：{@code startServer()} 是 {@code protected abstract}——抽象方法没有方法体，不能作为 @Inject 目标。
 *
 * <p>命名约定：成员方法加 {@code sim$} 前缀，避免与原版成员冲突。
 */
@Mixin(MinecraftServer.class)
public class MinecraftServerMixin {

    /**
     * 服务端 tick 主钩子：承接市民补生成 + 定时保存/经济调度（RIC 无 tick 事件）。
     *
     * <p><b>⚠ 整体兜底（2026-11-01）</b>：本注入在服务端主 tick 里，任何未捕获异常都会
     * 让整个服务端崩溃 → 单机直接弹「断开连接」页面且常无崩溃报告。Sim 侧所有异常
     * 一律只记日志，绝不外抛。</p>
     */
    @Inject(method = "updateTimeLightAndEntities", at = @At("HEAD"))
    private void sim$onServerTick(CallbackInfo ci) {
        try {
            MinecraftServer server = (MinecraftServer) (Object) this;
            SimNpcRebuildScheduler.onServerTick(server);
            SimSaveScheduler.INSTANCE.onServerTick(server);
        } catch (Throwable t) {
            SimMod.LOGGER.error("[Sim] 服务端 tick 调度异常（已拦截，不影响游戏）", t);
        }
    }

    /**
     * 服务端停止前落盘。
     *
     * <p>在 HEAD 注入时世界仍然存在，可以安全写入 {@code city.dat}。
     */
    @Inject(method = "m", at = @At("HEAD"))
    private void sim$onStopServer(CallbackInfo ci) {
        if (!SimData.running) {
            SimMod.LOGGER.info("[Sim] 城市玩法未开启，跳过数据落盘");
            return;
        }
        World world = ((MinecraftServer) (Object) this).worldServers[0];
        if (world == null) {
            return;
        }
        SimMod.LOGGER.info("[Sim] 服务端停止，写入城市数据…");
        SimWorldData.save(world);
    }
}
