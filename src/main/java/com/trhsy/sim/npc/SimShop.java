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
     * <p>2026-12-18 补缺口 D：节拍计数器从"外部保存 tickCounter"改为本类自增。
     * 旧实现把饥饿绑在 {@code SimSaveScheduler.tickCounter} 上，而那个计数器同时被
     * 保存间隔（可配置 30~300 秒）驱动、且每次存档/reset 归零 → 配置一改或频繁存档就
     * 丢拍，玩家看到"永远不饿 / 状态不动"。这里独立计数，节律只由 HUNGER_TICK_INTERVAL 决定。</p>
     *
     * @return 本次掉饥饿的市民数
     */
    private static int hungerTicks = 0;

    public static int tickHunger(World world, int unusedTickCounter) {
        if (world == null || world.isRemote) {
            return 0;
        }
        if (++hungerTicks < HUNGER_TICK_INTERVAL) {
            return 0;
        }
        hungerTicks = 0;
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

    /**
     * 市民离场时按 id 清掉其"正在去的店"映射。
     *
     * <p>市民死亡只调 {@code releaseFromBuildings()}，不会碰 {@link #SHOP_TARGET}——
     * 而该表以市民 UUID 为 key，会话中死亡的市民若不主动清，条目会一直留到下次切档
     * {@link #reset()}。寿终/饿死一多，这张静态表就缓慢膨胀。由
     * {@code SimWorldData.purgeDeadNpcs()} 在移除死亡数据时逐条清掉。</p>
     */
    public static void forgetNpc(NpcData npc) {
        if (npc != null && npc.getId() != null) {
            SHOP_TARGET.remove(npc.getId());
        }
    }

    // ------------------------------------------------------------ 买东西

    /**
     * 市民进食：从店/工作场所附近的箱子取一份食物、恢复饱食度（<b>不动城市金库</b>）。
     *
     * <p>对应原版 {@code JobTaskShopkeep.java:33} 的 {@code feedFolks()}：
     * 它从 {@code inventoriesFindClosest(workPlace, 5)} 的箱子里取 ItemFood 直接给市民加饥饿值，
     * **全程没有 addMoney**（核实 JobTaskShopkeep 全文 + 所有 JobTask/Job 的 addMoney 调用点，
     * 均只有支出、无喂食入账）。此前本实现让市民"买食物"时 {@code SimEconomy.income(price)}，
     * 会让金库凭空增长（市民吃饭反而是收入），属审核文档 E2 非忠实项，现改为免费取食。
     * 商品照常消耗——否则店铺会被白嫖、经济失衡。</p>
     *
     * @return 是否成功取到食物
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
                // 原版 feedFolks 免费取食：不查余额、不入账（E2 忠实度修正）
                // 扣一个商品（食物照常消耗，避免店铺被白嫖）
                inv.decrStackSize(slot, 1);
                // 吃掉，恢复饱食度
                npc.setHunger(Math.min(100.0D, npc.getHunger() + def.nutrition));
                SimMod.LOGGER.info("[Sim] {} 在 {} 取食 {}，饱食度 {}/100",
                        npc.getFullName(), shop.blueprintName, good.getItemDisplayName(),
                        (int) npc.getHunger());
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

    // ------------------------------------------------------------ 店员傍晚售货（原版 JobTaskShopkeep + feedFolks）

    /** 每家店一天只售货一次，key=建筑 id，value=上次售货的游戏日。 */
    private static final Map<java.util.UUID, Integer> LAST_SELL_DAY = new java.util.HashMap<>();

    /**
     * 店铺傍晚售货（2026-12-18 补缺口 C）。
     *
     * <p>原版 {@code JobTaskShopkeep.onUpdate:27-58}：{@code worldTime%24000 >= 11600} 时店员关门，
     * 调 {@code Job.feedFolks()}（{@code Job.java:401-466}）从店内箱子取食物喂给全城饥饿市民，
     * 并广播"卖了 N 份"。移植树此前只有"市民自己去买"（{@link #buyFood}），少了这条主动售货，
     * 于是玩家看不到售货行为、饥饿市民也得不到批量补给。两者并存：市民随时能买，店员傍晚再统一发一次。</p>
     *
     * <p>只在"有店员在岗"的店里触发；每游戏日一次，由 {@code SimSaveScheduler} 每 tick 调用。</p>
     *
     * @return 本次售货份数
     */
    public static int tickShopClosing(World world) {
        if (world == null || world.isRemote) {
            return 0;
        }
        int time = world.getWorldInfo().getWorldTimeOfDay(world.getDimensionId());
        if (time < com.trhsy.sim.npc.NpcData.SHOP_CLOSE_TIME) {
            return 0; // 11600 之前还在营业
        }
        int today = world.getDayOfWorld();
        int soldTotal = 0;
        // 清理已拆除商店的售货缓存：本表以建筑 id 为 key，建筑拆掉后条目再无人读取，
        // 会话中反复拆建会让静态表缓慢膨胀（与 SHOP_TARGET 同类）。这里每轮顺手剔除失效 id。
        java.util.Set<java.util.UUID> liveIds = new java.util.HashSet<>();
        for (com.trhsy.sim.building.SimBuilding b : com.trhsy.sim.building.BuildingManager.all()) {
            liveIds.add(b.id);
        }
        LAST_SELL_DAY.keySet().removeIf(id -> !liveIds.contains(id));
        for (com.trhsy.sim.building.SimBuilding b : com.trhsy.sim.building.BuildingManager.all()) {
            SimShopRegistry.ShopDef def = SimShopRegistry.find(b.blueprintName);
            if (def == null || def.kind != SimShopRegistry.Kind.SHOP || def.outputs.isEmpty()) {
                continue;
            }
            if (workersOnDuty(b).isEmpty()) {
                continue; // 没店员在岗就不营业（原版 Job 由 inWork 驱动）
            }
            Integer last = LAST_SELL_DAY.get(b.id);
            if (last != null && last == today) {
                continue; // 今天已检查过，不再重复扫描
            }
            // ⚠ 无论是否售出都标记"今天已检查"：原版 JobTaskShopkeep 一天只在关门时跑一次。
            // 旧实现只在 sold>0 时标记，没货 / 没有饥饿市民时会每 tick 重跑 feedFolks
            // （全城饥饿市民 × 店内全部箱子），傍晚 11600~24000 约 10 分钟空扫上万次。
            LAST_SELL_DAY.put(b.id, today);
            int sold = feedFolks(world, b, def);
            if (sold > 0) {
                soldTotal += sold;
                String msg = "§a[模拟城市] §f" + def.jobName + "「" + b.blueprintName
                        + "」今日售出 §e" + sold + " §f份食品。";
                if (world.playerEntities != null) {
                    for (Object o : world.playerEntities) {
                        if (o instanceof net.minecraft.EntityPlayer) {
                            ((net.minecraft.EntityPlayer) o).addChatMessage(msg);
                        }
                    }
                }
                SimMod.LOGGER.info("[Sim] {} 傍晚售货 {} 份", b.blueprintName, sold);
            }
        }
        return soldTotal;
    }

    /**
     * 原版 {@code Job.feedFolks:401-466}：从店内箱子取食品，喂给饥饿市民。
     * 原版 hunger 是 0~10 制，本树 0~100 制（×10），一次补半饱，避免一顿喂满失去经营意义。
     */
    private static int feedFolks(World w, com.trhsy.sim.building.SimBuilding shop, SimShopRegistry.ShopDef def) {
        // ⚠ 必须用服务端 tick 传入的 world：SimBuilding.world() 取客户端 Minecraft.theWorld，
        // 专用服务端为 null，会让售货在生产端完全失效（与 C2SRotateFacing 同一个坑）。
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
            if (npc.isDead() || npc.getHunger() >= HUNGER_BUY_THRESHOLD) {
                continue; // 原版 hunger>=10（满）跳过；本树用购买阈值等价筛选真正需要吃的
            }
            boolean hungry = true;
            for (Map.Entry<Item, Integer> out : def.outputs.entrySet()) {
                if (!hungry) {
                    break;
                }
                Item good = out.getKey();
                for (IInventory inv : chests) {
                    int slot = findSlot(inv, good);
                    if (slot < 0) {
                        continue;
                    }
                    inv.decrStackSize(slot, 1);
                    npc.setHunger(Math.min(100.0D, npc.getHunger() + def.nutrition));
                    fed++;
                    hungry = false;
                    break;
                }
            }
        }
        return fed;
    }

    /** 切档 / 重启时清掉售货日缓存、饥饿节拍与「正在去的店」映射。 */
    public static void reset() {
        LAST_SELL_DAY.clear();
        // 旧员工 UUID 在新存档里不会复用；不清空会让静态表随切档次数无限增长。
        SHOP_TARGET.clear();
        hungerTicks = 0;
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
    public static boolean runProductionCycle(World w, SimBuilding shop) {
        if (shop == null) {
            return false;
        }
        SimShopRegistry.ShopDef def = SimShopRegistry.find(shop.blueprintName);
        if (def == null) {
            return false;
        }
        // E1 修复（2026-12-18）：原版 JobBaker 是"前店后厂"——既按配方烤面包，又经 JobTaskShopkeep 售卖。
        // 此前只有 FACTORY 走生产，面包店/汉堡店/麦当劳被定义成 SHOP（Kind.SHOP）便从不生产，
        // 只能卖玩家手动塞进箱子的成品。改为：有原料配方（inputs 非空）的 SHOP 也跑生产周期，
        // 产物进店内容器 → 市民 buyFood 从同一容器取货，形成"生产→售卖"闭环。
        // 纯零售店（肉铺/杂货铺/叶老酒馆 inputs=NONE）仍不生产，保持挂售行为。
        boolean produces = def.kind == SimShopRegistry.Kind.FACTORY
                || (def.kind == SimShopRegistry.Kind.SHOP && !def.inputs.isEmpty());
        if (!produces) {
            return false;
        }
        // ① 工人在岗门槛（2026-11-08 按原版 Job/JobTask 补齐）
        // 原版由 Job.onUpdate → JobTask 队列实际驱动生产，没有雇员就没有产出；
        // 旧实现只按箱子原料无条件生产，导致「雇不雇人都一样」，玩家根本玩不到工作机制。
        List<NpcData> onDuty = workersOnDuty(shop);
        if (onDuty.isEmpty()) {
            return false;
        }
        // ⚠ 用服务端 tick 传入的 world，不用 shop.world()（客户端世界 / 专用服 null）。
        if (w == null || w.isRemote) {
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
            // 有原料配方的 SHOP（面包店/汉堡店/麦当劳）也生产，属"前店后厂"。
            boolean makesGoods = def.kind == SimShopRegistry.Kind.FACTORY
                    || !def.inputs.isEmpty();
            if (makesGoods) {
                factory++;
            } else {
                shop++;
            }
            if (makesGoods) {
                int onDuty = workersOnDuty(b).size();
                String kindLabel = def.kind == SimShopRegistry.Kind.FACTORY ? "工厂" : "前店后厂";
                out.add(b.blueprintName + " → " + def.jobName
                        + "（" + kindLabel + "，在岗 " + onDuty + "/" + b.maxWorkers + "）"
                        + (onDuty == 0 ? " §c缺工人，不生产" : ""));
            } else {
                out.add(b.blueprintName + " → " + def.jobName
                        + "（商店，售价×" + def.priceFactor + "）");
            }
        }
        out.add("合计：商店 " + shop + " 座、工厂/前店后厂 " + factory + " 座");
        return out;
    }
}
