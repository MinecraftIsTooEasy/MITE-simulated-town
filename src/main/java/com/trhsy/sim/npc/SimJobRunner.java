package com.trhsy.sim.npc;

import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.config.SimConfig;
import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.item.SimItems;
import com.trhsy.sim.tileentity.WorkBoxHelper;
import net.minecraft.AxisAlignedBB;
import net.minecraft.Block;
import net.minecraft.Damage;
import net.minecraft.DamageSource;
import net.minecraft.Entity;
import net.minecraft.EntityMob;
import net.minecraft.IMob;
import net.minecraft.IInventory;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.TileEntity;
import net.minecraft.TileEntityFurnace;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 职业任务执行器：按原版 {@code Job} + {@code JobTask} 的阶段链驱动在岗市民。
 *
 * <h3>对照原版 1.12.2</h3>
 * <ul>
 *   <li>{@code npcCode/task/JobTask.java:37}：每开始一个任务 {@code folk.hunger -= 0.02}；</li>
 *   <li>{@code npcCode/job/JobBaker.java:46-139}：到达(200ms) → 打开工具(200ms) →
 *       {@code JobTaskCollectItems}（跨 5 格箱子取 6 种料各 16）→
 *       {@code JobTaskUnloadItems}（各 24 回箱）→ 多个 {@code JobTaskProduceItem}（60000ms，
 *       蛋糕/南瓜派/曲奇/面包，状态「烘烤」）→ {@code JobTaskShopkeep}；</li>
 *   <li>{@code npcCode/job/JobGlassMaker.java:47-55} / {@code JobBrickMaker.java:48-56}：
 *       {@code JobTaskSearchForBlock}（configLumberArea 半径挖沙/黏土）→
 *       {@code JobTaskUseFurnace}（玻璃 120000ms、砖，找熔炉加燃料/加料/取成品）；</li>
 *   <li>{@code npcCode/job/JobLumberjack.java:49} + {@code JobTaskChopTrees.java:26-100}：
 *       configLumberArea 半径找原木，节拍 {@code 1000 - 100*skillMining} ms，
 *       每根扣 0.02 金钱、长 skillMining；</li>
 *   <li>{@code npcCode/job/JobFisherman.java:43-112}：工作点 5 格内有水才钓鱼，
 *       5 轮「钓鱼 60000ms → 放箱 11000ms（4 种鱼各 1~3 条）」→ Shopkeep；</li>
 *   <li>{@code npcCode/job/JobCheesemaker.java:38-51} + {@code JobTaskCheesemaker.java}：
 *       收奶桶 16 → 回箱 16 → 制作奶酪（找牛奶方块、灌注搅拌）。</li>
 * </ul>
 *
 * <p>所有状态文案逐字对齐 {@code assets/sim/lang/zh_cn.lang}（见 {@link SimNpcText}）。
 * 主树没有 1.12.2 的可可豆/风车牛奶流体等物品，相关配方按 MITE 可用物品等价映射，
 * 阶段时长、节拍、经费门控与状态机结构保持原版口径。</p>
 */
public final class SimJobRunner {

    /** 原版 {@code JobTask.begin():37} 每开始一个任务扣 0.02 饥饿。 */
    private static final double HUNGER_PER_TASK = 0.02D;
    /** 原版 {@code JobTaskChopTrees/JobTaskCollectItems/JobTaskSearchForBlock} 经费门槛。 */
    private static final float ACTION_COST = 0.02F;

    /** key=NpcData UUID，value=该市民的职业任务状态（会话内，不落盘）。 */
    private static final Map<UUID, JobState> STATES = new HashMap<>();

    private static final class JobState {
        final UUID npcId;
        final String blueprint;
        int stage = -1;
        long stageStartMs = 0L;
        long lastActionMs = 0L;
        long lastNoticeMs = 0L;
        String status = "";
        int subStep = 0;
        int loop = 0;
        /** 对应原版 {@code folk.inventory}：市民随身携带的原料/成品。 */
        final List<ItemStack> carried = new ArrayList<>();
        /** 巡逻中的当前攻击目标（原版 {@code JobTaskPatrol.currentTarget}）。 */
        Entity target;

        JobState(UUID npcId, String blueprint) {
            this.npcId = npcId;
            this.blueprint = blueprint;
        }
    }

    /** 一条职业配方（产出 + 原版加工时长 + 状态文案 + 原料表）。 */
    private static final class Recipe {
        final Item output;
        final int outputCount;
        final long durationMs;
        final String status;
        final Map<Item, Integer> inputs;
        /**
         * 每产出一件扣的经费：原版 {@code JobTaskProduceItem} 为 {@code addMoney(-0.2F * maxProd)}
         * （:114），即 0.2/件；原版不走 ProduceItem 的流程（如 JobTaskCheesemaker）置 0。
         */
        float feePerItem = 0.2F;

        Recipe(Item output, int outputCount, long durationMs, String status, Object... kv) {
            this.output = output;
            this.outputCount = outputCount;
            this.durationMs = durationMs;
            this.status = status;
            this.inputs = new LinkedHashMap<>();
            for (int i = 0; i + 1 < kv.length; i += 2) {
                if (kv[i] instanceof Item) {
                    this.inputs.put((Item) kv[i], (Integer) kv[i + 1]);
                }
            }
        }
    }

    private SimJobRunner() {
    }

    // ------------------------------------------------------------ 每 tick 驱动

