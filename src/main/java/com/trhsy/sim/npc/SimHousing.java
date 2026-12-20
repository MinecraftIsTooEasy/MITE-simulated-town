package com.trhsy.sim.npc;

import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.data.SimWorldData;
import net.minecraft.EntityPlayer;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.List;

/**
 * 市民入住调度（2026-11-07 修复「市民始终无家可归」）。
 *
 * <h3>问题现象</h3>
 * <p>玩家反映：住宅造好后市民<b>始终不入住</b>，于是 {@link SimPopulationGrowth} 的
 * 「所有成年市民都有住宅才生成新人」永远不满足，人口停滞。</p>
 *
 * <h3>根因（两条，都要修）</h3>
 * <ol>
 *   <li><b>入住节拍太稀疏且只在 {@code NpcData.onMinute()} 里</b>：每 1200 tick（现实 60 秒）才扫一次，
 *       且要求 {@code entity != null}（区块没加载/实体丢失时该市民这一分钟就跳过）。住宅刚造好时
 *       玩家看不到任何动静，很容易判定为"不入住"。</li>
 *   <li><b>容量字段可能是 0</b>：早期版本/旧存档里的住宅 {@code maxResidents} 为 0，
 *       {@link SimBuilding#hasFreeResidentSlot()} 永远 false ⇒ {@code getEmptyHome()} 永远返回 null。
 *       这类建筑必须就地修正（见 {@link BuildingManager#register}）。</li>
 * </ol>
 *
 * <h3>修复策略</h3>
 * <ul>
 *   <li><b>落成立即分配</b>：住宅建造完成时直接扫一遍无家可归的成年市民，当场安排入住并给玩家提示；</li>
 *   <li><b>周期兜底</b>：服务端每 5 秒兜底扫一次（很轻：只遍历市民表，不碰实体），
 *       覆盖"读档后住宅早已存在、但有市民后来才成年/才被生成"的情况；</li>
 *   <li>入住仍然尊重容量，不会把一栋 2 床住宅塞进 10 个人。</li>
 * </ul>
 *
 * <p>与原版的关系：原版 {@code SimmodeStart} 也是在 NPC 的分钟节拍里做
 * {@code getEmptyHome()}；本类只是把"住宅落成"这一时机补上并加了一个更密的兜底，
 * 判定条件（成年 / 无家 / 有床）与原版一致。</p>
 */
public final class SimHousing {

    /** 兜底扫描间隔（tick）：5 秒。只遍历数据层，开销可忽略。 */
    private static final int SWEEP_INTERVAL_TICKS = 100;

    private static int sweepCounter = 0;

    private SimHousing() {
    }

    /** 服务端每 tick 调用（{@code SimSaveScheduler} 转发），每 5 秒兜底分配一次。 */
    public static void onServerTick(World world) {
        if (world == null || world.isRemote || !SimData.running) {
            return;
        }
        if (++sweepCounter < SWEEP_INTERVAL_TICKS) {
            return;
        }
        sweepCounter = 0;
        try {
            fillVacancies(world, null);
        } catch (Throwable t) {
            SimMod.LOGGER.warn("[Sim] 住宅兜底分配异常（不影响游戏）", t);
        }
    }

    /** 切档 / 重进世界时重置节拍。 */
    public static void reset() {
        sweepCounter = 0;
    }

