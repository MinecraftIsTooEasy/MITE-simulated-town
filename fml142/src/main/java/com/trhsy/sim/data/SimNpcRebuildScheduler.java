package com.trhsy.sim.data;

import com.trhsy.sim.SimMod;
import net.minecraft.Entity;
import net.minecraft.World;
import net.minecraft.server.MinecraftServer;

/**
 * 惰性补生成市民：把"数据层有、世界里没实体"的市民在<b>玩家真正在世界里时</b>补出来。
 *
 * <h3>为什么不用 onServerStarted（2026-10-06 实测踩坑）</h3>
 * <p>{@code onServerStarted} 触发时玩家<b>尚未登录</b>，{@code world.playerEntities} 为空，
 * 于是落点退化成世界原点 {@code (0,64,0)}。日志实证：
 * <pre>
 *   [Sim] 为 13 名数据层市民补生成实体（rebuild），落点围绕 (0,64,0)
 * </pre>
 * 而玩家实际在 {@code (-222,1,290)}——市民被扔到 400+ 格外，客户端区块不加载 → 彻底看不见，
 * 表现为"市民计数 14、已登记实体 15，但世界一个人都没有"。
 *
 * <h3>本方案</h3>
 * <p>由 {@code MinecraftServerMixin} 在 {@code updateTimeLightAndEntities} HEAD 注入调用，
 * 等<b>世界里有玩家</b>后再执行一次 rebuild，
 * 落点用玩家真实坐标（其区块必然已加载 → 实体立即可见，且能正常持久化到 region）。
 * 用静态 {@code done} 标记保证整个服务器生命周期只执行一次，避免重复生成。
 */
public final class SimNpcRebuildScheduler {

    /** 整个服务器生命周期只补一次。 */
    private static boolean done = false;

    /** 当前生命周期是否已加载过城市数据（city.dat）。 */
    private static boolean dataLoaded = false;

    /** 上一个 tick 看到的 server 实例：Minecraft 单机「退出世界→再进世界」会重建 server，
     * 静态状态必须随新实例重置，否则 NPCS/done 残留上一世界的旧态。 */
    private static MinecraftServer lastServer;

    /** 连续找不到玩家的容忍 tick 数（约 5 秒）；超过则放弃，避免每 tick 空转。 */
    private static int waitTicks = 0;

    private static final int MAX_WAIT_TICKS = 100;

    public static void reset() {
        done = false;
        dataLoaded = false;
        waitTicks = 0;
        lastServer = null;
    }

    public static void onServerTick(MinecraftServer server) {
        if (server == null || server.worldServers == null || server.worldServers.length == 0) {
            return;
        }
        World world = server.worldServers[0];
        if (world == null) {
            return;
        }

        // 新 server 生命周期（首次进入 / 退出世界后重进）：重置静态标记。
        if (server != lastServer) {
            lastServer = server;
            done = false;
            dataLoaded = false;
            waitTicks = 0;
        }

        // 城市数据载入（不依赖玩家坐标，世界可用即读）。2026-11-01 实锤修复：
        // SimWorldData.load 此前全项目零调用 → city.dat 写了从不读 →
        // 每次重进游戏 SimData.running 恒 false → 都要重新用卷轴开启玩法。
        if (!dataLoaded) {
            dataLoaded = true;
            try {
                SimWorldData.load(world);
            } catch (Throwable t) {
                SimMod.LOGGER.warn("[Sim] 城市数据载入异常（按新城市继续）", t);
            }
        }

        // 必须等到真的有玩家在世界里，且其区块已加载，才能给出"可见且可持久化"的落点。
        if (world.playerEntities == null || world.playerEntities.isEmpty()) {
            if (++waitTicks > MAX_WAIT_TICKS) {
                done = true;
                SimMod.LOGGER.warn("[Sim] 等待玩家 {} tick 后仍未登录，跳过市民补生成"
                        + "（数据层市民将在下次登录时补出）", waitTicks);
            }
            return;
        }

        // rebuild 整个生命周期只做一次；数据载入在上面已保证先行完成。
        if (done) {
            return;
        }
        done = true;
        Entity player = (Entity) world.playerEntities.get(0);
        int spawned = 0;
        try {
            // 先把世界里已持久化的市民实体绑回数据层（load 时刻区块未加载、绑不到；
            // 此刻玩家区块已就绪，持久化实体已在 loadedEntityList → 有实体的不再补生，
            // 否则同一市民会出现"持久化实体 + 补生实体"双实体）。
            SimWorldData.bindLoadedNpcs(world);
            spawned = SimWorldData.rebuildMissingNpcs(world, player.posX, player.posY, player.posZ);
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 市民补生成异常（不影响游戏）", t);
            return;
        }
        SimMod.LOGGER.info("[Sim] 市民补生成完成：在玩家 ({},{},{}) 周围补出 {} 个实体",
                (int) player.posX, (int) player.posY, (int) player.posZ, spawned);
    }
}