    /**
     * 由 {@code SimSaveScheduler.onServerTick} 每 tick 调用。
     * 只对「在岗且有配方/职业行为」的市民推进，与 {@link SimShop#tickShopClosing} 互补。
     */
    public static void onTick(World world) {
        if (world == null || world.isRemote) {
            return;
        }
        long now = System.currentTimeMillis();
        Map<UUID, JobState> active = new HashMap<>();
        for (SimBuilding b : com.trhsy.sim.building.BuildingManager.all()) {
            SimShopRegistry.ShopDef def = SimShopRegistry.find(b.blueprintName);
            if (def == null || def.kind == SimShopRegistry.Kind.LIVESTOCK) {
                // 畜牧场由 SimLivestock 按原版 JobTask 链驱动，不走配方表
                continue;
            }
            for (NpcData npc : SimShop.workersOnDuty(b)) {
                JobState st = STATES.get(npc.getId());
                if (st == null || !st.blueprint.equals(b.blueprintName)) {
                    st = new JobState(npc.getId(), b.blueprintName);
                }
                active.put(npc.getId(), st);
                try {
                    tickJob(world, npc, b, def, st, now);
                } catch (Exception e) {
                    SimMod.LOGGER.warn("[Sim] 市民 {} 职业任务 {} 出错: {}",
                            npc.getFullName(), b.blueprintName, e.toString());
                }
            }
        }
        STATES.clear();
        STATES.putAll(active);
    }

    /** 切档/重启清空所有任务状态。 */
    public static void reset() {
        STATES.clear();
    }

    private static void tickJob(World w, NpcData npc, SimBuilding b,
                                SimShopRegistry.ShopDef def, JobState st, long now) {
        String name = b.blueprintName;
        if (def.kind == SimShopRegistry.Kind.SERVICE) {
            if ("军营".equals(name)) {
                tickSoldier(w, npc, b, st, now);
            } else {
                tickServicer(w, npc, b, def, st, now);
            }
        } else if (def.kind == SimShopRegistry.Kind.SHOP && recipesFor(name, def).isEmpty()) {
            // 原版肉铺 / 食品店 / 叶老酒馆只营业售卖、打烊把箱内食物分给全城，没有固定产出配方；
            // 主树不做跨建筑取货，沿用通用阶段会凭空生成物品，故改用服务型阶段驱动。
            tickServicer(w, npc, b, def, st, now);
        } else if ("伐木场".equals(name)) {
            tickLumberjack(w, npc, b, st, now);
        } else if ("渔场".equals(name)) {
            tickFisherman(w, npc, b, def, st, now);
        } else if ("玻璃工厂".equals(name) || "板砖厂".equals(name)) {
            tickFurnaceJob(w, npc, b, def, st, now);
        } else if ("奶酪工厂".equals(name)) {
            tickCheesemaker(w, npc, b, def, st, now);
        } else {
            tickCollectProduce(w, npc, b, def, st, now);
        }
        if (!st.status.equals(npc.getJobStatus())) {
            npc.setJobStatus(st.status);
        }
    }

    // ------------------------------------------------------------ 服务型职业（士兵 / 插花师 / 杂货商 / 医生）

    private static final Random SOLDIER_RANDOM = new Random();

    /**
     * 原版 {@code JobSoldier} + {@code JobTaskPatrol}：到岗 200ms → 巡逻，
     * 5 格内发现怪物（{@code IMob}：僵尸/骷髅/蜘蛛/恶魂/史莱姆等）即追击并在 2 格内造成 6 点伤害。
     * 巡逻范围取工作点 ±40 与各建筑控制箱 ±20 的并集（与原版构造器逐字等价）。
     */
    private static void tickSoldier(World w, NpcData npc, SimBuilding b, JobState st, long now) {
        if (st.stage == -1) {
            enterStage(npc, st, 0, SimNpcText.ARRIVED_AT_WORK, now);
            return;
        }
        if (st.stage == 0) {
            if (now - st.stageStartMs >= 200L) {
                enterStage(npc, st, 1, SimNpcText.ON_PATROL, now);
            }
            return;
        }
        com.trhsy.sim.entity.EntityNpc entity = npc.getEntity();
        if (entity == null) {
            return;
        }
        // 目标已死则重新搜索
        if (st.target != null && st.target.isDead) {
            st.target = null;
        }
        if (st.target == null) {
            AxisAlignedBB bb = AxisAlignedBB.getBoundingBoxFromPool(
                    entity.posX - 5.0D, entity.posY, entity.posZ - 5.0D,
                    entity.posX + 5.0D, entity.posY + 2.0D, entity.posZ + 5.0D);
            List<Entity> nearby = w.getEntitiesWithinAABBExcludingEntity(entity, bb);
            if (nearby != null) {
                for (Entity e : nearby) {
                    if (e != null && !e.isDead && (e instanceof EntityMob || e instanceof IMob)) {
                        st.target = e;
                        break;
                    }
                }
            }
        }
        if (st.target != null) {
            st.status = SimNpcText.ATTACKING + " " + st.target.getEntityName();
            npc.forceTeleport(st.target.posX, st.target.posY, st.target.posZ);
            double dx = entity.posX - st.target.posX;
            double dz = entity.posZ - st.target.posZ;
            if (dx * dx + dz * dz < 4.0D && now - st.lastActionMs > 2L) {
                st.lastActionMs = now;
                st.target.attackEntityFrom(new Damage(DamageSource.causeMobDamage(entity), 6.0F));
            }
            return;
        }
        st.status = SimNpcText.ON_PATROL;
        // 原版到达巡逻点后换下一个；主树用 5 秒节拍 + 到达即换
        boolean arrived = entity.getNavigator().noPath();
        if (arrived || now - st.lastActionMs >= 5000L) {
            st.lastActionMs = now;
            double minX = b.controlX - 40.0D, maxX = b.controlX + 40.0D;
            double minZ = b.controlZ - 40.0D, maxZ = b.controlZ + 40.0D;
            for (SimBuilding other : com.trhsy.sim.building.BuildingManager.all()) {
                minX = Math.min(minX, other.controlX - 20.0D);
                maxX = Math.max(maxX, other.controlX + 20.0D);
                minZ = Math.min(minZ, other.controlZ - 20.0D);
                maxZ = Math.max(maxZ, other.controlZ + 20.0D);
            }
            for (int tries = 0; tries < 10; tries++) {
                double px = entity.posX + (SOLDIER_RANDOM.nextDouble() - 0.5D) * 20.0D;
                double pz = entity.posZ + (SOLDIER_RANDOM.nextDouble() - 0.5D) * 20.0D;
                if (px < minX || px > maxX || pz < minZ || pz > maxZ) {
                    continue;
                }
                int ix = (int) Math.floor(px), iz = (int) Math.floor(pz);
                int iy = (int) Math.floor(entity.posY);
                while (iy > 1 && w.getBlockId(ix, iy - 1, iz) == 0) {
                    iy--;
                }
                if (w.getBlockId(ix, iy - 1, iz) != 0 && w.getBlockId(ix, iy, iz) == 0) {
                    entity.getNavigator().tryMoveToXYZ(ix + 0.5D, iy, iz + 0.5D, 1.0D);
                    break;
                }
            }
        }
    }

