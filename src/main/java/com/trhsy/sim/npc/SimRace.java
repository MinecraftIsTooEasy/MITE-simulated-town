package com.trhsy.sim.npc;

/**
 * 市民种族（忠实移植原版 1.12.2 {@code npcCode/race/Race*}）。
 *
 * <p>原版 {@code Races.loadRaces()} 注册 4 个种族，名称与描述取自
 * {@code assets/sim/lang/zh_cn.lang:1235-1244}：
 * <ul>
 *   <li>{@code RaceHuman} / {@code RaceOrc}：{@code maturity=18, lifespan=110}；</li>
 *   <li>{@code RaceElf} / {@code RaceDarkElf}：{@code maturity=26, lifespan=250}。</li>
 * </ul>
 * 原版 {@code NpcData.assignRace()} 构造新市民时从 4 个种族中随机取一个，
 * 成年/寿终/生育年龄上限均按 {@code race.maturity} 与 {@code race.lifespan} 判定。</p>
 */
public enum SimRace {
    HUMAN("人族", "人类是居住在地球上的有意识生命的一般种族。他们是如何到达Minecraftia的还不清楚。", 18, 110),
    ORC("兽人", "兽人可能看起来很可怕，也可以随心所欲，但几乎总是温和的动物。", 18, 110),
    ELF("精灵", "精灵是一个神话般的种族，它是在矿难高地进化而来的。", 26, 250),
    DARK_ELF("暗夜精灵", "暗夜精灵是高地精灵的远祖。", 26, 250);

    public final String raceName;
    public final String desc;
    /** 成年年龄（原版 {@code Race.maturity}）。 */
    public final int maturity;
    /** 寿命（原版 {@code Race.lifespan}）。 */
    public final int lifespan;

    SimRace(String raceName, String desc, int maturity, int lifespan) {
        this.raceName = raceName;
        this.desc = desc;
        this.maturity = maturity;
        this.lifespan = lifespan;
    }

    public static SimRace byName(String name) {
        if (name != null) {
            for (SimRace r : values()) {
                if (r.name().equals(name) || r.raceName.equals(name)) {
                    return r;
                }
            }
        }
        return HUMAN;
    }
}
