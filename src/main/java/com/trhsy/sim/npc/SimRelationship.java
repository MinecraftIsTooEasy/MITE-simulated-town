package com.trhsy.sim.npc;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.data.SimWorldData;

import java.util.UUID;

/**
 * 一条市民关系（对应原版 {@code FolkRelationship}）。
 *
 * <p>记录「本人 → 对方」的单向关系：家庭类型、好感等级、好感子等级。
 * 存档序列化为 {@code "uuid,TYPE,LEVEL,subLevel"}，与原版 {@code FolkRelationship.toString()}
 * 完全一致，便于对照旧档。</p>
 */
public final class SimRelationship {

    private final UUID owner;
    private final UUID other;
    private SimFamily.Type familyType;
    private SimFamily.Level level;
    private int subLevel;

    public SimRelationship(UUID owner, UUID other, SimFamily.Type type) {
        this.owner = owner;
        this.other = other;
        this.familyType = type == null ? SimFamily.Type.UNRELATED : type;
        this.level = SimFamily.Level.AQUAINTANCE;
        this.subLevel = 5;
    }

    private SimRelationship(UUID owner, String save) {
        this.owner = owner;
        this.level = SimFamily.Level.AQUAINTANCE;
        this.subLevel = 5;
        this.familyType = SimFamily.Type.UNRELATED;
        this.other = UUID.fromString(save.split(",")[0]);
        try {
            this.familyType = SimFamily.Type.valueOf(save.split(",")[1]);
        } catch (Exception ignored) {
        }
        try {
            this.level = SimFamily.Level.valueOf(save.split(",")[2]);
        } catch (Exception ignored) {
        }
        try {
            this.subLevel = Integer.parseInt(save.split(",")[3]);
        } catch (Exception ignored) {
        }
    }

    public UUID getOther() {
        return other;
    }

    public SimFamily.Type getFamilyType() {
        return familyType;
    }

    public SimFamily.Level getLevel() {
        return level;
    }

    /** 关系文本：对方名字 + 家庭称呼（无家庭称呼时用好感等级）。 */
    public String displayText() {
        NpcData otherData = SimWorldData.npcs().get(other);
        if (otherData == null) {
            return "";
        }
        String title = familyTitle(otherData.getGender());
        if (title.isEmpty()) {
            title = level.text();
        }
        return otherData.getFullName() + ":" + title;
    }

    private String familyTitle(int otherGender) {
        boolean female = otherGender == 1;
        switch (familyType) {
            case PARTNER:
                return female ? "女朋友" : "男朋友";
            case SPOUSE:
                return female ? "妻子" : "丈夫";
            case PARENT:
                return female ? "妈妈" : "爸爸";
            case CHILD:
                return female ? "女儿" : "儿子";
            case SIBLING:
                return female ? "姐妹" : "兄弟";
            case GRANDPARENT:
                return female ? "奶奶" : "爷爷";
            case GRANDCHILD:
                return female ? "孙女" : "孙子";
            case PARENTSIBLING:
                return female ? "姑姑" : "叔叔";
            case SIBLINGCHILD:
                return female ? "侄女" : "侄子";
            case COUSIN:
                return "表兄妹";
            case EXTENDED:
                return "亲戚";
            default:
                return "";
        }
    }

    /**
     * 好感变化（对齐原版 {@code FolkRelationship.addLevel}）：subLevel 每满 10 进一级，
     * 满 BESTFRIENDS 再升级时触发结婚；反向则降级。双向同步（对方关系也变）。
     *
     * @return 是否因本次变化触发了结婚
     */
    public boolean addLevel(int amount) {
        boolean married = false;
        subLevel += amount;
        if (subLevel < 0) {
            subLevel += 10;
            level = level.down();
        } else if (subLevel > 9) {
            subLevel -= 10;
            if (level == SimFamily.Level.BESTFRIENDS) {
                subLevel = 9;
                married = tryMarry();
            } else {
                level = level.up();
            }
        }
        // 同步对方关系（不递归：对方调用时 inverse=false）
        NpcData a = SimWorldData.npcs().get(owner);
        NpcData b = SimWorldData.npcs().get(other);
        if (a != null && b != null) {
            SimRelationship inverse = b.getRelationshipWith(owner);
            if (inverse != null) {
                inverse.applyInverse(amount);
            }
        }
        return married;
    }