    /**
     * 原版 {@code JobFlower} / {@code JobMerchant} / {@code JobBarefootDoctor} /
     * {@code JobAccoucheur}，以及只营业不加工的 {@code JobButcher} / {@code JobGrocer} /
     * {@code JobBartender}：到岗 200ms → {@code JobTaskShopkeep(-1L, product, hasFed)}
     * （服务型 {@code hasFed=false}，纯售卖型由 {@link SimShop#tickShopClosing} 打烊喂全城）。
     * 白天显示「售卖 &lt;product&gt;」，11600 后「关闭商店」。
     */
    private static void tickServicer(World w, NpcData npc, SimBuilding b,
                                     SimShopRegistry.ShopDef def, JobState st, long now) {
        if (st.stage == -1) {
            enterStage(npc, st, 0, SimNpcText.ARRIVED_AT_WORK, now);
            return;
        }
        if (st.stage == 0) {
            if (now - st.stageStartMs >= 200L) {
                enterStage(npc, st, 1, shopStatus(npc, def), now);
            }
            return;
        }
        st.status = shopStatus(npc, def);
    }

    /** 进入下一阶段并扣一次任务饥饿（原版 JobTask.begin:37）。 */
    private static void enterStage(NpcData npc, JobState st, int stage, String status, long now) {
        st.stage = stage;
        st.stageStartMs = now;
        st.lastActionMs = now;
        st.status = status;
        npc.setHunger(npc.getHunger() - HUNGER_PER_TASK);
    }

    /**
     * 原版 JobTaskShopkeep:42-44：营业「售卖 &lt;product&gt;」，11600 之后「关闭商店」。
     * product 取 {@link SimShopRegistry.ShopDef#product}（原版各 Job 传给 Shopkeep 的品名，
     * 如「面包」「肉」「食品」「啤酒」「制作糖」「鱼」「服务客户」），为空时回退产物首项显示名。
     */
    private static String shopStatus(NpcData npc, SimShopRegistry.ShopDef def) {
        if (npc.getEntity() != null && npc.getEntity().worldObj != null) {
            World w = npc.getEntity().worldObj;
            int time = w.getWorldInfo().getWorldTimeOfDay(w.getDimensionId());
            if (time >= SimShop.SHOP_CLOSE_TIME) {
                return SimNpcText.SHOP_CLOSING;
            }
        }
        String product = def.product != null ? def.product
                : def.outputs.isEmpty() ? "" : def.outputs.keySet().iterator().next().getItemDisplayName();
        return SimNpcText.SHOP_SELLING + " " + product;
    }

    private static List<IInventory> chests(World w, SimBuilding b) {
        return WorkBoxHelper.findClosestInventories(w,
                (int) Math.floor(b.centerX()), (int) Math.floor(b.centerY()),
                (int) Math.floor(b.centerZ()), 5);
    }

    private static boolean hasMoney(World w, NpcData npc, JobState st, long now) {
        if (SimData.gameMode == 1 || SimEconomy.money() >= ACTION_COST) {
            return true;
        }
        st.status = SimNpcText.NO_MONEY;
        if (now - st.lastNoticeMs > 60000L) {
            st.lastNoticeMs = now;
            SimMod.LOGGER.info("[Sim] {}：{}", npc.getFullName(), SimNpcText.NO_MONEY);
        }
        return false;
    }

    private static void charge(float amount) {
        if (amount > 0.0F && SimData.gameMode != 1) {
            SimEconomy.expense(amount, "职业作业");
        }
    }

    // ------------------------------------------------------------ 通用采集→卸货→加工→售卖

