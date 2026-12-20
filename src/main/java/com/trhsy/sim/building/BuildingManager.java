package com.trhsy.sim.building;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.npc.NpcData;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 建筑实例的全局登记表（对应原版 {@code ModSimLoader.buildings} + {@code getBuildingByV3} 等查询）。
 *
 * <p>挂静态字段，服务端与客户端都会引用（客户端用于界面展示），但<b>权威数据仅服务端维护</b>。
 * 以"控制箱坐标"为键反查建筑，因为控制箱是玩家右键与建筑身份的共同锚点。
 */
public final class BuildingManager {

    /** 全部建筑：id → 实例。 */
    private static final Map<UUID, SimBuilding> BY_ID = new LinkedHashMap<>();
    /** 控制箱坐标 → 建筑 id。 */
    private static final Map<String, UUID> BY_CONTROL = new LinkedHashMap<>();

    private BuildingManager() {
    }

    /** 控制箱坐标键。 */
    public static String controlKey(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    public static void register(SimBuilding b) {
        if (b == null || b.id == null) {
            return;
        }
        // 旧存档 / 旧版本兜底：住宅容量为 0 会让 hasFreeResidentSlot() 永远 false，
        // getEmptyHome() 于是永远返回 null —— 表现就是「市民始终不入住」。
        // 这里就地修正为 1 个床位，保证任何住宅至少能住人。
        if (b.isResidential() && b.maxResidents <= 0) {
            b.maxResidents = 1;
            SimMod.LOGGER.info("[Sim] 修正住宅容量：{} 原 maxResidents=0 → 1（旧存档兼容）", b.blueprintName);
        }
        // 同类兜底：旧档工作建筑 maxWorkers=0 会让 hasFreeWorkerSlot() 永远 false，
        // 控制箱招募列表永远显示满员、市民无法上岗。修正为新建时默认的 2 个工位。
        if (b.isWork() && b.maxWorkers <= 0) {
            b.maxWorkers = 2;
            SimMod.LOGGER.info("[Sim] 修正工人槽：{} 原 maxWorkers=0 → 2（旧存档兼容）", b.blueprintName);
        }
        BY_ID.put(b.id, b);
        BY_CONTROL.put(controlKey(b.controlX, b.controlY, b.controlZ), b.id);
        b.logPlacement();
    }

    public static SimBuilding getById(UUID id) {
        return id == null ? null : BY_ID.get(id);
    }

    /** 按控制箱坐标反查建筑（玩家右键控制箱 / 招募包用它定位建筑）。 */
    public static SimBuilding getByControl(int x, int y, int z) {
        UUID id = BY_CONTROL.get(controlKey(x, y, z));
        return id == null ? null : BY_ID.get(id);
    }

    /** 从居民/工人列表中移除某 NPC，并清理空壳建筑。 */
    public static void releaseResident(UUID buildingId, UUID npcId) {
        SimBuilding b = getById(buildingId);
        if (b != null) {
            b.residents.remove(npcId);
        }
    }

    public static void releaseWorker(UUID buildingId, UUID npcId) {
        SimBuilding b = getById(buildingId);
        if (b != null) {
            b.workers.remove(npcId);
        }
    }

    /** 找一栋还有空位的住宅（NPC 自动入住用）。 */
    public static SimBuilding getEmptyHome() {
        for (SimBuilding b : BY_ID.values()) {
            if (b.hasFreeResidentSlot()) {
                return b;
            }
        }
        return null;
    }

    public static Collection<SimBuilding> all() {
        return BY_ID.values();
    }

    public static int count() {
        return BY_ID.size();
    }

    /** 统计各类型数量（命令 / 调试用）。 */
    public static int countType(String type) {
        int n = 0;
        for (SimBuilding b : BY_ID.values()) {
            if (type.equals(b.type)) {
                n++;
            }
        }
        return n;
    }

    /** 列出所有建筑（命令用）。 */
    public static List<String> describeAll() {
        List<String> out = new ArrayList<>();
        for (SimBuilding b : BY_ID.values()) {
            String detail;
            if (b.isResidential()) {
                detail = "居民 " + b.residents.size() + "/" + b.maxResidents;
            } else if (b.isWork()) {
                detail = "工人 " + b.workers.size() + "/" + b.maxWorkers + " (" + b.workType + ")";
            } else {
                detail = "装饰";
            }
            out.add(String.format("§e%s§f [%s] %s @(%d,%d,%d)",
                    b.blueprintName, b.type, detail, b.controlX, b.controlY, b.controlZ));
        }
        return out;
    }

    /**
     * 拆除控制箱时注销建筑（双向解绑）。
     *
     * <p>控制箱是建筑的身份锚点，玩家挖掉它后 {@link #getByControl} 已查不到，
     * 但 {@link #BY_ID} 里的建筑记录若不清，会留下三类幽灵状态：
     * ①住宅仍占着床位（{@link #getEmptyHome} 返回不存在的房子，新市民无法入住）；
     * ②每日收租把已拆住宅算进去（{@code SimNpcLifecycle} 遍历 all()）；
     * ③居民/工人仍记着已拆建筑的 id，界面显示"在某栋不存在的建筑工作"。</p>
     *
     * <p>为此在移除映射前，遍历该建筑的居民/工人，调用
     * {@link NpcData#evict()} / {@link NpcData#fire()} 把 NPC 侧归属一并清掉。
     * CityBox 拆除本身由 {@code BlockControlBox.breakBlock} 触发。</p>
     *
     * @return 被注销的建筑；该坐标无登记建筑时返回 null
     */
    public static SimBuilding removeByControl(int x, int y, int z) {
        String key = controlKey(x, y, z);
        UUID id = BY_CONTROL.remove(key);
        if (id == null) {
            return null;
        }
        SimBuilding b = BY_ID.remove(id);
        if (b == null) {
            return null;
        }
        // 双向解绑：NPC 侧清掉对这座已拆建筑的归属，避免出现"住在幽灵建筑"的市民
        for (UUID npcId : new ArrayList<>(b.residents)) {
            NpcData npc = com.trhsy.sim.data.SimWorldData.npcs().get(npcId);
            if (npc != null && id.equals(npc.getHomeBuildingId())) {
                npc.evict();
            }
        }
        for (UUID npcId : new ArrayList<>(b.workers)) {
            NpcData npc = com.trhsy.sim.data.SimWorldData.npcs().get(npcId);
            if (npc != null && id.equals(npc.getWorkBuildingId())) {
                npc.fire();
            }
        }
        b.residents.clear();
        b.workers.clear();
        SimMod.LOGGER.info("[Sim] 控制箱 ({},{},{}) 被拆除，已注销建筑「{}」并解绑居民/工人",
                x, y, z, b.blueprintName);
        return b;
    }

    /** 清空（切换世界 / 重新载入前调用）。 */
    public static void clear() {
        BY_ID.clear();
        BY_CONTROL.clear();
    }

    /** 把市民列表里的家/职位 id 重建到建筑实例上（载入存档后调用）。 */
    public static void reconcileWithNpcs(Map<UUID, NpcData> npcs) {
        // 先把所有建筑的居民/工人清干净，再根据 NPC 的归属重新挂接
        for (SimBuilding b : BY_ID.values()) {
            b.residents.clear();
            b.workers.clear();
        }
        for (NpcData npc : npcs.values()) {
            if (npc.isDead()) {
                continue;
            }
            if (npc.getHomeBuildingId() != null) {
                SimBuilding b = getById(npc.getHomeBuildingId());
                if (b != null && b.isResidential()) {
                    b.residents.add(npc.getId());
                } else {
                    npc.setHomeBuildingId(null);
                }
            }
            if (npc.getWorkBuildingId() != null) {
                SimBuilding b = getById(npc.getWorkBuildingId());
                if (b != null && b.isWork()) {
                    b.workers.add(npc.getId());
                } else {
                    npc.setWorkBuildingId(null);
                }
            }
        }
        SimMod.LOGGER.info("[Sim] 已按市民归属重建建筑占用关系");
    }
}