    /**
     * 把无家可归的成年市民安排进有空位的住宅。
     *
     * @param world     服务端世界
     * @param ownerName 需要收到聊天提示的玩家名（null = 只写日志，用于周期性兜底，避免刷屏）
     * @return 本次实际入住人数
     */
    public static int fillVacancies(World world, String ownerName) {
        if (world == null || world.isRemote) {
            return 0;
        }
        List<NpcData> homeless = new ArrayList<>();
        for (NpcData npc : SimWorldData.npcs().values()) {
            if (npc.isDead()) {
                continue;
            }
            // 2026-12-18 补缺口 B：入住不要求实体已加载。
            // 旧逻辑（NpcData.onMinute 前置 entity!=null）会让"区块未加载/刚读档"的市民
            // 在这一分钟被跳过，住宅空着 → SimPopulationGrowth 见"成年无家"→ 永不生新人。
            // 这里只看数据层：存活 + 成年 + 无家即可分配，实体加载后自然在住宅旁活动。
            if (npc.getHomeBuildingId() == null && npc.getAge() >= SimPopulationGrowth.ADULT_AGE) {
                homeless.add(npc);
            }
        }
        if (homeless.isEmpty()) {
            return 0;
        }
        List<String> moved = new ArrayList<>();
        for (NpcData npc : homeless) {
            SimBuilding home = BuildingManager.getEmptyHome();
            if (home == null) {
                break; // 没有空位了
            }
            npc.assignHome(home);
            if (home.id.equals(npc.getHomeBuildingId())) {
                moved.add(npc.getFullName() + "§7→§f" + home.blueprintName);
                SimMod.LOGGER.info("[Sim] {} 入住 {}（{}/{}）", npc.getFullName(), home.blueprintName,
                        home.residents.size(), home.maxResidents);
            }
        }
        if (moved.isEmpty()) {
            return 0;
        }
        SimWorldData.markDirty();
        if (ownerName != null && !ownerName.isEmpty()) {
            EntityPlayer p = world.getPlayerEntityByName(ownerName);
            if (p != null) {
                StringBuilder sb = new StringBuilder("§a[模拟城市] §f");
                sb.append(moved.size()).append(" 名市民已入住：§e");
                int shown = 0;
                for (String s : moved) {
                    if (shown >= 4) {
                        sb.append("§f 等");
                        break;
                    }
                    if (shown > 0) {
                        sb.append("§f、§e");
                    }
                    sb.append(s);
                    shown++;
                }
                p.addChatMessage(sb.toString());
            }
        }
        return moved.size();
    }

    /**
     * 住宅是否有能力再住人（供界面/命令诊断用）。
     *
     * <p>把"为什么没人入住"一次性说清楚，省去玩家反复猜：
     * 没有住宅 / 全部住满 / 住宅被判定成装饰 三种情况文本不同。</p>
     */
    public static String diagnose() {
        int residential = 0;
        int slots = 0;
        int used = 0;
        for (SimBuilding b : BuildingManager.all()) {
            if (!b.isResidential()) {
                continue;
            }
            residential++;
            slots += Math.max(0, b.maxResidents);
            used += b.residents.size();
        }
        int homeless = 0;
        for (NpcData npc : SimWorldData.npcs().values()) {
            if (!npc.isDead() && npc.getHomeBuildingId() == null
                    && npc.getAge() >= SimPopulationGrowth.ADULT_AGE) {
                homeless++;
            }
        }
        if (residential == 0) {
            return "§c没有任何住宅建筑§7（住宅=residential 分类蓝图，控制箱右键可查看类型）";
        }
        StringBuilder extra = new StringBuilder();
        if (homeless > 0) {
            // 补缺口 B 诊断：把"卡住人口增长"的具体市民列出来，避免再靠猜。
            // SimPopulationGrowth 只认"存活 + 有实体 + 成年 + 无家"为阻塞，逐条说明谁差哪个条件。
            extra.append(" §7| §c阻塞人口增长§7：");
            int shown = 0;
            for (NpcData npc : SimWorldData.npcs().values()) {
                if (npc.isDead() || npc.getHomeBuildingId() != null
                        || npc.getAge() < SimPopulationGrowth.ADULT_AGE) {
                    continue;
                }
                extra.append("§e").append(npc.getFullName())
                        .append("§7(").append(npc.getAge()).append("岁")
                        .append(npc.getEntity() == null ? "§c无实体" : "§a有实体").append("§7)");
                if (++shown >= 3) {
                    extra.append("§7…");
                    break;
                }
            }
        }
        if (slots <= used) {
            return String.format("§e住宅已住满§7：%d 栋，床位 %d，已住 %d，待入住 %d 人%s",
                    residential, slots, used, homeless, extra);
        }
        return String.format("§a有空位§7：%d 栋，床位 %d，已住 %d，空 %d，待入住 %d 人%s",
                residential, slots, used, slots - used, homeless, extra);
    }
}