    /** 单向应用好感变化（供 addLevel 双向同步时用，不再递归）。 */
    private void applyInverse(int amount) {
        subLevel += amount;
        if (subLevel < 0) {
            subLevel += 10;
            level = level.down();
        } else if (subLevel > 9) {
            subLevel -= 10;
            level = level == SimFamily.Level.BESTFRIENDS ? level : level.up();
            if (level == SimFamily.Level.BESTFRIENDS) {
                subLevel = 9;
            }
        }
    }

    /**
     * 尝试结婚（对齐原版 {@code FolkRelationship.tryMarry} 的条件）：
     * 双方单身、性别不同、均成年、各有住宅、当前关系为 UNRELATED。
     * 成功后双方关系改 SPOUSE、好感拉满，关系持有方（folk1）搬进对方（folk2）住宅，与原版一致。
     *
     * @return 是否结婚成功
     */
    private boolean tryMarry() {
        NpcData a = SimWorldData.npcs().get(owner);
        NpcData b = SimWorldData.npcs().get(other);
        if (a == null || b == null || a.isDead() || b.isDead()) {
            return false;
        }
        if (a.getSpouseId() != null || b.getSpouseId() != null) {
            return false;
        }
        if (a.getGender() == b.getGender()) {
            return false;
        }
        if (a.getAge() < a.getMaturityAge() || b.getAge() < b.getMaturityAge()) {
            return false;
        }
        if (a.getHomeBuildingId() == null || b.getHomeBuildingId() == null) {
            return false;
        }
        if (familyType != SimFamily.Type.UNRELATED) {
            return false;
        }
        // 双方关系改 SPOUSE、好感拉满
        this.familyType = SimFamily.Type.SPOUSE;
        this.level = SimFamily.Level.BESTFRIENDS;
        this.subLevel = 9;
        SimRelationship inverse = b.getRelationshipWith(owner);
        if (inverse != null) {
            inverse.familyType = SimFamily.Type.SPOUSE;
            inverse.level = SimFamily.Level.BESTFRIENDS;
            inverse.subLevel = 9;
        }
        // 原版 FolkRelationship.tryMarry():117-120：folk1（关系持有方 = owner = a）搬进 folk2 的家。
        // 文案逐字对齐原版：Mining13=和、married=正在结婚！、moving=正在搬进、moving1=的家
        // 原版格式：folk1.getName() + and + folk2.getName() + married + folk1.getName()
        //          + moving + folk2.getName() + moving1 + "."
        if (!a.getHomeBuildingId().equals(b.getHomeBuildingId())) {
            com.trhsy.sim.building.SimBuilding bHome =
                    com.trhsy.sim.building.BuildingManager.getById(b.getHomeBuildingId());
            a.evict();
            a.assignHome(bHome);
        }
        String msg = "§d[模拟城市] §f" + a.getFullName() + "和" + b.getFullName()
                + "正在结婚！" + a.getFullName() + "正在搬进" + b.getFullName() + "的家.";
        SimFamilyBroadcaster.broadcast(msg);
        SimWorldData.markDirty();
        SimMod.LOGGER.info("[Sim] 市民结婚：{} 与 {}", a.getFullName(), b.getFullName());
        return true;
    }

    public String serialize() {
        return other + "," + familyType.name() + "," + level.name() + "," + subLevel;
    }

    public static SimRelationship deserialize(UUID owner, String save) {
        try {
            return new SimRelationship(owner, save);
        } catch (Exception e) {
            return null;
        }
    }
}
