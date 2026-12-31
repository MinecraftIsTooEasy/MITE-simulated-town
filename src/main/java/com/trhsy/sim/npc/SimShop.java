package com.trhsy.sim.npc;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.tileentity.WorkBoxHelper;
import net.minecraft.Entity;
import net.minecraft.IInventory;
import net.minecraft.Item;
import net.minecraft.ItemFood;
import net.minecraft.ItemStack;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 店铺与工厂的实际执行者：生产周期、店员售货与全城喂食。
 *
 * <h3>忠实性对照（原版 1.12.2）</h3>
 * <ul>
 *   <li>{@code npcCode/task/JobTaskShopkeep.java:27-58}：{@code worldTime%24000 < 11600} 时
 *       店员状态为「售卖 <product>」；到 11600 打烊，状态改为「关闭商店」，调一次
 *       {@code Job.feedFolks()} 并按结果广播原版文案，随后 {@code onTaskComplete()}。</li>
 *   <li>{@code npcCode/job/Job.java:401-466} {@code feedFolks()}：hunger 0~10 制，
 *       {@code hunger >= 10} 跳过；{@code totalNeed = 10 - ceil(hunger)}，
 *       {@code needFood = min(totalNeed, max(1, ceil(totalNeed/2)))}；
 *       从工作点半径 5 格箱子取 {@code ItemFood}，按 {@code healAmount/2} 恢复饥饿，
 *       蛋糕按 4 恢复；**全程不入账、不收费**。</li>
 *   <li>{@code npcCode/NpcData.java:107}：hunger 初始 10.0；
 *       {@code loader/SimmodeStart.java:333-339}：每天 {@code hunger--}；
 *       {@code npcCode/task/JobTask.java:37}：每开始一个任务 {@code hunger -= 0.02}。</li>
 *   <li>{@code npcCode/job/Job.java:35} 的 {@code pay} 字段在原版无任何引用（死字段）⇒
 *       本树不发放自创的「工厂周期工资」。</li>
 * </ul>
 *
 * <p>主树此前自创的「市民主动找店买食 / 0~100 饥饿制 / 每 2 分钟凭空掉 6 /
 * 傍晚统一按店发一次食 / 售价系数 / 营养值」已全部按上述原版口径修正。</p>
 */
public final class SimShop {

    /** 原版店铺打烊时刻：{@code worldTime % 24000 >= 11600}（JobTaskShopkeep:27）。 */
    public static final int SHOP_CLOSE_TIME = 11600;

    /** 每家店一天只售货一次，key=建筑 id，value=上次售货的游戏日。 */
    private static final Map<java.util.UUID, Integer> LAST_SELL_DAY = new java.util.HashMap<>();

    private SimShop() {
    }

    // ------------------------------------------------------------ 找店（休闲「在商店购物」用）

    /**
     * 找离该市民最近的商店建筑（原版 {@code container.sim.folk_data_Shopping} 休闲目标）。
     *
     * @return 目标店铺；没有可用商店返回 null
     */
    public static SimBuilding findNearestShop(NpcData npc) {
        Entity e = npc.getEntity();
        if (e == null) {
            return null;
        }
        SimBuilding best = null;
        double bestD2 = Double.MAX_VALUE;
        for (SimBuilding b : com.trhsy.sim.building.BuildingManager.all()) {
            SimShopRegistry.ShopDef def = SimShopRegistry.find(b.blueprintName);
            if (def == null || def.kind != SimShopRegistry.Kind.SHOP) {
                continue;
            }
            double dx = b.centerX() - e.posX;
            double dz = b.centerZ() - e.posZ;
            double d2 = dx * dx + dz * dz;
            if (d2 < bestD2) {
                bestD2 = d2;
                best = b;
            }
        }
        return best;
    }

    // ------------------------------------------------------------ 店员营业 / 打烊售货

