package com.trhsy.sim.tileentity;

import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.SimData;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.entity.EntityNpc;
import com.trhsy.sim.npc.NpcData;
import net.minecraft.EntityItem;
import net.minecraft.IInventory;
import net.minecraft.ItemStack;
import net.minecraft.TileEntity;
import net.minecraft.TileEntityFurnace;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * 工作箱（养殖 / 采矿 / 路径箱）的公共逻辑。
 *
 * <p><b>派遣由玩家在界面里手动选择</b>（见 {@code C2SAssignWorkBox} / {@code GuiWorkBox} /
 * {@code GuiPathBox}），本类不再自动挑人。本类负责：</p>
 * <ol>
 *   <li>{@link #candidateEntries} / {@link #workerEntry}：给界面准备"可派遣市民"名单与"当前派遣"，
 *       名单按<b>相关熟练度降序</b>排列，方便玩家挑最熟练的；</li>
 *   <li>{@link #isWorkerNear}：判定被派遣市民的实体是否已到达箱子旁；</li>
 *   <li>{@link #growSkill} / {@link #outputMultiplier} / {@link #wageMultiplier}：干活时增长熟练度，
 *       并据熟练度放大产出与工资；</li>
 *   <li>{@link #payWage}：按工作周期从城市金库给市民发工资。</li>
 * </ol>
 */
public final class WorkBoxHelper {

    /** 市民"已到达工作箱"的水平判定半径（方块）。 */
    public static final double ARRIVE_H = 2.0D;
    /** 市民"已到达工作箱"的垂直容差（方块）。 */
    public static final double ARRIVE_V = 3.0D;

    /** 每个工作周期增长的熟练度。 */
    public static final float SKILL_GAIN = 0.5F;
    /** 路径箱快递员每完成一轮取送货发放的基础工资（金币）（常量定义于本类，自原 {@code TileEntityPath} 迁来）。 */
    public static final float PATH_WAGE = 4.0F;
    /** 熟练度对产出的加成上限比例（满熟练产出翻倍）。 */
    public static final float OUTPUT_BONUS = 1.0F;
    /** 熟练度对工资的加成上限比例（满熟练工资 +50%）。 */
    public static final float WAGE_BONUS = 0.5F;
    /** 候选名单最多下发给客户端的数量（避免极端情况下列表过长）。 */
    private static final int CANDIDATE_CAP = 256;

    private WorkBoxHelper() {
    }

    /**
     * 收集可派遣市民名单（用于界面展示，由玩家手动点选）。
     *
     * <p>过滤掉：已死亡、已被控制箱建造物雇佣（{@code workBuildingId!=null}）、已被任一工作箱派遣的市民。
     * 结果按相关熟练度<b>降序</b>排列，使最熟练的排在前面，方便玩家挑选。</p>
     *
     * @param workBoxType 0=养殖箱 / 1=采矿箱 / 2=路径箱
     * @return "uuid|姓名|熟练度" 字符串列表
     */
    public static List<String> candidateEntries(int workBoxType) {
        List<Cand> list = new ArrayList<>();
        for (NpcData npc : SimWorldData.npcs().values()) {
            if (npc.isDead() || npc.isEmployed() || npc.isAssignedToWorkBox()) {
                continue;
            }
            list.add(new Cand(npc.getId(), npc.getFullName(),
                    npc.getSkillForWork(workBoxType)));
        }
        list.sort(Comparator.comparingDouble((Cand c) -> c.skill).reversed());
        int n = Math.min(list.size(), CANDIDATE_CAP);
        List<String> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            Cand c = list.get(i);
            out.add(c.uuid + "|" + c.name + "|" + c.skill);
        }
        return out;
    }

    /**
     * 构造"当前派遣"条目（"uuid|姓名|熟练度"），无派遣返回 {@code null}。
     */
    public static String workerEntry(UUID workerId, int workBoxType) {
        if (workerId == null) {
            return null;
        }
        NpcData npc = SimWorldData.npcs().get(workerId);
        if (npc == null || npc.isDead()) {
            return null;
        }
        return npc.getId() + "|" + npc.getFullName() + "|" + npc.getSkillForWork(workBoxType);
    }

    /** 被派遣市民的实体是否已到达工作箱旁（用于触发周期产出）。 */
    public static boolean isWorkerNear(NpcData npc, int x, int y, int z) {
        EntityNpc e = npc.getEntity();
        if (e == null || e.isDead) {
            return false;
        }
        double dx = e.posX - (x + 0.5D);
        double dz = e.posZ - (z + 0.5D);
        return Math.hypot(dx, dz) <= ARRIVE_H && Math.abs(e.posY - y) <= ARRIVE_V;
    }

    /**
     * 结算一次工资：从城市金库扣款，记到市民头上。
     *
     * <p>余额不足时工资照发（记为负余额由后续产出补回），避免市民因城市破产而停工——
     * 这与原版"先发工资、余额可为负"的行为一致。</p>
     *
     * @param npc   被派遣的市民
     * @param wage  本次工资（金币）
     */
    public static void payWage(NpcData npc, float wage) {
        if (wage <= 0.0F) {
            return;
        }
        // 原版 ModSimLoader.addMoney.java:81-85：创造模式（gamemode==1）金钱完全不增减。
        // 工资走 SimEconomy.add（命令也用它，不能在 add 里一律拦截），故在此按模式门控。
        if (SimData.gameMode == SimData.MODE_CREATIVE) {
            return;
        }
        SimEconomy.add(-wage, "工资支出 " + npc.getFullName());
        npc.addMoney(wage);
    }

    // ------------------------------------------------------------ 快递搬运（T10 完整派送，忠实原版 JobTaskCourier）

    /**
     * 取路径箱的路线点列表（{@code "名称|x|y|z"}）。坐标处不是路径箱（或未加载）返回 {@code null}。
     */
    public static List<String> pathBoxPoints(World w, int x, int y, int z) {
        if (w == null || w.isRemote) {
            return null;
        }
        TileEntity te = w.getBlockTileEntity(x, y, z);
        if (te instanceof TileEntityPath) {
            return ((TileEntityPath) te).getPoints();
        }
        return null;
    }

    /**
     * 解析路线点条目 {@code "名称|x|y|z"} 为 {@code double[3]}（x,y,z）。格式错误返回原点。
     */
    public static double[] parsePoint(String entry) {
        if (entry != null) {
            String[] parts = entry.split("\\|");
            if (parts.length >= 4) {
                try {
                    return new double[]{
                            Double.parseDouble(parts[1]),
                            Double.parseDouble(parts[2]),
                            Double.parseDouble(parts[3])
                    };
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return new double[]{0.0D, 0.0D, 0.0D};
    }

    /**
     * 在 (cx,cy,cz) 半径 {@code radius} 格内找全部容器（{@link IInventory}），排除熔炉
     * （忠实原版 {@code Job.inventoriesFindClosest} 的排除逻辑——不能让快递员把熔炉里的
     * 燃料/产物搬走）。每个方块只扫一次，天然去重。
     */
    public static List<IInventory> findClosestInventories(World w, int cx, int cy, int cz, int radius) {
        List<IInventory> out = new ArrayList<>();
        if (w == null || w.isRemote) {
            return out;
        }
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    TileEntity te = w.getBlockTileEntity(cx + dx, cy + dy, cz + dz);
                    // 忠实原版：半径搜索只收 getSizeInventory()>9 的容器（排除微型库存方块）
                    if (te instanceof IInventory && !(te instanceof TileEntityFurnace)
                            && ((IInventory) te).getSizeInventory() > 9) {
                        out.add((IInventory) te);
                    }
                }
            }
        }
        return out;
    }

    /**
     * 搬空箱子进市民背包（忠实原版 {@code Job.inventoriesTransferToFolks}）：
     * 每个非空槽位的物品整堆转移，槽位清空并标记容器变更。
     */
    public static void transferFromChests(List<ItemStack> carried, List<IInventory> chests) {
        if (carried == null || chests == null) {
            return;
        }
        for (IInventory chest : chests) {
            for (int i = 0; i < chest.getSizeInventory(); i++) {
                ItemStack is = chest.getStackInSlot(i);
                if (is != null) {
                    carried.add(is);
                    chest.setInventorySlotContents(i, null);
                    chest.onInventoryChanged();
                }
            }
        }
    }

    /**
     * 把市民背包物品放进 (x,y,z)（路径箱）附近的容器；放不下的以掉落物形式丢在路径箱顶。
     *
     * <p>忠实原版 {@code Job.placeInJobChest} 的"优先进箱子"语义；原版找不到箱子会把物品
     * 卡在市民背包里（stuckItem），这里改为掉落到箱顶——避免玩家忘放收件箱时物品卡死
     * 且看不见（平台适配，不改变"物品汇集到路径箱"的机制本体）。</p>
     */
    public static void dropIntoChestsOrWorld(List<ItemStack> carried, World w, int x, int y, int z) {
        if (carried == null || carried.isEmpty() || w == null || w.isRemote) {
            return;
        }
        List<IInventory> dests = findClosestInventories(w, x, y, z, 5);
        Iterator<ItemStack> it = carried.iterator();
        while (it.hasNext()) {
            ItemStack s = it.next();
            if (s == null || s.stackSize <= 0) {
                it.remove();
                continue;
            }
            boolean placed = false;
            for (IInventory chest : dests) {
                if (placeStackInChest(chest, s)) {
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                w.spawnEntityInWorld(new EntityItem(w, x + 0.5D, y + 1.2D, z + 0.5D, s));
            }
            it.remove();
        }
    }

    /**
     * 把一整堆物品放进容器：先同类堆叠（尊重最大堆叠数与子类型 damage），再放空位。
     * 放完返回 {@code true}。1.6.4 无 {@code isItemEqual}，等价判定用
     * {@code getItem()} + {@code getHasSubtypes()}/{@code getItemDamage()} 拼装。
     */
    private static boolean placeStackInChest(IInventory chest, ItemStack s) {
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < chest.getSizeInventory() && s.stackSize > 0; i++) {
                ItemStack is = chest.getStackInSlot(i);
                if (pass == 0) {
                    // 先堆同类
                    if (is != null && is.stackSize < is.getMaxStackSize()
                            && is.getItem() == s.getItem()
                            && (!is.getHasSubtypes() || is.getItemDamage() == s.getItemDamage())) {
                        int move = Math.min(s.stackSize, is.getMaxStackSize() - is.stackSize);
                        is.stackSize += move;
                        s.stackSize -= move;
                        chest.setInventorySlotContents(i, is);
                        chest.onInventoryChanged();
                    }
                } else {
                    // 再放空位
                    if (is == null) {
                        chest.setInventorySlotContents(i, s.copy());
                        s.stackSize = 0;
                        chest.onInventoryChanged();
                    }
                }
            }
        }
        return s.stackSize <= 0;
    }

    /**
     * 增长市民对应工作类型的熟练度（封顶由 {@link NpcData#SKILL_MAX} 约束）。
     *
     * @param npc         被派遣的市民
     * @param workBoxType 0=养殖箱 / 1=采矿箱 / 2=路径箱
     * @param amount      本次增长量
     */
    public static void growSkill(NpcData npc, int workBoxType, float amount) {
        if (npc != null) {
            npc.growSkillForWork(workBoxType, amount);
        }
    }

    /**
     * 熟练度对产出的加成倍率：0 熟练 → 1.0，满熟练 → {@code 1.0 + OUTPUT_BONUS}。
     * 用于放大每次工作周期的实际产出（如收割株数、挖矿个数）。
     */
    public static float outputMultiplier(float skill) {
        float t = Math.min(skill, NpcData.SKILL_MAX) / NpcData.SKILL_MAX;
        return 1.0F + t * OUTPUT_BONUS;
    }

    /**
     * 熟练度对工资的加成倍率：0 熟练 → 1.0，满熟练 → {@code 1.0 + WAGE_BONUS}。
     * 经验越丰富，单位周期工资越高，使"熟练度机制"有正向激励。
     */
    public static float wageMultiplier(float skill) {
        float t = Math.min(skill, NpcData.SKILL_MAX) / NpcData.SKILL_MAX;
        return 1.0F + t * WAGE_BONUS;
    }

    /** 候选条目临时结构。 */
    private static final class Cand {
        final UUID uuid;
        final String name;
        final float skill;

        Cand(UUID uuid, String name, float skill) {
            this.uuid = uuid;
            this.name = name;
            this.skill = skill;
        }
    }
}
