package com.trhsy.sim.data;

import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.BuildJobManager;
import moddedmite.rustedironcore.api.event.Handlers;
import moddedmite.rustedironcore.api.event.listener.ITickListener;
import net.minecraft.ChatMessageComponent;
import net.minecraft.World;
import net.minecraft.server.MinecraftServer;

/**
 * 模拟城市 —— 定时保存调度器（用户指定方案 2A）。
 *
 * <h3>行为（按用户要求）</h3>
 * <ol>
 *   <li>每 <b>5 分钟</b>触发一次</li>
 *   <li><b>仅在「城市玩法已开启」时</b>才提示并保存——即 {@link SimData#running}（对应原版 {@code sim_is_running}，
 *       由「模拟城市启动卷轴」{@code ItemSimULoader} 打开设置界面后置为 true，且已随存档持久化）</li>
 *   <li>保存前在聊天框广播提示：「模拟城市mod即将保存城市数据 期间可能卡顿」</li>
 *   <li>数据写入 {@code <世界目录>/sim/backup/} 下的带时间戳备份</li>
 * </ol>
 *
 * <p>世界卸载 / 服务器停止时的完整落盘由 {@code SimEventRIC} 挂 {@code Handlers.WorldLoad} 完成，
 * 本类只负责周期性的备份。
 *
 * <p>钩子用 RIC 的 {@link ITickListener#onServerTick(MinecraftServer)}，
 * 而不是自己 Mixin {@code MinecraftServer}——服务端专属、语义明确、且不必碰原版方法。
 */
public class SimSaveScheduler implements ITickListener {

    /** 保存间隔的下限（秒），与 SimConfig 的校验保持一致。 */
    private static final int MIN_INTERVAL_SECONDS = 30;

    /** 注册到 RIC Tick 总线的唯一实例（供 {@link #reset()} 重置计数）。 */
    private static SimSaveScheduler instance;

    private int tickCounter = 0;

    /** HUD 状态兜底推送节拍：每 20 tick（1 秒）一次，覆盖不经过金额变更的人口变化
     *  （雇佣/生成/寿终）——这些没有走 SimEconomy，不能靠金额变更时的即时推送同步。 */
    private int hudSyncCounter = 0;

    /** 玩家上一次的维度号：检测进/出下界时重推 HUD 状态（原版 UI 按 dimension 下移）。
     *  key 用 UUID 而非实体引用，避免玩家退出重进后残留强引用。 */
    private final java.util.Map<String, Integer> lastPlayerDimensions = new java.util.HashMap<>();

    // ---- 每日收支提示状态（日界自增触发） ----
    /** 上次已结算的天数；-1 表示尚未初始化（首拍只建基线、不弹提示）。 */
    private int lastDayOfWorld = -1;
    /** 上一次日界结算时的累计收入/支出，用于算出"昨日"增量。 */
    private float carryIncome = 0.0F;
    private float carryExpense = 0.0F;

    /**
     * 本次应等待的 tick 数。间隔改由配置项 {@code autoSaveInterval}（秒）决定，
     * 默认 300 秒——与改造前写死的 5 分钟一致；这样调间隔不必改代码。
     */
    private static int intervalTicks() {
        int seconds = Math.max(MIN_INTERVAL_SECONDS, com.trhsy.sim.config.SimConfig.autoSaveInterval());
        return 20 * seconds;
    }