    /**
     * 忠实原版 {@code JobTaskShopkeep.onUpdate:27-58}。
     *
     * <p>营业期间在岗店员状态为「售卖 <product>」；{@code worldTime%24000 >= 11600} 时
     * 状态改为「关闭商店」，每个在岗店员调一次 {@link #feedFolks}（原版每个店员各自持有
     * 一个 Shopkeep 任务），按店汇总结果广播原版文案。每店每游戏日只跑一次。</p>
     *
     * @return 本次全城喂食份数
     */
    public static int tickShopClosing(World world) {
        if (world == null || world.isRemote) {
            return 0;
        }
        int time = world.getWorldInfo().getWorldTimeOfDay(world.getDimensionId());
        boolean closing = time >= SHOP_CLOSE_TIME;
        int today = world.getDayOfWorld();
        int soldTotal = 0;

        // 清理已拆除商店的售货缓存，避免静态表随反复拆建缓慢膨胀。
        java.util.Set<java.util.UUID> liveIds = new java.util.HashSet<>();
        for (SimBuilding b : com.trhsy.sim.building.BuildingManager.all()) {
            liveIds.add(b.id);
        }
        LAST_SELL_DAY.keySet().removeIf(id -> !liveIds.contains(id));

        for (SimBuilding b : com.trhsy.sim.building.BuildingManager.all()) {
            SimShopRegistry.ShopDef def = SimShopRegistry.find(b.blueprintName);
            if (def == null || def.kind != SimShopRegistry.Kind.SHOP || def.outputs.isEmpty()) {
                continue;
            }
            List<NpcData> onDuty = workersOnDuty(b);
            if (onDuty.isEmpty()) {
                continue; // 原版由 Job.onArrive / atWork 驱动，没店员在岗就不营业
            }
            if (!closing) {
                // 营业文案由 SimJobRunner 的 Shopkeep 阶段维护，避免与采集/烘烤阶段互相覆盖
                continue;
            }
            Integer last = LAST_SELL_DAY.get(b.id);
            if (last != null && last == today) {
                continue; // 今天已打烊处理过（原版 Shopkeep 关门即 onTaskComplete）
            }
            LAST_SELL_DAY.put(b.id, today);
            int sold = 0;
            for (NpcData clerk : onDuty) {
                clerk.setJobStatus(SimNpcText.SHOP_CLOSING);
                sold += feedFolks(world, b, def);
            }
            if (sold > 0) {
                soldTotal += sold;
            }
            // 原版 JobTaskShopkeep:47-55 的广播文案（逐字对齐 zh_cn.lang）
            NpcData clerk = onDuty.get(0);
            String who = clerk.getFullName() + "(" + def.jobName + ") ";
            String msg = "§a[模拟城市] §f" + who
                    + (sold > 0
                    ? SimNpcText.SHOP_HAS_SOLD + sold + SimNpcText.SHOP_SOLD_TO_FOLKS
                    : SimNpcText.SHOP_NO_PRODUCE);
            if (world.playerEntities != null) {
                for (Object o : world.playerEntities) {
                    if (o instanceof net.minecraft.EntityPlayer) {
                        ((net.minecraft.EntityPlayer) o).addChatMessage(msg);
                    }
                }
            }
            SimMod.LOGGER.info("[Sim] {} 打烊售货 {} 份（在岗 {} 人）",
                    b.blueprintName, sold, onDuty.size());
        }
        return soldTotal;
    }

    /**
     * 忠实原版 {@code Job.feedFolks:401-466}。
     *
     * <p>从 {@code workPlace} 半径 5 格箱内取 {@code ItemFood}，按食物恢复值的一半补给
     * 饥饿市民；蛋糕按 4 恢复。全程不查余额、不入账。</p>
     */
    private static int feedFolks(World w, SimBuilding shop, SimShopRegistry.ShopDef def) {
        // ⚠ 必须用服务端 tick 传入的 world：SimBuilding.world() 取客户端 Minecraft.theWorld，
        // 专用服务端为 null（与 C2SRotateFacing 同一个坑）。
        if (w == null || w.isRemote) {
            return 0;
        }
        List<IInventory> chests = WorkBoxHelper.findClosestInventories(w,
                (int) Math.floor(shop.centerX()), (int) Math.floor(shop.centerY()),
                (int) Math.floor(shop.centerZ()), 5);
        if (chests.isEmpty()) {
            return 0;
        }
        int fed = 0;
        for (NpcData npc : com.trhsy.sim.data.SimWorldData.npcs().values()) {
            if (npc.isDead() || npc.getHunger() >= 10.0D) {
                continue; // 原版 Job.java:408 hunger>=10.0 直接跳过
            }
            int totalNeed = 10 - (int) Math.ceil(npc.getHunger());
            int needFood = Math.min(totalNeed, Math.max(1, (int) Math.ceil(totalNeed / 2.0D)));
            if (needFood <= 0) {
                continue;
            }
            for (IInventory inv : chests) {
                for (int i = 0; i < inv.getSizeInventory() && needFood > 0; i++) {
                    ItemStack is = inv.getStackInSlot(i);
                    if (is == null) {
                        continue;
                    }
                    Item item = is.getItem();
                    if (item instanceof ItemFood) {
                        // MITE Item.getSatiation(null) 取基础饱食值，对应原版 ItemFood.getHealAmount
                        int healAmount = item.getSatiation(null);
                        if (healAmount <= 0) {
                            continue;
                        }
                        int halfHeal = healAmount / 2;
                        if (halfHeal <= 0) {
                            continue;
                        }
                        int maxCanFeed = Math.min(is.getMaxStackSize(), needFood / halfHeal);
                        if (maxCanFeed <= 0) {
                            continue;
                        }
                        npc.setHunger(Math.min(10.0D, npc.getHunger() + halfHeal * maxCanFeed));
                        inv.decrStackSize(i, maxCanFeed);
                        fed++;
                        needFood = 10 - (int) Math.ceil(npc.getHunger());
                    } else {
                        String itemName = item.getUnlocalizedName(is);
                        if (itemName != null && (itemName.contains("cake") || itemName.contains("block.cake"))) {
                            int cakeHeal = 4;
                            int maxCanFeed = Math.min(is.stackSize, needFood / cakeHeal);
                            if (maxCanFeed <= 0) {
                                maxCanFeed = 1;
                            }
                            float actualAdd = Math.min(cakeHeal * maxCanFeed, needFood);
                            npc.setHunger(Math.min(10.0D, npc.getHunger() + actualAdd));
                            inv.decrStackSize(i, maxCanFeed);
                            fed++;
                            needFood = 10 - (int) Math.ceil(npc.getHunger());
                        }
                    }
                }
                if (needFood <= 0) {
                    break;
                }
            }
        }
        return fed;
    }

