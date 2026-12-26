package com.trhsy.sim.data;

import com.trhsy.sim.SimMod;
import moddedmite.rustedironcore.api.event.Handlers;
import moddedmite.rustedironcore.api.event.listener.ITickListener;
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
 * <p>挂在 {@code Handlers.Tick} 上，等<b>世界里有玩家</b>后再执行一次 rebuild，
 * 落点用玩家真实坐标（其区块必然已加载 → 实体立即可见，且能正常持久化到 region）。
 * 用静态 {@code done} 标记保证整个服务器生命周期只执行一次，避免重复生成。
 */
public final class SimNpcRebuildScheduler implements ITickListener {

    /** 整个服务器生命周期只补一次。 */
    private static boolean done = false;

    /** 当前生命周期是否已加载过城市数据（city.dat）。 */
    private static boolean dataLoaded = false;

    /** 上一个 tick 看到的 server 实例：Minecraft 单机「退出世界→再进世界」会重建 server，
     * 静态状态必须随新实例重置，否则 NPCS/done 残留上一世界的旧态。 */
    private static MinecraftServer lastServer;

    /** 连续找不到玩家的容忍 tick 数（约 5 秒）；超过则放弃，避免每 tick 空转。 */
    private static int waitTicks = 0;

    /** 补生成连续异常次数：瞬时异常允许下一 tick 重试，超过上限才放弃，避免刷屏。 */
    private static int rebuildErrors = 0;

    private static final int MAX_REBUILD_ERRORS = 5;

    /**
     * 是否因"等待玩家超时"而放弃过。
     *
     * <p>专用服常见场景：服务器先开、玩家几分钟后才进。旧实现超时后直接
     * {@code done=true} 并永久不再补生成，注释里承诺的"下次登录补出"没有任何触发点，
     * 结果存档里有市民、世界里一个都没有。用本标记区分"超时放弃"与"已经补完"，
     * 前者在玩家登录时重新放行。</p>
     */
    private static boolean gaveUp = false;

    private static final int MAX_WAIT_TICKS = 100;

    public static void reset() {
        done = false;
        dataLoaded = false;
        waitTicks = 0;
        rebuildErrors = 0;
        gaveUp = false;
        lastServer = null;
    }

    /**
     * 玩家登录时重新放行补生成（只对"超时放弃"生效，不重复补已完成的）。
     * 由 {@link com.trhsy.sim.event.SimEvent#onPlayerLoggedIn} 调用。
     */
    public static void onPlayerLoggedIn() {
        if (!gaveUp) {
            return;
        }
        gaveUp = false;
        done = false;
        waitTicks = 0;
        rebuildErrors = 0;
        SimMod.LOGGER.info("[Sim] 玩家登录：重新安排市民补生成");
    }

    @Override
    public void onServerTick(MinecraftServer server) {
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
            rebuildErrors = 0;
            gaveUp = false;
        }

        // 城市数据载入（不依赖玩家坐标，世界可用即读）。此前 SimWorldData.load 全项目零调用 →
        // city.dat 写了从不读 → 每次重进游戏都要重新用卷轴开启玩法。现在随新生命周期先行载入。
        if (!dataLoaded) {
            try {
                boolean hasSave = SimWorldData.getDataFile(world).exists();
                SimWorldData.load(world);
                if (!hasSave) {
                    // 确实没有 city.dat → 清掉上一世界残留的静态态，避免串档。
                    SimWorldData.resetAll();
                }
                dataLoaded = true;
            } catch (Throwable t) {
                // 载入异常不置 dataLoaded、也不按"无存档"重置，下一 tick 可重试；
                // load 内部已自行 catch 并返回 false（损坏存档按保留当前数据处理）。
                SimMod.LOGGER.warn("[Sim] 城市数据载入异常（保留当前数据，不重置）", t);
                return;
            }
            // 服务端加载自检：一条日志就能判读玩法是否就绪，不必靠猜。
            SimMod.LOGGER.info("[Sim] 服务端城市数据就绪：玩法={} 模式={} 蓝图={} 市民={} 建筑={}",
                    com.trhsy.sim.SimData.running ? "已开启" : "未开启",
                    com.trhsy.sim.SimData.gameMode,
                    com.trhsy.sim.building.BlueprintRegistry.all().size(),
                    SimWorldData.npcs().size(),
                    com.trhsy.sim.building.BuildingManager.count());
        }

        // 已完成或已超时放弃：直接返回，不再每 tick 刷 WARN。
        // ⚠ 实测（runServer）旧顺序把本判断放在玩家检查之后，超时后 done=true 仍继续
        // ++waitTicks，每 tick 打一条"等待玩家 N tick"警告，几分钟就能刷满日志。
        // 玩家登录时 onPlayerLoggedIn() 只重置 gaveUp 分支，不会误放行"已补完"的情况。
        if (done) {
            return;
        }

        // 必须等到真的有玩家在世界里，且其区块已加载，才能给出"可见且可持久化"的落点。
        if (world.playerEntities == null || world.playerEntities.isEmpty()) {
            if (++waitTicks > MAX_WAIT_TICKS) {
                done = true;
                gaveUp = true;
                SimMod.LOGGER.warn("[Sim] 等待玩家 {} tick 后仍未登录，跳过市民补生成"
                        + "（数据层市民将在下次登录时补出）", waitTicks);
            }
            return;
        }
        Entity player = (Entity) world.playerEntities.get(0);
        int spawned = 0;
        try {
            // 先把世界里已持久化的市民实体绑回数据层（load 时刻区块未加载、绑不到；
            // 此刻玩家区块已就绪，持久化实体已在 loadedEntityList → 有实体的不再补生，
            // 否则同一市民会出现"持久化实体 + 补生实体"双实体）。
            SimWorldData.bindLoadedNpcs(world);
            spawned = SimWorldData.rebuildMissingNpcs(world, player.posX, player.posY, player.posZ);
            rebuildErrors = 0;
            done = true;
        } catch (Throwable t) {
            // 仅在补生成真正成功后才置 done：瞬时异常允许下一 tick 重试，
            // 连续失败达到上限才放弃，避免每 tick 刷 WARN。
            if (++rebuildErrors >= MAX_REBUILD_ERRORS) {
                done = true;
                SimMod.LOGGER.warn("[Sim] 市民补生成连续异常 {} 次，放弃本轮补生成", rebuildErrors, t);
            } else {
                SimMod.LOGGER.warn("[Sim] 市民补生成异常（第 {} 次，下一 tick 重试）", rebuildErrors, t);
            }
            return;
        }
        SimMod.LOGGER.info("[Sim] 市民补生成完成：在玩家 ({},{},{}) 周围补出 {} 个实体",
                (int) player.posX, (int) player.posY, (int) player.posZ, spawned);
    }

    /** 注册到 RIC Tick 总线。 */
    public static void register() {
        Handlers.Tick.register(new SimNpcRebuildScheduler());
        SimMod.LOGGER.info("[Sim] 市民补生成调度器已挂载");
    }
}