    /**
     * 对应原版 {@code JobBaker} / {@code JobBurgers} / {@code JobMcDonald} 及数据表工厂：
     * 到达(200ms) → 打开工具(200ms) → Collect(每 5s 取料各 16) → Unload(每 10s 回箱各 24)
     * → Produce(60000ms，按职业逐条配方) → Shopkeep(每 60s 一轮)。
     */
    private static void tickCollectProduce(World w, NpcData npc, SimBuilding b,
                                           SimShopRegistry.ShopDef def, JobState st, long now) {
        Map<Item, Integer> collect = collectInputs(b.blueprintName, def);
        switch (st.stage) {
            case -1:
                enterStage(npc, st, 0, SimNpcText.ARRIVED_AT_WORK, now);
                return;
            case 0:
                if (now - st.stageStartMs >= 200L) {
                    if ("奶酪工厂".equals(b.blueprintName)) {
                        // 原版 JobCheesemaker:33-36 到达（job.builder_Arrived）后直接排 CollectItems，
                        // 没有「打开烘焙工具」阶段
                        st.subStep = 0;
                        enterStage(npc, st, 2, SimNpcText.COLLECTING_MATERIALS, now);
                    } else {
                        enterStage(npc, st, 1, SimNpcText.OPEN_BAKING_TOOLS, now);
                    }
                }
                return;
            case 1:
                if (now - st.stageStartMs >= 200L) {
                    st.subStep = 0;
                    enterStage(npc, st, 2, SimNpcText.COLLECTING_MATERIALS, now);
                }
                return;
            case 2: {
                // 原版 JobTaskCollectItems:146：每 5000ms 从附近箱子取原料入员工背包
                if (now - st.lastActionMs < 5000L) {
                    return;
                }
                st.lastActionMs = now;
                if (!hasMoney(w, npc, st, now)) {
                    return;
                }
                List<IInventory> found = chests(w, b);
                boolean gotAny = false;
                for (Map.Entry<Item, Integer> e : collect.entrySet()) {
                    if (carriedCount(st.carried, e.getKey()) >= 16) {
                        continue;
                    }
                    for (IInventory inv : found) {
                        int slot = findSlot(inv, e.getKey());
                        if (slot < 0) {
                            continue;
                        }
                        ItemStack is = inv.getStackInSlot(slot);
                        int take = Math.min(is.stackSize, 16 - carriedCount(st.carried, e.getKey()));
                        if (take > 0) {
                            st.carried.add(new ItemStack(e.getKey(), take));
                            inv.decrStackSize(slot, take);
                            gotAny = true;
                        }
                        break;
                    }
                }
                boolean allCollected = true;
                for (Map.Entry<Item, Integer> e : collect.entrySet()) {
                    if (carriedCount(st.carried, e.getKey()) < Math.min(16, e.getValue())) {
                        allCollected = false;
                        break;
                    }
                }
                if (allCollected || (!gotAny && now - st.stageStartMs > 30000L)) {
                    enterStage(npc, st, 3, SimNpcText.UNLOADING_INVENTORY, now);
                }
                return;
            }
            case 3: {
                // 原版 JobTaskUnloadItems:40：每 10000ms 把超过 24 份的原料放回箱子
                if (now - st.lastActionMs < 10000L) {
                    return;
                }
                st.lastActionMs = now;
                List<IInventory> found = chests(w, b);
                boolean over = false;
                for (Map.Entry<Item, Integer> e : collect.entrySet()) {
                    int have = carriedCount(st.carried, e.getKey());
                    if (have > 24) {
                        over = true;
                        int back = have - 24;
                        for (IInventory inv : found) {
                            int put = insertInto(inv, e.getKey(), back);
                            removeCarried(st.carried, e.getKey(), put);
                            back -= put;
                            if (back <= 0) {
                                break;
                            }
                        }
                    }
                }
                enterStage(npc, st, 4, SimNpcText.BAKING, now);
                return;
            }
            case 4: {
                // 原版 JobTaskProduceItem：60000ms 加工；到时按本职业配方表扣料、产出入箱，
                // 每产出 1 件扣 0.2 经费（JobTaskProduceItem.java:114 addMoney(-0.2F * maxProd)）
                if (now - st.stageStartMs < 60000L) {
                    st.status = SimNpcText.BAKING;
                    return;
                }
                if (!hasMoney(w, npc, st, now)) {
                    return;
                }
                List<IInventory> found = chests(w, b);
                if (!found.isEmpty()) {
                    List<Recipe> recipes = recipesFor(b.blueprintName, def);
                    for (Recipe r : recipes) {
                        if (hasIngredients(st.carried, found, r.inputs)) {
                            consumeIngredients(st.carried, found, r.inputs);
                            insertSomewhere(found, r.output, r.outputCount);
                            charge(r.feePerItem * r.outputCount);
                            WorkBoxHelper.growSkill(npc, 2, WorkBoxHelper.SKILL_GAIN);
                            SimMod.LOGGER.info("[Sim] {} 完成配方 {}×{}（{}ms）",
                                    b.blueprintName, r.output.getItemDisplayName(), r.outputCount, r.durationMs);
                        }
                    }
                }
                enterStage(npc, st, 5, SimNpcText.RETURNING_TO_WORK, now);
                return;
            }
            case 5:
            default:
                // 原版 JobTaskShopkeep：营业时状态「售卖 <product>」，打烊「关闭商店」，
                // 每 60 秒后启动下一轮采集（状态变化在 enterStage 里各扣一次 0.02 饥饿）。
                if ("奶酪工厂".equals(b.blueprintName)) {
                    // 原版 JobCheesemaker 没有 Shopkeep 阶段：四个任务（Idle/Collect/Unload/Cheesemaker）
                    // 跑完后直接排下一轮，不进入售卖。
                    enterStage(npc, st, 2, SimNpcText.COLLECTING_MATERIALS, now);
                    return;
                }
                if (now - st.stageStartMs >= 60000L) {
                    enterStage(npc, st, 2, SimNpcText.COLLECTING_MATERIALS, now);
                } else {
                    st.status = shopStatus(npc, def);
                }
                return;
        }
    }

