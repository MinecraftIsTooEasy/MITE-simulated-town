package com.trhsy.sim.npc;

/**
 * 家庭关系类型与好感等级（对应原版 {@code EnumFamilyType} / {@code EnumLevel}）。
 *
 * <p>枚举名与原版逐字一致——存档里关系以 {@code "uuid,TYPE,LEVEL,subLevel"} 持久化
 * （见 {@link SimRelationship#serialize()}），枚举名必须与 1.12.2 原版相同才能兼容旧档。</p>
 */
public final class SimFamily {

    private SimFamily() {
    }

    /** 家庭关系类型，对应原版 {@code EnumFamilyType}。 */
    public enum Type {
        UNRELATED,
        PARTNER,
        SPOUSE,
        PARENT,
        CHILD,
        SIBLING,
        GRANDPARENT,
        GRANDCHILD,
        PARENTSIBLING,
        SIBLINGCHILD,
        COUSIN,
        EXTENDED
    }

    /** 好感等级，对应原版 {@code EnumLevel}（低→高）。 */
    public enum Level {
        ENEMY,
        DESPISE,
        HATE,
        DISLIKE,
        AQUAINTANCE,
        FRIEND,
        GOODFRIEND,
        BESTFRIENDS;

        /** 头顶/关系文本（原版 lang 键的中文值，逐字对齐 zh_cn）。 */
        public String text() {
            switch (this) {
                case BESTFRIENDS:
                    return "最好的朋友";
                case GOODFRIEND:
                    return "好朋友";
                case FRIEND:
                    return "朋友";
                case AQUAINTANCE:
                    return "熟人";
                case DISLIKE:
                    return "不喜欢";
                case HATE:
                    return "讨厌";
                case DESPISE:
                    return "鄙视";
                case ENEMY:
                    return "敌人";
                default:
                    return "未知";
            }
        }

        /** 升一级（封顶 BESTFRIENDS）。 */
        public Level up() {
            Level[] v = values();
            return this.ordinal() >= v.length - 1 ? this : v[this.ordinal() + 1];
        }

        /** 降一级（封底 ENEMY）。 */
        public Level down() {
            return this.ordinal() <= 0 ? this : values()[this.ordinal() - 1];
        }
    }
}