    @Override
    public void onServerTick(MinecraftServer server) {
        // 未开启城市玩法时不做任何事（不提示、不保存）
        if (!SimData.running) {
            return;
        }
        // 与 SimNpcRebuildScheduler 同一层防御：RIC 的 tick 回调在部分生命周期
        // （服务器尚未完全启动 / 世界正在卸载）可能给出 null server 或空数组，
        // 直接 worldServers[0] 会 NPE 打断整条 tick 总线。
        if (server == null || server.worldServers == null || server.worldServers.length == 0) {
            return;
        }
        World world = server.worldServers[0];   // 主世界——所有维度共用同一个存档根目录
        if (world == null) {
            return;
        }

        // 玩家进/出下界时重推 HUD：S2CHudState 带 dimension，原版 UI 据此下移 20 像素。
        // RIC/FML 没有维度变更事件钩子，用每 tick 对比维度号代替（仅在变化时发包）。
        this.checkPlayerDimensions(server);

        // HUD 状态兜底推送：人口/雇佣/寿终不经过金额变更，靠这里每秒同步一次。
        if (++this.hudSyncCounter >= 20) {
            this.hudSyncCounter = 0;
            com.trhsy.sim.network.SimNetwork.syncHudState();
        }

        // 每日收支提示：检测日界自增（自然过夜或睡觉快进都会触发）
        this.checkDailyIncome(world);

        // 人口自然增长：每现实 60 秒检查「所有成年市民均有住宅」→ 生成 1 名（原版 checkAndSpawnNewNpc）
        com.trhsy.sim.npc.SimPopulationGrowth.onServerTick(world);

        // 推进所有进行中的建筑任务（每个 tick 走一点，料尽自动续建）
        BuildJobManager.tickAll(world);

        // 住宅入住兜底：每 5 秒把无家可归的成年市民安排进有空位的住宅
        // （住宅落成时另有一次性立即分配，见 BuildJob#completeBuilding）
        com.trhsy.sim.npc.SimHousing.onServerTick(world);

        // 店员营业/打烊售货（原版 JobTaskShopkeep:11600 关门 → feedFolks 喂全城 + 广播）
        // 饥饿衰减在 NpcData.onNewDay（每日 -1）与 JobTask.begin（每任务 -0.02），不再凭空掉值
        com.trhsy.sim.npc.SimShop.tickShopClosing(world);
        // 职业任务阶段机（原版 Job.onUpdate → JobTask.update 每 tick 驱动）
        com.trhsy.sim.npc.SimJobRunner.onTick(world);
        com.trhsy.sim.building.SimTerrainFormer.onTick(world);
        // 畜牧场阶段机（原版 JobDairyFarmer/JobEggFarmer/JobShepherd/JobLivestockFarmer）
        com.trhsy.sim.npc.SimLivestock.tickRanches(world);
        this.tickEconomy(world);

        // D7：城市自动停雨（原版 ConfigLoader.stopRain，每 tick 检测）
        com.trhsy.sim.util.SimWeatherControl.onServerTick(world);

        if (++this.tickCounter < intervalTicks()) {
            return;
        }
        this.tickCounter = 0;


        // 先提示，再保存（保存可能卡顿，先让玩家知道原因）
        server.getConfigurationManager()
                .sendChatMsg(ChatMessageComponent.createFromTranslationKey("chat.sim.saving"));

        SimWorldData.saveBackup(world);
        SimMod.LOGGER.info("[Sim] 定时备份完成（间隔 {} 秒）", com.trhsy.sim.config.SimConfig.autoSaveInterval());
    }