    /** 原版各职业配方（1.12.2 物品按 MITE 可用物品等价映射，时长与条件按源码）。 */
    private static List<Recipe> recipesFor(String name, SimShopRegistry.ShopDef def) {
        List<Recipe> out = new ArrayList<>();
        if ("面包店".equals(name)) {
            // JobBaker.java:79-139，4 条 ProduceItem(60000ms) 按条件同时判定
            out.add(new Recipe(Item.cake, 1, 60000L, SimNpcText.BAKING,
                    com.trhsy.sim.item.SimItems.BUCKET_MILK, 3, Item.sugar, 2, Item.egg, 1, Item.wheat, 3));
            out.add(new Recipe(Item.pumpkinPie, 1, 60000L, SimNpcText.BAKING,
                    Block.pumpkin, 1, Item.sugar, 1, Item.egg, 1));
            // 原版 :112-118 COOKIE ← WHEAT 2 + DYE 1（MITE 对应 Item.dyePowder）
            out.add(new Recipe(Item.cookie, 1, 60000L, SimNpcText.BAKING,
                    Item.wheat, 2, Item.dyePowder, 1));
            out.add(new Recipe(Item.bread, 1, 60000L, SimNpcText.BAKING,
                    Item.wheat, 3));
        } else if ("汉堡店".equals(name)) {
            // JobBurgers.java:71-106：芝士汉堡 / 汉堡 / 薯条，各 60000ms
            out.add(new Recipe(SimItems.CHEESEBURGER, 1, 60000L, SimNpcText.BAKING,
                    Item.bread, 2, Item.beefRaw, 1, Item.cheese, 1));
            out.add(new Recipe(SimItems.HAMBURGER, 1, 60000L, SimNpcText.BAKING,
                    Item.beefRaw, 1, Item.bread, 2));
            out.add(new Recipe(SimItems.FRIES, 1, 60000L, SimNpcText.BAKING,
                    Item.potato, 3));
        } else if ("麦当劳".equals(name)) {
            // JobMcDonald.java:79-160：7 条单料熟肉（均 60000ms）。
            // SRG→Mojang 实证（mappings.dev 1.12.2 Items）：field_151083_be=COOKED_BEEF、
            // field_151157_am=COOKED_PORKCHOP、field_179557_bn=COOKED_MUTTON、
            // field_179559_bp=COOKED_RABBIT、field_151077_bg=COOKED_CHICKEN、
            // field_179566_aV=COOKED_FISH（meta1 鲑鱼 / meta0 鳕鱼）；
            // MITE 无羊肉/兔肉实体与物品，跳过该 2 条；鲑鱼位以 fishLargeRaw→fishLargeCooked 对应。
            out.add(new Recipe(Item.beefCooked, 1, 60000L, SimNpcText.BAKING,
                    Item.beefRaw, 1));
            out.add(new Recipe(Item.porkCooked, 1, 60000L, SimNpcText.BAKING,
                    Item.porkRaw, 1));
            out.add(new Recipe(Item.chickenCooked, 1, 60000L, SimNpcText.BAKING,
                    Item.chickenRaw, 1));
            out.add(new Recipe(Item.fishLargeCooked, 1, 60000L, SimNpcText.BAKING,
                    Item.fishLargeRaw, 1));
            out.add(new Recipe(Item.fishCooked, 1, 60000L, SimNpcText.BAKING,
                    Item.fishRaw, 1));
        } else if (def.kind == SimShopRegistry.Kind.FACTORY && !def.outputs.isEmpty()) {
            // 其余原料厂（制糖厂/奶酪工厂/养兔场）沿用注册表的单条配方，按 60000ms 加工节拍
            Map.Entry<Item, Integer> first = def.outputs.entrySet().iterator().next();
            List<Object> kv = new ArrayList<>();
            for (Map.Entry<Item, Integer> e : def.inputs.entrySet()) {
                kv.add(e.getKey());
                kv.add(e.getValue());
            }
            Recipe r = new Recipe(first.getKey(), first.getValue(), 60000L,
                    "奶酪匠".equals(def.jobName) ? SimNpcText.MAKING_CHEESE : SimNpcText.BAKING,
                    kv.toArray());
            if ("奶酪工厂".equals(name)) {
                // 原版 JobTaskCheesemaker 直接 placeInJobChest(itemCheese, 9)，不走 JobTaskProduceItem 的 0.2/件加工费
                r.feePerItem = 0.0F;
            }
            out.add(r);
        }
        // 其余 SHOP（肉铺/食品店/叶老酒馆）原版没有固定产出配方，返回空表：由 tickServicer 驱动
        return out;
    }

    /**
     * 采集阶段（{@code JobTaskCollectItems}）的原料清单：合并 {@code def.inputs} 与本职业全部配方的原料，
     * 同物品取最大需求量（原版各配方按条件独立判定，原料之间是替代关系而非叠加）。
     *
     * <p>不合并会导致面包店的南瓜/奶桶/染料、汉堡店的土豆等只出现在配方里、却永远不被采集，
     * 对应配方死代码。{@code SimShop.runProductionCycle} 仍用 {@code def.inputs} 的简化周期口径，不受影响。</p>
     */
    private static Map<Item, Integer> collectInputs(String name, SimShopRegistry.ShopDef def) {
        Map<Item, Integer> merged = new LinkedHashMap<>(def.inputs);
        for (Recipe r : recipesFor(name, def)) {
            for (Map.Entry<Item, Integer> e : r.inputs.entrySet()) {
                merged.merge(e.getKey(), e.getValue(), Math::max);
            }
        }
        return merged;
    }

    // ------------------------------------------------------------ 伐木场（JobTaskChopTrees）

