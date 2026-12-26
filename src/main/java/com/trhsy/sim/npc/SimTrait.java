package com.trhsy.sim.npc;

import java.util.Random;

/**
 * 市民特质（忠实移植原版 1.12.2 {@code npcCode/traits/Trait*} / {@code Traits.loadTraits()}）。
 *
 * <p>10 个特质的名称与描述逐字取自 {@code assets/sim/lang/zh_cn.lang:1107-1128}；
 * {@code generate()} 按原版 {@code NpcData.generateTraits():2108-2125} 为市民生成 3 个
 * 互不重复、互不对立的特质（讨厌户外活动 ↔ 喜欢户外活动）。</p>
 */
public enum SimTrait {
    WORKAHOLIC("工作狂", "工作狂喜欢工作，技能的发展速度是普通人的两倍，失业使这些人不快乐，保持高就业率！", null),
    BRAVE("勇敢的", "勇敢的人能成为更好的士兵,他们在杀死暴徒之间等待的时间只有普通士兵的一半,他们的士兵技能也提升了两倍。", null),
    DWARVEN_HERITAGE("矮人血脉", "有矮人血统的人挖矿更快,给他们一个鹤嘴锄,他们的挖掘速度将是普通矿工的两倍,虽然他们更喜欢采矿,但他们仍然是优秀的玻璃制造商。", null),
    FRIENDLY("友善的", "友善的人总是出去交朋友,他们很少与其他人关系不好,当他们没有朋友时会变得不开心。", null),
    GREEN_THUMB("擅长农作", "擅长农作的人是更好的庄稼种植者,他们可以以两倍的速度种植,耕种和收获", null),
    HATES_OUTDOORS("讨厌户外活动", "讨厌户外活动的人更喜欢户内活动,他们不喜欢户外工作,也讨厌在农场工作。", "LOVES_OUTDOORS"),
    NIGHT_OWL("夜猫子", "夜幕降临时,夜猫子们不会在室内呆太多时间,他们会在夜间漫步,也会继续原有的工作。", null),
    STRONG("强壮的", "强壮的人可以更快地做体力劳动，无论是采矿、伐木、建筑还是挖沙。", null),
    LOVES_OUTDOORS("喜欢户外活动", "喜欢户外活动的人喜欢悠闲地散步,他们喜欢开放的空间,在外面工作会使他们的的工作效率提高。", "HATES_OUTDOORS"),
    RELIGIOUS("宗教信仰的", "宗教人士喜欢每天去教堂祈祷,不能这样做会让他们不开心,确保你在镇上建了一座教堂。", null);

    public final String traitName;
    public final String traitDesc;
    /** 原版 {@code Trait.traitOpposite} 的对立特质枚举名。 */
    public final String opposite;

    SimTrait(String traitName, String traitDesc, String opposite) {
        this.traitName = traitName;
        this.traitDesc = traitDesc;
        this.opposite = opposite;
    }

    public static SimTrait byName(String name) {
        if (name != null) {
            for (SimTrait t : values()) {
                if (t.name().equals(name) || t.traitName.equals(name)) {
                    return t;
                }
            }
        }
        return null;
    }

    public boolean conflictsWith(SimTrait other) {
        if (other == null) {
            return false;
        }
        return this == other || this.name().equals(other.opposite);
    }

    /** 原版 {@code Traits.traitList}（顺序与 {@code Traits.loadTraits():38-47} 一致）。 */
    private static final SimTrait[] POOL = {
            WORKAHOLIC, BRAVE, DWARVEN_HERITAGE, FRIENDLY, GREEN_THUMB,
            HATES_OUTDOORS, NIGHT_OWL, STRONG, LOVES_OUTDOORS, RELIGIOUS
    };

    /** 原版 {@code NpcData.generateTraits()} 的三元组（互斥且不对立）。 */
    public static SimTrait[] generate(Random rand) {
        Random r = rand == null ? new Random() : rand;
        // 原版 trait1/trait2 从 traits[0..length-2] 抽，trait3 从 traits[0..length-1] 抽
        SimTrait t1 = POOL[r.nextInt(POOL.length - 1)];
        SimTrait t2 = POOL[r.nextInt(POOL.length - 1)];
        int guard = 0;
        while (t2.conflictsWith(t1) && guard++ < 64) {
            t2 = POOL[r.nextInt(POOL.length - 1)];
        }
        SimTrait t3 = POOL[r.nextInt(POOL.length)];
        guard = 0;
        while ((t3.conflictsWith(t1) || t3.conflictsWith(t2)) && guard++ < 64) {
            t3 = POOL[r.nextInt(POOL.length)];
        }
        return new SimTrait[]{t1, t2, t3};
    }
}
