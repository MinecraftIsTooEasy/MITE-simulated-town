package com.trhsy.sim;

import java.text.DecimalFormat;

/**
 * 全局数值状态（对应 1.12.2 原版的 {@code com.trhsy.sim.loader.ModSimLoader}）。
 *
 * <p>本类只承载"与存档无关"的运行时开关与历法计数；<b>金钱余额不在这里</b>，
 * 已迁到 {@link com.trhsy.sim.data.SimEconomy} 并随 {@code city.dat} 持久化
 * （原先是纯静态 float，会多存档串味、且老档缺键时被读成 0）。
 */
public final class SimData {

    // ---------------------------------------------------------------- 数值状态

    /** 模拟是否已启动（对应原版 sim_is_running）。 */
    public static boolean running = false;

    // E3（2026-12-19）：原版 GuiRunMod 三模式（PacketSetupMod.gamemode）。
    // 999=未启动（对应原版 ModSimLoader.gamemode=999），0=正常 / 1=创造 / 2=专业。
    /** 未启动哨兵值（原版 ModSimLoader.gamemode 初值）。 */
    public static final int MODE_NOT_STARTED = 999;
    /** 正常模式（原版 gamemode=0）。 */
    public static final int MODE_NORMAL = 0;
    /** 创造模式（原版 gamemode=1：免材料、快速种植）。 */
    public static final int MODE_CREATIVE = 1;
    /** 专业模式（原版 gamemode=2）。 */
    public static final int MODE_PROFESSIONAL = 2;

    /** 当前游戏模式（存档持久化，见 SimWorldData.state.gamemode）。 */
    public static int gameMode = MODE_NOT_STARTED;

    /** 游戏内天数（对应原版 gameDay）。 */
    public static int gameDay = 0;

    /** 星期（对应原版 dayOfWeek）。 */
    public static int dayOfWeek = 0;

    /** 客户端显示镜像：待雇人数（专用服本地 SimWorldData 永远为空，须由服务端推送）。 */
    public static int clientHireable = 0;

    /** 客户端显示镜像：市民总数（同上）。 */
    public static int clientCitizens = 0;

    private static final DecimalFormat MONEY_FORMAT = new DecimalFormat("#,##0.00");

    private SimData() {
    }

    /** 格式化金额用于显示。 */
    public static String formatMoney(float value) {
        return MONEY_FORMAT.format(value);
    }

    /**
     * 星期中文名（原版 lang {@code container.sim.simSun..simSat} = 周日..周六）。
     * dayOfWeek 由日界推进（0..6 循环），越界时回退到周日，避免数组越界拖垮 HUD 渲染。
     */
    private static final String[] WEEKDAYS = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};

    public static String weekdayName() {
        int i = dayOfWeek;
        return WEEKDAYS[(i >= 0 && i < WEEKDAYS.length) ? i : 0];
    }

    /**
     * 客户端显示镜像专用：一次性写入服务端推送的权威状态。
     *
     * <p>专用服上客户端 JVM 的这些静态字段不会随服务端变化，HUD 若直接读本地副本会永远显示
     * "未开启 / 第 0 天 / 默认余额"。服务端在每次城市数据变更时推送 {@code S2CHudState}，
     * 客户端 apply 调本方法刷新。与原版 {@code PacketUpdateMoney.Handler.handle}
     * （{@code ModSimClientLoader.* = message.*}）完全同构。</p>
     */
    public static void applyClientState(boolean isRunning, int mode, int day, int weekday) {
        running = isRunning;
        gameMode = mode;
        gameDay = day;
        dayOfWeek = weekday;
    }

    /** 客户端显示镜像：待雇人数与市民总数（自造左下角 UI 用）。 */
    public static void applyClientPopulation(int hireable, int citizens) {
        clientHireable = hireable;
        clientCitizens = citizens;
    }

    /**
     * 重置为初始状态（新世界/退出世界时调用）。
     *
     * <p>余额不在此重置——它由 {@link com.trhsy.sim.data.SimEconomy#reset()} 负责，
     * 且只在"该存档确实没有经济数据"时才会用到默认值。
     */
    public static void reset() {
        running = false;
        gameMode = MODE_NOT_STARTED;
        gameDay = 0;
        dayOfWeek = 0;
    }
}