    /**
     * 原版 {@code JobLumberjack:49} + {@code JobTaskChopTrees:26-100}：
     * 在 {@link SimConfig#lumberArea()} 半径内找原木，节拍 {@code 1000 - 100*skillMining} ms，
     * 砍倒整棵原木柱（连同树叶）入箱，每根扣 0.02 金钱并加 skillMining。
     */
    private static void tickLumberjack(World w, NpcData npc, SimBuilding b, JobState st, long now) {
        if (st.stage < 0) {
            enterStage(npc, st, 0, SimNpcText.ARRIVED_AT_WORK, now);
        }
        if (!hasMoney(w, npc, st, now)) {
            return;
        }
        long period = Math.max(100L, 1000L - (long) (100.0F * npc.getSkillMining()));
        if (now - st.lastActionMs < period) {
            return;
        }
        st.lastActionMs = now;
        int radius = SimConfig.lumberArea();
        int bx = (int) Math.floor(b.centerX());
        int by = (int) Math.floor(b.centerY());
        int bz = (int) Math.floor(b.centerZ());
        List<IInventory> found = chests(w, b);
        boolean chopped = false;
        outer:
        for (int dx = -radius; dx <= radius; dx += 2) {
            for (int dz = -radius; dz <= radius; dz += 2) {
                int x = bx + dx;
                int z = bz + dz;
                int id = w.getBlockId(x, by, z);
                if (id != Block.wood.blockID) {
                    continue;
                }
                st.status = SimNpcText.CHOPPING_TREE;
                for (int y = by; y < 256 && w.getBlockId(x, y, z) == Block.wood.blockID; y++) {
                    // 原版先砍树叶再砍原木，逐段放入工作箱
                    if (w.getBlockId(x, y + 1, z) == Block.leaves.blockID) {
                        w.setBlockToAir(x, y + 1, z);
                    }
                    insertBlockItem(found, Block.wood.blockID, 1); // 原版 placeInJobChest(new ItemStack(woodState.getBlock(),1))
                    w.setBlockToAir(x, y, z);
                    charge(ACTION_COST);
                    WorkBoxHelper.growSkill(npc, 1, 0.001F);
                    chopped = true;
                }
                break outer;
            }
        }
        st.status = chopped ? SimNpcText.CHOPPING_TREE : SimNpcText.GO_TO_TREE;
    }

    // ------------------------------------------------------------ 渔场（JobFisherman）

    /**
     * 原版 {@code JobFisherman.java:43-112}：5 格内有水才开钓，
     * 5 轮「钓鱼 60000ms（状态「钓鱼」）→ 放箱 11000ms（4 种鱼各 1~3 条，状态「把收获的物品放入箱子」）」
     * → Shopkeep（状态「售卖 鱼」）。
     */
    private static void tickFisherman(World w, NpcData npc, SimBuilding b,
                                      SimShopRegistry.ShopDef def, JobState st, long now) {
        if (st.stage < 0) {
            enterStage(npc, st, 0, SimNpcText.ARRIVED_AT_WORK, now);
            return;
        }
        boolean water = false;
        int bx = (int) Math.floor(b.centerX());
        int by = (int) Math.floor(b.centerY());
        int bz = (int) Math.floor(b.centerZ());
        for (int dx = -5; dx <= 5 && !water; dx++) {
            for (int dz = -5; dz <= 5 && !water; dz++) {
                int id = w.getBlockId(bx + dx, by, bz + dz);
                if (id == Block.waterStill.blockID || id == Block.waterMoving.blockID) {
                    water = true;
                }
            }
        }
        if (!water) {
            st.status = SimNpcText.ARRIVED_AT_WORK;
            return;
        }
        if (!hasMoney(w, npc, st, now)) {
            return;
        }
        if (st.loop >= 5) {
            if (st.stage != 5) {
                enterStage(npc, st, 5, SimNpcText.SHOP_SELLING + " " + SimNpcText.FISH, now);
            } else {
                st.status = shopStatus(npc, def);
            }
            if (now - st.stageStartMs >= 60000L) {
                st.loop = 0;
                enterStage(npc, st, 0, SimNpcText.FISHING, now);
            }
            return;
        }
        if (st.stage % 2 == 0) {
            st.status = SimNpcText.FISHING;
            if (now - st.stageStartMs >= 60000L) {
                enterStage(npc, st, st.stage + 1, SimNpcText.PLACE_IN_CHEST, now);
            }
        } else {
            st.status = SimNpcText.PLACE_IN_CHEST;
            if (now - st.stageStartMs >= 11000L) {
                // MITE 只有一种鱼 Item.fishRaw；原版 4 种鱼各 1~3 条，按 5 轮对应
                int qty = st.loop < 3 ? (npc.getEntity() != null
                        ? 1 + Math.abs(npc.getEntity().entityId + st.loop) % 3 : 2)
                        : 1 + (st.loop % 2);
                insertSomewhere(chests(w, b), Item.fishRaw, qty);
                charge(ACTION_COST);
                st.loop++;
                enterStage(npc, st, st.stage + 1, SimNpcText.FISHING, now);
            }
        }
    }

    // ------------------------------------------------------------ 玻璃/板砖（SearchForBlock + UseFurnace）