    /** 切档 / 重启时清掉售货日缓存。 */
    public static void reset() {
        LAST_SELL_DAY.clear();
    }

    // ------------------------------------------------------------ 工厂生产

    /**
     * 工厂/商店的一个生产周期：原料齐备 → 消耗 → 把产物放进店里容器。
     *
     * <p>对应原版各 {@code Job} 的阶段机（如 {@code JobTaskCheesemaker} 用 1 桶奶出 9 块奶酪）。
     * 原料不足就什么都不做，等玩家把箱子补上——这也是原版的实际行为（原版由玩家供料）。
     * 不在此处发工资：原版 {@code Job.pay} 全工程无引用。</p>
     *
     * @return 是否完成了一个周期
     */
    public static boolean runProductionCycle(World w, SimBuilding shop) {
        if (shop == null) {
            return false;
        }
        SimShopRegistry.ShopDef def = SimShopRegistry.find(shop.blueprintName);
        if (def == null) {
            return false;
        }
        // 原版 JobBaker 是"前店后厂"——有原料配方的 SHOP 也跑生产周期
        boolean produces = def.kind == SimShopRegistry.Kind.FACTORY
                || (def.kind == SimShopRegistry.Kind.SHOP && !def.inputs.isEmpty());
        if (!produces) {
            return false;
        }
        List<NpcData> onDuty = workersOnDuty(shop);
        if (onDuty.isEmpty()) {
            return false; // 原版 Job.onUpdate → JobTask 队列实际驱动生产，没有雇员就没有产出
        }
        if (w == null || w.isRemote) {
            return false;
        }
        List<IInventory> chests = WorkBoxHelper.findClosestInventories(w,
                (int) Math.floor(shop.centerX()), (int) Math.floor(shop.centerY()),
                (int) Math.floor(shop.centerZ()), 5);
        if (chests.isEmpty()) {
            return false;
        }
        if (!hasAll(chests, def.inputs)) {
            return false;
        }
        // 熟练度加成周期产出（与工作箱同规则：0 熟练 ×1，满熟练 ×2）
        float bestSkill = 0.0F;
        for (NpcData worker : onDuty) {
            bestSkill = Math.max(bestSkill, worker.getSkillBuilding());
        }
        float multiplier = WorkBoxHelper.outputMultiplier(bestSkill);
        int extraTotal = 0;
        for (Map.Entry<Item, Integer> out : def.outputs.entrySet()) {
            extraTotal += (int) Math.floor((multiplier - 1.0F) * out.getValue());
        }
        if (!hasRoomFor(chests, def.outputs, extraTotal)) {
            return false;
        }
        consume(chests, def.inputs);
        int placed = 0;
        for (Map.Entry<Item, Integer> out : def.outputs.entrySet()) {
            int amount = out.getValue()
                    + (int) Math.floor((multiplier - 1.0F) * out.getValue());
            placed += insert(chests, out.getKey(), amount);
        }
        if (placed <= 0) {
            return false;
        }
        for (NpcData worker : onDuty) {
            WorkBoxHelper.growSkill(worker, 0, WorkBoxHelper.SKILL_GAIN);
        }
        SimMod.LOGGER.info("[Sim] {} 完成一个生产周期（在岗 {} 人，熟练 ×{}），产出 {} 件 {}",
                shop.blueprintName, onDuty.size(), String.format("%.2f", multiplier), placed, def.jobName);
        return true;
    }

