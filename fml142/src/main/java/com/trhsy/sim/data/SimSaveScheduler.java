package com.trhsy.sim.data;

import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.BuildJobManager;
import net.minecraft.ChatMessage;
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
 * <p>世界卸载 / 服务器停止时的完整落盘由 {@code MinecraftServerMixin} 挂 {@code m()}（=stopServer）完成，
 * 本类只负责周期性的备份与经济推进。
 *
 * <p>由 {@code MinecraftServerMixin} 在 {@code updateTimeLightAndEntities} HEAD 注入调用
 * （FML 1.4.2 无 tick 事件）。
 */
public class SimSaveScheduler {

    /** Mixin 持有的单例（有实例字段，不能 static 化）。 */
    public static final SimSaveScheduler INSTANCE = new SimSaveScheduler();

    /** 保存间隔的下限（秒），与 SimConfig 的校验保持一致。 */
    private static final int MIN_INTERVAL_SECONDS = 30;

    private int tickCounter = 0;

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

    public void onServerTick(MinecraftServer server) {
        // 未开启城市玩法时不做任何事（不提示、不保存）
        if (!SimData.running) {
            return;
        }
        World world = server.worldServers[0];   // 主世界——所有维度共用同一个存档根目录
        if (world == null) {
            return;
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

        // 城市经济与市民生活：饥饿衰减 + 工厂生产周期（对应原版的 Job 阶段机）
        com.trhsy.sim.npc.SimShop.tickHunger(world, this.tickCounter);
        this.tickEconomy(world);

        if (++this.tickCounter < intervalTicks()) {
            return;
        }
        this.tickCounter = 0;


        // 先提示，再保存（保存可能卡顿，先让玩家知道原因）
        server.getConfigurationManager()
                .sendChatMsg(ChatMessage.createFromTranslationKey("chat.sim.saving"));

        SimWorldData.saveBackup(world);
        SimMod.LOGGER.info("[Sim] 定时备份完成（间隔 {} 秒）", com.trhsy.sim.config.SimConfig.autoSaveInterval());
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
        for (com.trhsy.sim.building.SimBuilding b : com.trhsy.sim.building.BuildingManager.all()) {
            com.trhsy.sim.npc.SimShop.runProductionCycle(b);
        }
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
        // 更新基线为"新一天开始时"的累计值。
        this.carryIncome = SimEconomy.totalIncome();
        this.carryExpense = SimEconomy.totalExpense();
        this.lastDayOfWorld = day;

        // 同一个日界推进市民日程：饥饿衰减、每 7 天年龄 +1、刷新头顶显示
        com.trhsy.sim.npc.SimNpcLifecycle.onNewDay(world, day);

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
}