    /**
     * 检测玩家维度变化并重推 HUD 状态（含 dimension）。
     *
     * <p>{@code S2CHudState} 在玩家登录时推一次，但之后进/出下界 dimension 会变，
     * 原版 UI 需要在下界整体下移 20 像素。RIC/FML 无维度变更事件，故每 tick 对比，
     * 只在变化时发包（无变化零开销）。玩家退出后从 map 移除，避免残留。</p>
     */
    private void checkPlayerDimensions(MinecraftServer server) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (World w : server.worldServers) {
            if (w == null || w.playerEntities == null) {
                continue;
            }
            for (Object o : w.playerEntities) {
                if (!(o instanceof net.minecraft.ServerPlayer)) {
                    continue;
                }
                net.minecraft.ServerPlayer sp = (net.minecraft.ServerPlayer) o;
                String key = sp.getEntityName();
                seen.add(key);
                Integer prev = lastPlayerDimensions.get(key);
                if (prev == null || prev != sp.dimension) {
                    lastPlayerDimensions.put(key, sp.dimension);
                    com.trhsy.sim.network.SimNetwork.sendToClient(sp,
                            com.trhsy.sim.network.packets.S2CHudState.capture(sp.dimension));
                }
            }
        }
        // 清理已退出玩家的记录。
        lastPlayerDimensions.keySet().retainAll(seen);
    }

    /** 让外部（如测试命令）能查询当前累计 ticks。 */
    public int getTickCounter() {
        return this.tickCounter;
    }

    /** 工厂生产周期计数（每 {@link #ECON_INTERVAL_TICKS} 拍结算一次）。 */
    private int econCounter = 0;

    /**
     * 工厂生产周期（对应原版各 {@code Job} 的阶段机）。
     *
     * <p>间隔取 20 秒（400 拍）：原版的加工周期也大致是这个量级，太快会让城市产出滚雪球。
     * 原料不足、产物放不下时本拍什么都不做，等玩家补料——这与原版一致（原版由玩家往店里放料）。</p>
     */
    private static final int ECON_INTERVAL_TICKS = 400;

    private void tickEconomy(World world) {
        if (++this.econCounter < ECON_INTERVAL_TICKS) {
            return;
        }
        this.econCounter = 0;
        // 生产周期已由 SimJobRunner / SimLivestock 按原版职业阶段机逐 tick 驱动，不再走 400 tick 瞬时周期
    }

    /**
     * 每日收支提示（按用户要求改造：触发时机从"每天 6:00 起床"改为"新一天第一刻"）。
     *
     * <h3>触发条件</h3>
     * <p>以 {@link World#getDayOfWorld()} 的<b>整数自增</b>为唯一触发锚点。R196 反编译源码实证：
     * 自然过夜由 {@code WorldServer.tick} 每 tick {@code advanceTotalWorldTime} 推进（WorldServer.java:322），
     * 玩家睡觉由 {@code WorldServer.runSleepTicks} 把时间快进到日出（WorldServer.java:567
     * {@code advanceTotalWorldTime(ticks_slept)}），两者都会让 {@code getDayOfWorld()} 自增。
     * 因此无论"睡觉跳过黑夜"还是"自然熬夜到天亮"，都在<b>新一天的第一刻</b>触发，
     * 精准覆盖"玩家睡觉唤醒时弹出昨日收支"的需求。</p>
     *
     * <h3>提示内容</h3>
     * <p>展示"昨日"（日界跨越前最后完整的一天）的收入、支出、净收益与当前余额。
     * 收入/支出取自 {@code SimEconomy} 只增不减的累计字段，与日界基线相减得到当日增量。</p>
     *
     * <h3>弹出时机</h3>
     * <p>在日界自增后的<b>首个服务端 tick</b>弹出（即新一天第一刻）。仅当城市玩法已开启且有玩家在线时弹出；
     * 无人在线或检测到切档/经济重置时静默重建基线，避免回城补弹陈旧或错误的汇总。</p>
     */
    private void checkDailyIncome(World world) {
        int day = world.getDayOfWorld();
        if (day <= 0) {
            return;
        }
        if (this.lastDayOfWorld < 0) {
            // 首拍：建立基线（记录当前天与当前累计值），不弹提示。
            this.lastDayOfWorld = day;
            this.carryIncome = SimEconomy.totalIncome();
            this.carryExpense = SimEconomy.totalExpense();
            return;
        }
        if (day < this.lastDayOfWorld) {
            // 切存档 / 世界重置导致天数回退：重建基线，不弹（避免显示错误汇总）。
            this.lastDayOfWorld = day;
            this.carryIncome = SimEconomy.totalIncome();
            this.carryExpense = SimEconomy.totalExpense();
            return;
        }
        // 经济被重置（如城市关闭后重开）导致累计值回退：重建基线，不弹旧汇总。
        if (SimEconomy.totalIncome() < this.carryIncome || SimEconomy.totalExpense() < this.carryExpense) {
            this.lastDayOfWorld = day;
            this.carryIncome = SimEconomy.totalIncome();
            this.carryExpense = SimEconomy.totalExpense();
            return;
        }
        if (day == this.lastDayOfWorld) {
            return; // 仍是同一天，未跨日界
        }

        // 已跨入新的一天：计算"昨日"（上一天）的收支增量。
        float yesterdayIncome = SimEconomy.totalIncome() - this.carryIncome;
        float yesterdayExpense = SimEconomy.totalExpense() - this.carryExpense;

        // 推进城市自有的天数/星期计数（原版 SimmodeStart.java:290-295：dayOfWeek 0..6 循环、
        // gameDay++）。主树存档 state.gameDay/dayOfWeek 读写齐全，但此前从未推进，
        // 导致 /sim status 永远显示"第 0 天 星期 0"。以世界天数为权威，按跨越的天数补推，
        // 这样睡觉快进多天也不会漏。⚠ 必须在 lastDayOfWorld 被覆盖前取差值。
        int daysPassed = day - this.lastDayOfWorld;
        // 跨日前的星期必须在外面取：下面循环会把 SimData.dayOfWeek 推到最终值，
        // 而市民日程要按经过的每一天分别判定成长日，不能只看最后一天。
        int startDayOfWeek = com.trhsy.sim.SimData.dayOfWeek;
        if (daysPassed > 0) {
            for (int d = 0; d < daysPassed; d++) {
                com.trhsy.sim.SimData.dayOfWeek = com.trhsy.sim.SimData.dayOfWeek >= 6
                        ? 0 : com.trhsy.sim.SimData.dayOfWeek + 1;
                com.trhsy.sim.SimData.gameDay++;
            }
            SimWorldData.markDirty();
            // 天数/星期变了，同步给所有客户端刷新数据 UI（原版 SimmodeStart 日界也 sendToAll）。
            com.trhsy.sim.network.SimNetwork.syncHudState();
        }

        // 更新基线为"新一天开始时"的累计值。
        this.carryIncome = SimEconomy.totalIncome();
        this.carryExpense = SimEconomy.totalExpense();
        this.lastDayOfWorld = day;

        // 同一个日界推进市民日程：饥饿衰减、每 7 天年龄 +1、刷新头顶显示
        // （原版 SimmodeStart 的日界逻辑，见 SimNpcLifecycle 类注释）
        com.trhsy.sim.npc.SimNpcLifecycle.onNewDay(world, day, daysPassed, startDayOfWeek);

        // 仅在玩家在线时弹出（无人在线则静默推进，避免回城补弹）。
        if (world.playerEntities == null || world.playerEntities.isEmpty()) {
            return;
        }
        int yesterday = day - 1;
        for (Object o : world.playerEntities) {
            if (!(o instanceof net.minecraft.EntityPlayer)) {
                continue;
            }
            net.minecraft.EntityPlayer p = (net.minecraft.EntityPlayer) o;
            p.addChatMessage("§6[模拟城市] §f第 §e" + day + " §f天 · 每日收支汇总");
            p.addChatMessage("§a▲ 昨日（第 " + yesterday + " 天）收入：+" + SimData.formatMoney(yesterdayIncome));
            p.addChatMessage("§c▼ 昨日支出：-" + SimData.formatMoney(yesterdayExpense));
            float net = yesterdayIncome - yesterdayExpense;
            String netColor = net >= 0.0F ? "§a" : "§c";
            String netSign = net >= 0.0F ? "+" : "-";
            p.addChatMessage(netColor + "净收益 " + netSign + SimData.formatMoney(Math.abs(net))
                    + " §7· 当前余额 §e" + SimData.formatMoney(SimEconomy.money()));
        }
        SimMod.LOGGER.info("[Sim] 每日收支提示：昨日(第{}天)收入 +{} / 支出 -{}", yesterday,
                SimData.formatMoney(yesterdayIncome), SimData.formatMoney(yesterdayExpense));
    }

    /** 注册到 RIC Tick 总线。 */
    public static void register() {
        instance = new SimSaveScheduler();
        Handlers.Tick.register(instance);
        SimMod.LOGGER.info("[Sim] 定时保存调度器已挂载");
    }

    /** 重置计数（服务器重启 / 重进世界时由 {@code SimEventRIC.onServerStarted} 调用）。 */
    public static void reset() {
        if (instance != null) {
            instance.tickCounter = 0;
            instance.econCounter = 0;
            instance.hudSyncCounter = 0;
            instance.lastPlayerDimensions.clear();
            // 重置每日收支基线：新服务器生命周期重新建基线，避免跨世界/跨重启显示陈旧汇总。
            instance.lastDayOfWorld = -1;
            instance.carryIncome = 0.0F;
            instance.carryExpense = 0.0F;
            // 所有跨存档的静态节拍 / 去重缓存统一在这里清：
            // 旧实现只有 SimShop.reset 被调到，SimHousing / SimPopulationGrowth 的 reset
            // 定义后从未接线，切档后残留上一世界的计数器与基线。
            com.trhsy.sim.npc.SimShop.reset();
            com.trhsy.sim.npc.SimHousing.reset();
            com.trhsy.sim.npc.SimPopulationGrowth.reset();
            com.trhsy.sim.npc.SimLivestock.reset();
            com.trhsy.sim.npc.SimCommodityStall.reset();
            // 与 SimWorldData.resetAll() 对齐：切到「已有存档」时不走 resetAll，
            // 这些服务端静态运行时态若不清会沿用上一世界的商品池/物价/职业状态/地形任务/实体注册表。
            com.trhsy.sim.bank.SimBank.reset();
            com.trhsy.sim.util.PricesForBlocks.reset();
            com.trhsy.sim.npc.SimJobRunner.reset();
            com.trhsy.sim.building.SimTerrainFormer.reset();
            com.trhsy.sim.entity.NpcRegistry.clear();
            // 天气停雨广播日缓存：同样按世界 identityHashCode 作 key，切档后旧条目会残留；
            // 新世界若复用相同 hash 且游戏日相同，首次"停雨"提示会被误判为已播而吞掉。
            com.trhsy.sim.util.SimWeatherControl.reset();
        }
    }
}