    /**
     * 建筑里<b>真正在岗</b>的工人：已登记在 {@code shop.workers}、存活、状态为
     * {@link NpcState#WORKING}、实体已加载且位于建筑范围内。
     *
     * <p>对应原版 {@code Job.onArrive()} 把 {@code atWork=true} 后才允许跑 JobTask 的语义。</p>
     */
    public static List<NpcData> workersOnDuty(SimBuilding shop) {
        List<NpcData> out = new ArrayList<>();
        if (shop == null || shop.workers == null || shop.workers.isEmpty()) {
            return out;
        }
        for (java.util.UUID id : shop.workers) {
            NpcData npc = com.trhsy.sim.data.SimWorldData.npcs().get(id);
            if (npc == null || npc.isDead() || npc.getEntity() == null) {
                continue;
            }
            if (npc.getState() != NpcState.WORKING) {
                continue;
            }
            Entity e = npc.getEntity();
            if (!shop.contains(e.posX, e.posZ)) {
                continue;
            }
            out.add(npc);
        }
        return out;
    }

    private static boolean hasAll(List<IInventory> chests, Map<Item, Integer> need) {
        for (Map.Entry<Item, Integer> e : need.entrySet()) {
            if (count(chests, e.getKey()) < e.getValue()) {
                return false;
            }
        }
        return true;
    }

    private static int count(List<IInventory> chests, Item item) {
        int n = 0;
        for (IInventory inv : chests) {
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                ItemStack is = inv.getStackInSlot(i);
                if (is != null && is.getItem() == item) {
                    n += is.stackSize;
                }
            }
        }
        return n;
    }

    private static void consume(List<IInventory> chests, Map<Item, Integer> need) {
        for (Map.Entry<Item, Integer> e : need.entrySet()) {
            int left = e.getValue();
            for (IInventory inv : chests) {
                for (int i = 0; i < inv.getSizeInventory() && left > 0; i++) {
                    ItemStack is = inv.getStackInSlot(i);
                    if (is != null && is.getItem() == e.getKey() && is.stackSize > 0) {
                        int take = Math.min(left, is.stackSize);
                        left -= take;
                        if (is.stackSize - take <= 0) {
                            inv.setInventorySlotContents(i, null);
                        } else {
                            is.stackSize -= take;
                        }
                    }
                }
            }
        }
    }

    private static boolean hasRoomFor(List<IInventory> chests, Map<Item, Integer> outs, int extra) {
        int need = extra;
        for (int v : outs.values()) {
            need += v;
        }
        int free = 0;
        for (IInventory inv : chests) {
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                if (inv.getStackInSlot(i) == null) {
                    free++;
                }
            }
            if (free >= need) {
                return true;
            }
        }
        return free >= need;
    }

    private static int insert(List<IInventory> chests, Item item, int count) {
        int left = count;
        for (IInventory inv : chests) {
            for (int i = 0; i < inv.getSizeInventory() && left > 0; i++) {
                ItemStack is = inv.getStackInSlot(i);
                if (is != null && is.getItem() == item && is.stackSize < is.getMaxStackSize()) {
                    int put = Math.min(left, is.getMaxStackSize() - is.stackSize);
                    is.stackSize += put;
                    left -= put;
                }
            }
        }
        for (IInventory inv : chests) {
            for (int i = 0; i < inv.getSizeInventory() && left > 0; i++) {
                if (inv.getStackInSlot(i) == null) {
                    inv.setInventorySlotContents(i, new ItemStack(item, left));
                    left = 0;
                }
            }
        }
        return count - left;
    }

    /** 店铺运行状态摘要（{@code /sim} 与日志用）。 */
    public static List<String> describeAll() {
        List<String> out = new ArrayList<>();
        int shop = 0;
        int factory = 0;
        for (SimBuilding b : com.trhsy.sim.building.BuildingManager.all()) {
            SimShopRegistry.ShopDef def = SimShopRegistry.find(b.blueprintName);
            if (def == null) {
                continue;
            }
            boolean makesGoods = def.kind == SimShopRegistry.Kind.FACTORY
                    || !def.inputs.isEmpty();
            if (makesGoods) {
                factory++;
                int onDuty = workersOnDuty(b).size();
                String kindLabel = def.kind == SimShopRegistry.Kind.FACTORY ? "工厂" : "前店后厂";
                out.add(b.blueprintName + " → " + def.jobName
                        + "（" + kindLabel + "，在岗 " + onDuty + "/" + b.maxWorkers + "）"
                        + (onDuty == 0 ? " §c缺工人，不生产" : ""));
            } else {
                shop++;
                int onDuty = workersOnDuty(b).size();
                out.add(b.blueprintName + " → " + def.jobName
                        + "（商店，在岗 " + onDuty + "/" + b.maxWorkers + "）"
                        + (onDuty == 0 ? " §c缺店员，不营业" : ""));
            }
        }
        out.add("合计：商店 " + shop + " 座、工厂/前店后厂 " + factory + " 座");
        return out;
    }
}
