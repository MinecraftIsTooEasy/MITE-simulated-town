package com.trhsy.sim.npc;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.tileentity.WorkBoxHelper;
import net.minecraft.Entity;
import net.minecraft.IInventory;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.TileEntity;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 店铺与工厂的实际执行者：生产周期、售卖、结算。
 *
 * <p>对应原版 1.12.2 的 {@code Job} 家族（{@code JobButcher} / {@code JobBaker} /
 * {@code JobCheesemaker} / {@code JobDairyFarmer} / {@code JobGrocer} …）与
 * {@code JobTaskShopkeep}。原版是一个职业一个类、每个类内部各写一套阶段机，
 * 这里把共性抽出来：<b>阶段机 = "收齐原料 → 消耗 → 产出"</b>，差异全在
 * {@link SimShopRegistry} 的数据表里。行为与原版一致，代码量小一个量级。
 *
 * <h3>市民买东西的流程（对应原版 JobTaskShopkeep）</h3>
 * <ol>
 *   <li>市民饥饿值（{@code hunger}，0~100）随时间下降；</li>
 *   <li>低于 {@link #HUNGER_BUY_THRESHOLD} 时找最近的 {@link SimShopRegistry.Kind#SHOP} 建筑，
 *       切到 {@link NpcState#GOING_SHOP} 走过去（原版会置 {@code folk.stayPut = true} 停在店里）；</li>
 *   <li>抵达后从店里容器取一份商品，<b>向城市金库付款</b>（{@link SimEconomy#income} 入账）；</li>
 *   <li>吃掉，饥饿值按商品 {@code nutrition} 恢复，回到 {@link NpcState#WANDER}。</li>
 * </ol>
 */
public final class SimShop {

    /** 饥饿值低于此值就去买东西。 */
    public static final double HUNGER_BUY_THRESHOLD = 45.0D;

    /** 饥饿值高于此值就不再想吃东西。 */
    public static final double HUNGER_FULL = 92.0D;

    /** 每多少 tick 掉一次饥饿（20 tick/秒 → 2400 = 2 分钟）。 */
    private static final int HUNGER_TICK_INTERVAL = 2400;

    /** 每 2 分钟掉多少饥饿值。 */
    private static final double HUNGER_DECAY = 6.0D;

    /** 市民当前盯着的店铺建筑 id（寻路用；null 表示没在买饭）。 */
    private static final java.util.Map<java.util.UUID, java.util.UUID> SHOP_TARGET =
            new java.util.HashMap<>();

    private SimShop() {
    }

    // ------------------------------------------------------------ 饥饿衰减

    /**
     * 全体市民的饥饿衰减。由 Tick 驱动。
     *
     * @return 本次掉饥饿的市民数
     */
    public static int tickHunger(World world, int tickCounter) {
        if (world == null || world.isRemote || tickCounter % HUNGER_TICK_INTERVAL != 0) {
            return 0;
        }
        int n = 0;
        for (NpcData npc : com.trhsy.sim.data.SimWorldData.npcs().values()) {
            if (npc.isDead()) {
                continue;
            }
            if (npc.getHunger() > 0.0D) {
                npc.setHunger(Math.max(0.0D, npc.getHunger() - HUNGER_DECAY));
                n++;
            }
        }
        return n;
    }

    /**
     * 某个市民该不该现在去买吃的。
     */
    public static boolean wantsFood(NpcData npc) {
        return npc.getHunger() < HUNGER_BUY_THRESHOLD;
    }

    // ------------------------------------------------------------ 找店

    /**
     * 找离该市民最近的、有货的商店建筑。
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

    /** 记住该市民正在去哪家店。 */
    public static void setShopTarget(NpcData npc, SimBuilding shop) {
        if (npc == null) {
            return;
        }
        if (shop == null) {
            SHOP_TARGET.remove(npc.getId());
        } else {
            SHOP_TARGET.put(npc.getId(), shop.id);
        }
    }

    /** 取出该市民正在去的店。 */
    public static SimBuilding getShopTarget(NpcData npc) {
        if (npc == null) {
            return null;
        }
        java.util.UUID id = SHOP_TARGET.get(npc.getId());
        return id == null ? null : com.trhsy.sim.building.BuildingManager.getById(id);
    }

    // ------------------------------------------------------------ 买东西

    /**
     * 在店里买一份东西：扣城市金库的钱、拿走商品、恢复饱食度。
     *
     * <p>对应原版 {@code JobTaskShopkeep}：市民进店 → 从店内容器取货 → 付钱 → 吃饱。
     * 钱记为城市收入（{@link SimEconomy#income}），市民买到的东西不进背包，直接吃掉。</p>
     *
     * @return 是否成功买到
     */
    public static boolean buyFood(NpcData npc, SimBuilding shop) {
        if (npc == null || shop == null) {
            return false;
        }
        SimShopRegistry.ShopDef def = SimShopRegistry.find(shop.blueprintName);
        if (def == null) {
            return false;
        }
        World w = npc.getWorld();
        if (w == null) {
            return false;
        }
        // 只从店铺范围内的箱子取货（原版：店员把货放在店里，玩家/顾客从店里买）
        List<IInventory> chests = WorkBoxHelper.findClosestInventories(w,
                (int) Math.floor(shop.centerX()), (int) Math.floor(shop.centerY()),
                (int) Math.floor(shop.centerZ()), 5);
        if (chests.isEmpty()) {
            return false;
        }

        for (Map.Entry<Item, Integer> out : def.outputs.entrySet()) {
            Item good = out.getKey();
            for (IInventory inv : chests) {
                int slot = findSlot(inv, good);
                if (slot < 0) {
                    continue;
                }
                float price = SimShopRegistry.basePrice(good) * def.priceFactor;
                if (!SimEconomy.has(price)) {
                    // 钱不够：这次买不成，下个周期再试（不打断状态机）
                    return false;
                }
                // 扣一个商品
                inv.decrStackSize(slot, 1);
                // 城市金库入账
                SimEconomy.income(price, npc.getFullName() + " 在" + shop.blueprintName + "消费");
                // 吃掉，恢复饱食度
                npc.setHunger(Math.min(100.0D, npc.getHunger() + def.nutrition));
                SimMod.LOGGER.info("[Sim] {} 在 {} 买了 {}，花费 {}，饱食度 {}/100",
                        npc.getFullName(), shop.blueprintName, good.getItemDisplayName(),
                        SimEconomy.money(), (int) npc.getHunger());
                return true;
            }
        }
        return false;
    }

    private static int findSlot(IInventory inv, Item item) {
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack is = inv.getStackInSlot(i);
            if (is != null && is.getItem() == item && is.stackSize > 0) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------ 工厂生产

    /**
     * 工厂/商店的一个生产周期：收齐原料 → 消耗 → 把产物放进店里容器。
     *
     * <p>对应原版各 {@code Job} 的阶段机（如 {@code JobCheesemaker} 用 1 桶奶出 2 块奶酪）。
     * 原料不足就什么都不做，等玩家把箱子补上——这也是原版的实际行为（原版由玩家供料）。</p>
     *
     * @return 是否完成了一个周期
     */
    public static boolean runProductionCycle(SimBuilding shop) {
        if (shop == null) {
            return false;
        }
        SimShopRegistry.ShopDef def = SimShopRegistry.find(shop.blueprintName);
        if (def == null || def.kind != SimShopRegistry.Kind.FACTORY) {
            return false;
        }
        // ① 工人在岗门槛（2026-11-08 按原版 Job/JobTask 补齐）
        // 原版由 Job.onUpdate → JobTask 队列实际驱动生产，没有雇员就没有产出；
        // 旧实现只按箱子原料无条件生产，导致「雇不雇人都一样」，玩家根本玩不到工作机制。
        List<NpcData> onDuty = workersOnDuty(shop);
        if (onDuty.isEmpty()) {
            return false;
        }
        World w = shop.world();
        if (w == null) {
            return false;
        }
        List<IInventory> chests = WorkBoxHelper.findClosestInventories(w,
                (int) Math.floor(shop.centerX()), (int) Math.floor(shop.centerY()),
                (int) Math.floor(shop.centerZ()), 5);
        if (chests.isEmpty()) {
            return false;
        }
        // ② 原料是否够
        if (!hasAll(chests, def.inputs)) {
            return false;
        }
        // 熟练度加成本周期产出（与工作箱同规则：0 熟练 ×1，满熟练 ×2）
        float bestSkill = 0.0F;
        for (NpcData worker : onDuty) {
            bestSkill = Math.max(bestSkill, worker.getSkillBuilding());
        }
        float multiplier = WorkBoxHelper.outputMultiplier(bestSkill);
        int extraTotal = 0;
        for (Map.Entry<Item, Integer> out : def.outputs.entrySet()) {
            extraTotal += (int) Math.floor((multiplier - 1.0F) * out.getValue());
        }
        // ③ 产出能否放下（含熟练度加成，避免吃掉原料后产物溢出）
        if (!hasRoomFor(chests, def.outputs, extraTotal)) {
            return false;
        }
        // ④ 扣原料
        consume(chests, def.inputs);
        // ⑤ 放产物
        int placed = 0;
        for (Map.Entry<Item, Integer> out : def.outputs.entrySet()) {
            int amount = out.getValue()
                    + (int) Math.floor((multiplier - 1.0F) * out.getValue());
            placed += insert(chests, out.getKey(), amount);
        }
        if (placed <= 0) {
            return false;
        }
        // ⑥ 结算：在岗工人发工资 + 涨熟练度（复用工作箱同一套结算，
        //    原版 Job.pay 是死字段、工资系统未接线；本树沿用既有的工作箱工资机制）
        for (NpcData worker : onDuty) {
            float skill = worker.getSkillBuilding();
            WorkBoxHelper.payWage(worker, FACTORY_WAGE * WorkBoxHelper.wageMultiplier(skill));
            WorkBoxHelper.growSkill(worker, 0, WorkBoxHelper.SKILL_GAIN);
        }
        SimMod.LOGGER.info("[Sim] {} 完成一个生产周期（在岗 {} 人，熟练 ×{}），产出 {} 件 {}",
                shop.blueprintName, onDuty.size(), String.format("%.2f", multiplier), placed, def.jobName);
        return true;
    }

    /** 工厂每个生产周期给每名在岗工人的基础工资（与养殖箱 5.0 / 采矿箱 6.0 同档）。 */
    private static final float FACTORY_WAGE = 5.0F;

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
        // 简化判定：总空位数 >= 需要的件数（含熟练度加成，不区分物品，够用且不会溢出）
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
        // 先并入已有的同类堆
        for (IInventory inv : chests) {
            for (int i = 0; i < inv.getSizeInventory() && left > 0; i++) {
                ItemStack is = inv.getStackInSlot(i);
                if (is != null && is.getItem() == item && is.stackSize < 64) {
                    int put = Math.min(left, 64 - is.stackSize);
                    is.stackSize += put;
                    left -= put;
                }
            }
        }
        // 再找空位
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
            if (def.kind == SimShopRegistry.Kind.SHOP) {
                shop++;
            } else {
                factory++;
            }
            if (def.kind == SimShopRegistry.Kind.SHOP) {
                out.add(b.blueprintName + " → " + def.jobName
                        + "（商店，售价×" + def.priceFactor + "）");
            } else {
                int onDuty = workersOnDuty(b).size();
                out.add(b.blueprintName + " → " + def.jobName
                        + "（工厂，在岗 " + onDuty + "/" + b.maxWorkers + "）"
                        + (onDuty == 0 ? " §c缺工人，不生产" : ""));
            }
        }
        out.add("合计：商店 " + shop + " 座、工厂 " + factory + " 座");
        return out;
    }
}