    /**
     * 原版 {@code JobGlassMaker:47-55} / {@code JobBrickMaker:48-56}：
     * 按 configLumberArea 半径挖沙/黏土入箱 → 找 5 格内熔炉，
     * 检查燃料 → 加料 → 烧 120000ms（玻璃）→ 把锻造物放入仓库。
     */
    private static void tickFurnaceJob(World w, NpcData npc, SimBuilding b,
                                       SimShopRegistry.ShopDef def, JobState st, long now) {
        boolean glass = "玻璃工厂".equals(b.blueprintName);
        // 原版 JobGlassMaker 搜 Block.sand；JobBrickMaker 搜 Item.clay（黏土球）
        int rawId = glass ? Block.sand.blockID : Item.clay.itemID;
        if (st.stage < 0) {
            enterStage(npc, st, 0, SimNpcText.ARRIVED_AT_WORK, now);
            return;
        }
        if (!hasMoney(w, npc, st, now)) {
            return;
        }
        List<IInventory> found = chests(w, b);
        TileEntityFurnace furnace = findFurnace(w, b);
        if (st.stage == 0) {
            if (now - st.stageStartMs >= 200L) {
                enterStage(npc, st, 1, SimNpcText.GO_TO_BLOCK, now);
            }
            return;
        }
        if (st.stage == 1) {
            // SearchForBlock：按 lumberArea 半径挖沙/黏土，每 1000ms 一块
            if (now - st.lastActionMs < 1000L) {
                return;
            }
            st.lastActionMs = now;
            int radius = SimConfig.lumberArea();
            int bx = (int) Math.floor(b.centerX());
            int by = (int) Math.floor(b.centerY());
            int bz = (int) Math.floor(b.centerZ());
            boolean dug = false;
            outer:
            for (int dx = -radius; dx <= radius; dx += 2) {
                for (int dz = -radius; dz <= radius; dz += 2) {
                    int x = bx + dx;
                    int z = bz + dz;
                    // MITE 无 Block.clay（黏土块），板砖厂改为从箱内取黏土球烧制
                    if (!glass || w.getBlockId(x, by, z) != Block.sand.blockID) {
                        continue;
                    }
                    st.status = SimNpcText.DIGGING;
                    insertBlockItem(found, rawId, 1);
                    w.setBlockToAir(x, by, z);
                    charge(ACTION_COST);
                    dug = true;
                    break outer;
                }
            }
            if (!dug) {
                st.status = glass ? SimNpcText.NO_SAND : SimNpcText.GO_TO_BLOCK;
                if (now - st.stageStartMs > 30000L) {
                    enterStage(npc, st, 2, SimNpcText.CHECKING_FURNACE, now);
                }
                return;
            }
            // 挖到足量后进入熔炉阶段（原版 SearchForBlock 由 deadline 结束）
            if (countItem(found, rawId) >= 8 || now - st.stageStartMs > 30000L) {
                enterStage(npc, st, 2, SimNpcText.CHECKING_FURNACE, now);
            }
            return;
        }
        if (furnace == null) {
            st.status = SimNpcText.FURNACE_MISSING;
            if (now - st.lastNoticeMs > 60000L) {
                st.lastNoticeMs = now;
                SimMod.LOGGER.info("[Sim] {}：{}", npc.getFullName(), SimNpcText.FURNACE_MISSING);
            }
            return;
        }
        if (st.stage == 2) {
            // 检查燃料（煤/木炭/木板/原木）
            st.status = SimNpcText.CHECKING_FURNACE;
            if (furnace.getStackInSlot(1) == null) {
                int fuelId = takeFuel(found);
                if (fuelId < 0) {
                    if (now - st.lastNoticeMs > 60000L) {
                        st.lastNoticeMs = now;
                        SimMod.LOGGER.info("[Sim] {}：{}", npc.getFullName(), SimNpcText.FURNACE_NO_FUEL);
                    }
                    return;
                }
                insertIntoFurnace(furnace, 1, fuelId, 1);
            }
            enterStage(npc, st, 3, SimNpcText.ADDING_TO_FURNACE, now);
            return;
        }
        if (st.stage == 3) {
            st.status = SimNpcText.ADDING_TO_FURNACE;
            if (furnace.getStackInSlot(0) == null) {
                if (takeBlockItem(found, rawId, 1)) {
                    insertIntoFurnace(furnace, 0, rawId, 1);
                } else {
                    return;
                }
            }
            enterStage(npc, st, 4, glass ? SimNpcText.BAKING : SimNpcText.MAKING_CHEESE, now);
            return;
        }
        if (st.stage == 4) {
            // 玻璃 120000ms（JobGlassMaker:55）；板砖由熔炉自然烧制
            long ms = glass ? 120000L : 60000L;
            st.status = glass ? SimNpcText.BAKING : SimNpcText.PUTTING_IN_CHEST;
            if (now - st.stageStartMs < ms) {
                return;
            }
            ItemStack result = furnace.getStackInSlot(2);
            if (result != null && result.stackSize > 0) {
                insertSomewhere(found, result.getItem(), result.stackSize);
                furnace.setInventorySlotContents(2, null);
                charge(ACTION_COST);
            }
            st.status = SimNpcText.PUTTING_IN_CHEST;
            if (now - st.stageStartMs >= ms + 11000L) {
                enterStage(npc, st, 1, SimNpcText.GO_TO_BLOCK, now);
            }
        }
    }

    // ------------------------------------------------------------ 奶酪匠（JobTaskCheesemaker）

    /** 原版 {@code JobCheesemaker:38-51}：收奶桶 16 → 回箱 16 → 制作奶酪 → Shopkeep。 */
    private static void tickCheesemaker(World w, NpcData npc, SimBuilding b,
                                        SimShopRegistry.ShopDef def, JobState st, long now) {
        // 奶酪匠的收集/卸货走通用阶段，加工阶段改为「制作奶酪」状态与牛奶灌注语义
        tickCollectProduce(w, npc, b, def, st, now);
        if (st.stage == 4) {
            st.status = SimNpcText.MAKING_CHEESE;
            npc.setJobStatus(st.status);
        }
    }

    // ------------------------------------------------------------ 背包 / 箱子工具

