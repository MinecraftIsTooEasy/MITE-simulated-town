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

    /** 游戏内天数（对应原版 gameDay）。 */
    public static int gameDay = 0;

    /** 星期（对应原版 dayOfWeek）。 */
    public static int dayOfWeek = 0;

    private static final DecimalFormat MONEY_FORMAT = new DecimalFormat("#,##0.00");

    private SimData() {
    }

    /** 格式化金额用于显示。 */
    public static String formatMoney(float value) {
        return MONEY_FORMAT.format(value);
    }

    /**
     * 重置为初始状态（新世界/退出世界时调用）。
     *
     * <p>余额不在此重置——它由 {@link com.trhsy.sim.data.SimEconomy#reset()} 负责，
     * 且只在"该存档确实没有经济数据"时才会用到默认值。
     */
    public static void reset() {
        running = false;
        gameDay = 0;
        dayOfWeek = 0;
    }
}
