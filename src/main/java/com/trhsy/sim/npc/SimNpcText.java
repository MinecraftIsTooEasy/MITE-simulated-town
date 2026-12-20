package com.trhsy.sim.npc;

/**
 * 市民头顶信息的文案与常量（对齐原版 1.12.2 反编译源码）。
 *
 * <h3>源码依据</h3>
 * <ul>
 *   <li>{@code npcCode/NpcData.java:1245-1343} 的 {@code getClientIdentity()} /
 *       {@code getJobTitle()} / {@code getHousingStatus()} / {@code getRelationshipStatus()} /
 *       {@code getHunger()}：头顶六行由 name+age / status / job / house / relationship / hunger 组成；</li>
 *   <li>{@code assets/sim/lang/zh_cn.lang} 的
 *       {@code container.sim.gui_Folk_unemployed}（失业的）、{@code folkData2/3/4/6/7/8/9}
 *       （住房 / 婚恋 / 四档饥饿）、{@code Vocation1/4/5/10}（职业名）；</li>
 *   <li>{@code loader/render/RenderEntityFolk.java:86-166} 的显示规则；</li>
 *   <li>{@code loader/SimmodeStart.java:331-339} 每日饥饿衰减，
 *       {@code :349-353} / {@code :424-429} 每周年龄增长。</li>
 * </ul>
 *
 * <p><b>本树与原版的实现差异（机制一致，通道不同）</b>：原版每 1 秒用
 * {@code PacketReturnHireableFolks} 全量广播 {@code NpcIdentity}；本树走
 * 1.6.4 的 {@code DataWatcher}（同样每秒刷新一次，且只发变化），
 * 避免每秒向所有玩家广播全部市民的大包。显示字段、文案、判定规则均与原版一致。</p>
 */
public final class SimNpcText {

    /**
     * 成年年龄（原版取 {@code race.maturity}；本树统一 18）。
     * 直接引用人口增长的 {@link SimPopulationGrowth#ADULT_AGE}，避免两处各写 18 日后不同步
     * （年龄成长、入住判定、人口增长、头顶显示都用同一个口径）。
     */
    public static final int MATURITY_AGE = SimPopulationGrowth.ADULT_AGE;

    /** 显示距离上限：原版 {@code RenderEntityFolk.java:99} {@code dist < 20.0}。 */
    public static final double DISPLAY_DISTANCE = 20.0D;
    /** 显示六行详情的距离：原版 {@code :104} {@code dist >= 4.0} 只显示两行。 */
    public static final double DETAIL_DISTANCE = 4.0D;

    /** 姓名行缩放 / 颜色（原版 {@code :101} 0.03F、-1 白）。 */
    public static final float NAME_SCALE = 0.03F;
    public static final int NAME_COLOR = -1;
    /** 其余行缩放 / 颜色（原版 {@code :102} 0.02F、-256 黄）。 */
    public static final float LINE_SCALE = 0.02F;
    public static final int LINE_COLOR = -256;

    public static final String UNEMPLOYED = "失业的";          // container.sim.gui_Folk_unemployed
    public static final String HOME_OWNED = "拥有自己的房子";   // container.sim.folkData2
    public static final String HOMELESS = "无家可归的";        // container.sim.folkData3
    public static final String SINGLE = "单身狗";              // container.sim.folkData4（本树未移植婚恋系统）
    public static final String HUNGER_FULL = "吃饱的";         // container.sim.folkData6
    public static final String HUNGER_PECKISH = "有点饿";      // container.sim.folkData7
    public static final String HUNGER_STARVING = "非常饿";     // container.sim.folkData8
    public static final String HUNGER_DYING = "快饿死了";      // container.sim.folkData9（原版含「了」）

    public static final String JOB_BUILDER = "建筑工";         // container.sim.Vocation1 / JobBuilder
    public static final String JOB_FARMER = "农民";            // container.sim.Vocation5 / JobFarmer
    public static final String JOB_MINER = "矿工";             // container.sim.Vocation4 / JobMiner
    public static final String JOB_COURIER = "快递员";         // container.sim.Vocation10 / JobCourier
    /**
     * 工作箱（type=0 养殖箱）的职业名。原版 {@code JobLivestockFarmer} 按动物细分：
     * Vocation12 养牛户 / 13 养猪户 / 14 养鸡户 / 28 养羊户 / 29 养兔户，
     * 没有总称；本树工作箱不区分动物，故保留通用词「养殖工」（唯一有意保留的扩展文案）。
     */
    public static final String JOB_LIVESTOCK = "养殖工";

    private SimNpcText() {
    }

    /**
     * 饥饿四档文本。原版 {@code NpcData.getHunger()} 用 0~10 的 hunger，
     * 阈值 {@code >8 / >4 / >1 / else}（:1329-1336）；本树 hunger 是 0~100，
     * 这里先除以 10 再套用原版阈值，文案完全一致（含原版 1~4 档返回「快饿死了」、
     * &lt;=1 档返回「非常饿」的键值顺序）。
     */
    public static String hungerText(double hunger100) {
        double h = hunger100 / 10.0D;
        if (h > 8.0D) {
            return HUNGER_FULL;
        }
        if (h > 4.0D) {
            return HUNGER_PECKISH;
        }
        if (h > 1.0D) {
            return HUNGER_DYING;
        }
        return HUNGER_STARVING;
    }

    /** 工作箱类型 → 职业名（原版 Vocation 键）。 */
    public static String workBoxJob(int workBoxType) {
        switch (workBoxType) {
            case 0:
                return JOB_LIVESTOCK;
            case 1:
                return JOB_MINER;
            case 2:
                return JOB_COURIER;
            default:
                return JOB_FARMER;
        }
    }
}