    private static int carriedCount(List<ItemStack> carried, Item item) {
        int n = 0;
        for (ItemStack is : carried) {
            if (is != null && is.getItem() == item) {
                n += is.stackSize;
            }
        }
        return n;
    }

    private static void removeCarried(List<ItemStack> carried, Item item, int count) {
        int left = count;
        for (int i = carried.size() - 1; i >= 0 && left > 0; i--) {
            ItemStack is = carried.get(i);
            if (is != null && is.getItem() == item) {
                int take = Math.min(left, is.stackSize);
                is.stackSize -= take;
                left -= take;
                if (is.stackSize <= 0) {
                    carried.remove(i);
                }
            }
        }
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

    private static int countItem(List<IInventory> chests, int blockId) {
        int n = 0;
        for (IInventory inv : chests) {
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                ItemStack is = inv.getStackInSlot(i);
                if (is != null && is.itemID == blockId) {
                    n += is.stackSize;
                }
            }
        }
        return n;
    }

    private static int insertInto(IInventory inv, Item item, int count) {
        int left = count;
        for (int i = 0; i < inv.getSizeInventory() && left > 0; i++) {
            ItemStack is = inv.getStackInSlot(i);
            if (is != null && is.getItem() == item && is.stackSize < is.getMaxStackSize()) {
                int put = Math.min(left, is.getMaxStackSize() - is.stackSize);
                is.stackSize += put;
                left -= put;
            }
        }
        for (int i = 0; i < inv.getSizeInventory() && left > 0; i++) {
            if (inv.getStackInSlot(i) == null) {
                inv.setInventorySlotContents(i, new ItemStack(item, left));
                left = 0;
            }
        }
        return count - left;
    }

    private static int insertSomewhere(List<IInventory> chests, Item item, int count) {
        int left = count;
        for (IInventory inv : chests) {
            left -= insertInto(inv, item, left);
            if (left <= 0) {
                break;
            }
        }
        return count - left;
    }

    private static void insertBlockItem(List<IInventory> chests, int blockId, int count) {
        Item item = Item.itemsList[blockId];
        if (item != null) {
            insertSomewhere(chests, item, count);
        }
    }

    private static boolean takeBlockItem(List<IInventory> chests, int blockId, int count) {
        int left = count;
        for (IInventory inv : chests) {
            for (int i = 0; i < inv.getSizeInventory() && left > 0; i++) {
                ItemStack is = inv.getStackInSlot(i);
                if (is != null && is.itemID == blockId) {
                    int take = Math.min(left, is.stackSize);
                    inv.decrStackSize(i, take);
                    left -= take;
                }
            }
        }
        return left <= 0;
    }

    private static int takeFuel(List<IInventory> chests) {
        int[] fuels = {Item.coal.itemID, Block.planks.blockID, Block.wood.blockID};
        for (int id : fuels) {
            if (takeBlockItem(chests, id, 1)) {
                return id;
            }
        }
        return -1;
    }

    private static void insertIntoFurnace(TileEntityFurnace furnace, int slot, int itemId, int count) {
        Item item = Item.itemsList[itemId];
        if (item != null) {
            furnace.setInventorySlotContents(slot, new ItemStack(item, count));
        }
    }

    private static TileEntityFurnace findFurnace(World w, SimBuilding b) {
        int bx = (int) Math.floor(b.centerX());
        int by = (int) Math.floor(b.centerY());
        int bz = (int) Math.floor(b.centerZ());
        for (int dx = -5; dx <= 5; dx++) {
            for (int dy = -5; dy <= 5; dy++) {
                for (int dz = -5; dz <= 5; dz++) {
                    TileEntity te = w.getBlockTileEntity(bx + dx, by + dy, bz + dz);
                    if (te instanceof TileEntityFurnace) {
                        return (TileEntityFurnace) te;
                    }
                }
            }
        }
        return null;
    }

    private static boolean hasIngredients(List<ItemStack> carried, List<IInventory> chests,
                                          Map<Item, Integer> need) {
        for (Map.Entry<Item, Integer> e : need.entrySet()) {
            if (carriedCount(carried, e.getKey()) + countItem(chests, e.getKey().itemID) < e.getValue()) {
                return false;
            }
        }
        return true;
    }

    private static int countItem(List<IInventory> chests, Item item) {
        int n = 0;
        for (IInventory inv : chests) {
            n += carriedCount(invToList(inv), item);
        }
        return n;
    }

    private static List<ItemStack> invToList(IInventory inv) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack is = inv.getStackInSlot(i);
            if (is != null) {
                out.add(is);
            }
        }
        return out;
    }

    private static void consumeIngredients(List<ItemStack> carried, List<IInventory> chests,
                                           Map<Item, Integer> need) {
        for (Map.Entry<Item, Integer> e : need.entrySet()) {
            int left = e.getValue();
            int fromBag = Math.min(left, carriedCount(carried, e.getKey()));
            removeCarried(carried, e.getKey(), fromBag);
            left -= fromBag;
            for (IInventory inv : chests) {
                for (int i = 0; i < inv.getSizeInventory() && left > 0; i++) {
                    ItemStack is = inv.getStackInSlot(i);
                    if (is != null && is.getItem() == e.getKey()) {
                        int take = Math.min(left, is.stackSize);
                        inv.decrStackSize(i, take);
                        left -= take;
                    }
                }
            }
        }
    }

    /** 运行状态摘要（调试 /sim jobs 用）。 */
    public static List<String> describeAll() {
        List<String> out = new ArrayList<>();
        for (JobState st : STATES.values()) {
            out.add(st.blueprint + " stage=" + st.stage + " status=" + st.status
                    + " carried=" + st.carried.size());
        }
        return out;
    }
}
