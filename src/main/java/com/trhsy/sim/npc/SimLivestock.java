package com.trhsy.sim.npc;

import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.tileentity.WorkBoxHelper;
import net.minecraft.AxisAlignedBB;
import net.minecraft.Block;
import net.minecraft.Entity;
import net.minecraft.EntityAnimal;
import net.minecraft.EntityChicken;
import net.minecraft.EntityCow;
import net.minecraft.EntityPig;
import net.minecraft.EntitySheep;
import net.minecraft.IInventory;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 畜牧场职业阶段机（忠实移植原版 1.12.2 {@code JobDairyFarmer} / {@code JobEggFarmer} /
 * {@code JobShepherd} / {@code JobLivestockFarmer} 及其 {@code JobTask} 链）。
 *
 * <h3>原版出处（反编译源码实证）</h3>
 * <ul>
 *   <li>{@code JobTask.begin():35-40}：每进入一个任务扣 {@code folk.hunger -= 0.02}；
 *       {@code JobTask.update():45-48}：任务 {@code deadline} 到时自动进下一阶段。</li>
 *   <li>{@code JobTaskSpawnLivestock.onTaskBegin():28-39}：圈内（±4 / y..y+2）同类动物
 *       {@code < 6} 时补齐到 6，落在控制箱 {@code (x, y+1, z)}，任务时长 5000ms。</li>
 *   <li>{@code JobTaskIdle(200L, "去上班")}：所有畜牧职业首阶段；之后为
 *       {@code "照料 " + livestockName}（奶牛场/鸡蛋农场 180000ms、羊毛场 60000ms、
 *       牧场 5000ms），最终 {@code Idle(-1L)} 常驻照料。</li>
 *   <li>{@code JobTaskHarvestAnimal.harvestTarget():82-93}：奶牛场挤奶
 *       {@code itemBucketMilk} 随机 1..5（{@code randAmount=false}），羊毛场剪毛
 *       {@code wool} 1..6 且 {@code sheep.setSheared(true)}（{@code randAmount=true}），
 *       每目标扣 {@code 0.02 * stackSize}；圈内判定 ±5 / y..y+2，仅成年动物。</li>
 *   <li>{@code JobEggFarmer:61}：{@code JobTaskPlaceInChest(10000L, egg 随机 1..5)}，
 *       不扣钱。</li>
 *   <li>{@code JobTaskButcherAnimal.killTarget():100-137}：屠宰随机 1 只成年动物，
 *       牛→生牛肉 1..4 + 40% 皮革 1..2；鸡→生鸡肉 1..2 + 40% 羽毛同量；
 *       猪→生猪肉 1..4；羊→生羊肉 1..4 + 羊毛 1..2；扣 {@code 0.02 * q}。</li>
 *   <li>{@code Job.java:270-284}：产物入工作箱（附近半径 5 的箱子）。</li>
 * </ul>
 *
 * <h3>主树适配</h3>
 * <p>主树无 Task 队列，用每建筑 {@link RanchState} 的毫秒阶段机等价驱动；
 * MITE 1.6.4 无 {@code EntityRabbit}，按用户决定养兔场不出活体、小麦→生鸡肉
 * 的 FACTORY 配方照常结算（首次有人上岗时广播一次说明）。</p>
 */
public final class SimLivestock {

    /** 圈内目标数量——原版 {@code JobTaskSpawnLivestock:34,38} 的 6 只。 */
    private static final int TARGET_COUNT = 6;

    /** 原版 {@code JobTask.begin:37} 每任务扣 0.02 饥饿。 */
    private static final double HUNGER_PER_TASK = 0.02D;
    /** 原版 {@code JobTaskHarvestAnimal:92} / {@code JobTaskButcherAnimal:108} 每产物扣 0.02 经费。 */
    private static final float COST_PER_ITEM = 0.02F;

    /** 养兔场说明只播一次，按「世界.控制箱坐标」去重，避免每 tick 刷屏。 */
    private static final Set<String> RABBIT_NOTICE_SENT = new HashSet<String>();
    /** 各畜牧建筑的运行阶段。 */
    private static final Map<String, RanchState> STATES = new HashMap<String, RanchState>();
    private static final Random RANDOM = new Random();

    /** 畜牧职业类型（与原版四个 Job 类一一对应）。 */
    private enum Kind {
        DAIRY, EGG, SHEPHERD, COW, PIG, SHEEP, CHICKEN
    }

    private static final class Spec {
        final String blueprint;
        final String jobName;
        final String livestockName;
        final Kind kind;
        final Class<? extends Entity> animal;
        /** 原版相邻两次收获之间的照料时长（ms）。 */
        final long tendMs;
        /** 原版 harvest/butcher 轮数（牧场与羊毛场 3 轮，其余 1 轮）。 */
        final int cycles;
        /** harvest/butcher 的任务 deadline（ms）。 */
        final long workMs;

        Spec(String blueprint, String jobName, String livestockName, Kind kind,
             Class<? extends Entity> animal, long tendMs, int cycles, long workMs) {
            this.blueprint = blueprint;
            this.jobName = jobName;
            this.livestockName = livestockName;
            this.kind = kind;
            this.animal = animal;
            this.tendMs = tendMs;
            this.cycles = cycles;
            this.workMs = workMs;
        }
    }

    private static final Map<String, Spec> SPECS = new HashMap<String, Spec>();

    static {
        // 原版蓝图 JOB= 与 lang 逐条核对（*.txt 第 2 行 + zh_cn.lang Vocation）
        register(new Spec("奶牛场", "牛奶农", "牛", Kind.DAIRY, EntityCow.class, 180000L, 1, 10000L));
        register(new Spec("鸡蛋农场", "鸡蛋农", "鸡", Kind.EGG, EntityChicken.class, 180000L, 1, 10000L));
        register(new Spec("羊毛场", "牧羊人", "羊", Kind.SHEPHERD, EntitySheep.class, 60000L, 3, 10000L));
        register(new Spec("养牛场", "养牛户", "牛", Kind.COW, EntityCow.class, 5000L, 3, 5000L));
        register(new Spec("牧场", "养牛户", "牛", Kind.COW, EntityCow.class, 5000L, 3, 5000L));
        register(new Spec("养猪场", "养猪户", "猪", Kind.PIG, EntityPig.class, 5000L, 3, 5000L));
        register(new Spec("养羊场", "养羊户", "羊", Kind.SHEEP, EntitySheep.class, 5000L, 3, 5000L));
        register(new Spec("养鸡场", "养鸡户", "鸡", Kind.CHICKEN, EntityChicken.class, 5000L, 3, 5000L));
    }

    private static void register(Spec spec) {
        SPECS.put(spec.blueprint, spec);
    }

    /** 每个畜牧建筑的阶段机状态（对应原版 Job 的 livestockFarmerStage/dairyFarmerStage）。 */
    private static final class RanchState {
        int stage = -1;
        int cycle = 0;
        long stageStartMs = 0L;
        String status = "";
    }

    /** 切档 / 重启时清掉阶段与去重集合（旧世界坐标在新档里可能恰好重合）。 */
    public static void reset() {
        RABBIT_NOTICE_SENT.clear();
        STATES.clear();
    }

    /** 服务端每 tick 调用（由 {@code SimSaveScheduler.onServerTick} 转发）。 */
    public static void tickRanches(World world) {
        if (world == null || world.isRemote || !SimData.running) {
            return;
        }
        long now = System.currentTimeMillis();
        Set<String> active = new HashSet<String>();
        for (SimBuilding b : com.trhsy.sim.building.BuildingManager.all()) {
            // 养兔场：MITE 无兔实体，不出活体；有人上岗时播一次说明，收益仍走 FACTORY 配方
            if (isRabbitRanch(b.blueprintName)) {
                if (!SimShop.workersOnDuty(b).isEmpty()) {
                    String key = key(world, b);
                    if (RABBIT_NOTICE_SENT.add(key)) {
                        noticeRabbitRanch(world);
                    }
                }
                continue;
            }
            Spec spec = SPECS.get(stripSuffix(b.blueprintName));
            if (spec == null) {
                continue;
            }
            List<NpcData> onDuty = SimShop.workersOnDuty(b);
            if (onDuty.isEmpty()) {
                continue;
            }
            String key = key(world, b);
            active.add(key);
            RanchState st = STATES.get(key);
            if (st == null) {
                st = new RanchState();
            }
            try {
                tickRanch(world, b, spec, onDuty, st, now);
            } catch (Exception e) {
                SimMod.LOGGER.warn("[Sim] 畜牧场「{}」任务出错: {}", b.blueprintName, e.toString());
            }
            STATES.put(key, st);
        }
        STATES.keySet().retainAll(active);
    }

    private static String key(World world, SimBuilding b) {
        return world.getWorldInfo().getWorldName() + "." + b.controlX + "," + b.controlY + "," + b.controlZ;
    }

    private static String stripSuffix(String name) {
        if (name == null) {
            return "";
        }
        return name.endsWith(".txt") ? name.substring(0, name.length() - 4) : name;
    }

    /** 对应原版各 Job.onUpdate 的 stage 链；阶段切换时扣 0.02 饥饿并刷新在岗工人状态。 */
    private static void tickRanch(World world, SimBuilding b, Spec spec,
                                  List<NpcData> onDuty, RanchState st, long now) {
        if (st.stage == -1) {
            enterStage(onDuty, st, 0, SimNpcText.ARRIVED_AT_WORK, now);
            return;
        }
        long deadline = 0L;
        switch (st.stage) {
            case 0: // 去上班 200ms
                deadline = 200L;
                break;
            case 1: // 繁殖牲畜 5000ms
                deadline = 5000L;
                break;
            case 2: // 照料 5000/60000/180000ms
                deadline = spec.tendMs;
                break;
            case 3: // 挤奶/剪毛/收蛋/屠宰
                deadline = spec.workMs;
                break;
            default:
                return; // 常驻照料
        }
        if (now - st.stageStartMs < deadline) {
            return;
        }
        switch (st.stage) {
            case 0:
                enterStage(onDuty, st, 1, SimNpcText.SPAWNING_LIVESTOCK, now);
                spawnLivestock(world, b, spec);
                return;
            case 1:
                enterStage(onDuty, st, 2, SimNpcText.TENDING + spec.livestockName, now);
                return;
            case 2:
                String workStatus = workStatus(spec);
                enterStage(onDuty, st, 3, workStatus, now);
                doHarvestOrButcher(world, b, spec);
                return;
            case 3:
                if (st.cycle + 1 < spec.cycles) {
                    st.cycle++;
                    enterStage(onDuty, st, 2, SimNpcText.TENDING + spec.livestockName, now);
                } else {
                    enterStage(onDuty, st, 4, SimNpcText.TENDING + spec.livestockName, now);
                }
                return;
            default:
                return;
        }
    }

    private static String workStatus(Spec spec) {
        switch (spec.kind) {
            case DAIRY:
                return SimNpcText.MILKING;
            case SHEPHERD:
                return SimNpcText.SHEARING;
            case COW:
            case PIG:
            case SHEEP:
            case CHICKEN:
                return SimNpcText.BUTCHERING;
            default:
                return SimNpcText.PLACE_IN_CHEST;
        }
    }

    private static void enterStage(List<NpcData> onDuty, RanchState st, int stage,
                                   String status, long now) {
        st.stage = stage;
        st.status = status;
        st.stageStartMs = now;
        // 原版 JobTask.begin:37 每任务扣 0.02 饥饿
        for (NpcData npc : onDuty) {
            npc.setHunger(Math.max(0.0D, npc.getHunger() - HUNGER_PER_TASK));
            npc.setJobStatus(status);
        }
    }

    /** 原版 {@code JobTaskSpawnLivestock.onTaskBegin:28-39}：补到 6 只。 */
    private static void spawnLivestock(World world, SimBuilding b, Spec spec) {
        int have = countInPen(world, b, spec.animal, 4.0D);
        if (have >= TARGET_COUNT) {
            return;
        }
        int spawn = TARGET_COUNT - have;
        for (int i = 0; i < spawn; i++) {
            Entity e = newAnimal(world, spec.animal);
            if (e == null) {
                continue;
            }
            // 原版 :73 落在控制箱 (x, y+1, z)
            e.setLocationAndAngles(b.controlX + 0.5D, b.controlY + 1.0D,
                    b.controlZ + 0.5D, 0.0F, 0.0F);
            world.spawnEntityInWorld(e);
        }
        SimMod.LOGGER.info("[Sim] 畜牧场「{}」补生成 {} 只{}（圈内原 {} 只）",
                b.blueprintName, spawn, spec.animal.getSimpleName(), have);
    }

    /** 原版 {@code JobTaskHarvestAnimal} / {@code JobTaskPlaceInChest} / {@code JobTaskButcherAnimal}。 */
    private static void doHarvestOrButcher(World world, SimBuilding b, Spec spec) {
        List<IInventory> chests = WorkBoxHelper.findClosestInventories(
                world, b.controlX, b.controlY, b.controlZ, 5);
        if (spec.kind == Kind.EGG) {
            // 原版 JobEggFarmer:61 直接放 1..5 鸡蛋，不扣钱
            int qty = RANDOM.nextInt(5) + 1;
            insert(chests, Item.egg, qty);
            return;
        }
        List<EntityAnimal> adults = grownAnimalsInPen(world, b, spec.animal);
        if (adults.isEmpty()) {
            return;
        }
        if (spec.kind == Kind.DAIRY) {
            // 原版 JobTaskHarvestAnimal: 每只成年牛放 produce 份牛奶，每目标扣 0.02 * stackSize
            int stackSize = RANDOM.nextInt(5) + 1;
            for (EntityAnimal animal : adults) {
                insert(chests, com.trhsy.sim.item.SimItems.BUCKET_MILK, stackSize);
                charge(COST_PER_ITEM * stackSize);
            }
            return;
        }
        if (spec.kind == Kind.SHEPHERD) {
            // 原版 JobShepherd:61 剪羊毛（randAmount=true）+ JobTaskHarvestAnimal:85-88 setSheared(true)
            int max = RANDOM.nextInt(6) + 1;
            for (EntityAnimal animal : adults) {
                int qty = RANDOM.nextInt(max + 1);
                if (qty > 0) {
                    insertBlock(chests, Block.cloth.blockID, qty);
                    charge(COST_PER_ITEM * qty);
                }
                if (animal instanceof EntitySheep) {
                    ((EntitySheep) animal).setSheared(true);
                }
            }
            return;
        }
        // 原版 JobTaskButcherAnimal.selectTarget:76-81 随机选 1 只成年动物屠宰
        EntityAnimal target = adults.get(RANDOM.nextInt(adults.size()));
        target.setDead();
        switch (spec.kind) {
            case COW: {
                int q = RANDOM.nextInt(4) + 1;
                insert(chests, Item.beefRaw, q);
                charge(COST_PER_ITEM * q);
                if (RANDOM.nextInt(5) > 2) {
                    insert(chests, Item.leather, RANDOM.nextInt(2) + 1);
                }
                break;
            }
            case CHICKEN: {
                int q = RANDOM.nextInt(2) + 1;
                insert(chests, Item.chickenRaw, q);
                charge(COST_PER_ITEM * q);
                if (RANDOM.nextInt(5) > 2) {
                    insert(chests, Item.feather, q);
                }
                break;
            }
            case PIG: {
                int q = RANDOM.nextInt(4) + 1;
                insert(chests, Item.porkRaw, q);
                charge(COST_PER_ITEM * q);
                break;
            }
            case SHEEP: {
                int q = RANDOM.nextInt(4) + 1;
                insert(chests, Item.lambchopRaw, q);
                insertBlock(chests, Block.cloth.blockID, RANDOM.nextInt(2) + 1);
                charge(COST_PER_ITEM * q);
                break;
            }
            default:
                break;
        }
    }

    private static void charge(float amount) {
        if (amount > 0.0F && SimData.gameMode != 1) {
            SimEconomy.expense(amount, "畜牧场");
        }
    }

    /** 原版 {@code JobTaskSpawnLivestock.getAnimalsInPen} 的 ±4 / y..y+2 AABB。 */
    private static int countInPen(World world, SimBuilding b, Class<? extends Entity> animal, double r) {
        List<Entity> list = world.getEntitiesWithinAABB(animal,
                AxisAlignedBB.getBoundingBoxFromPool(
                        b.controlX - r, b.controlY, b.controlZ - r,
                        b.controlX + r, b.controlY + 2.0D, b.controlZ + r));
        return list == null ? 0 : list.size();
    }

    /** 原版 {@code JobTaskHarvestAnimal.getAnimalsInPen:95-102} 的 ±5 / y..y+2，仅成年。 */
    @SuppressWarnings("unchecked")
    private static List<EntityAnimal> grownAnimalsInPen(World world, SimBuilding b,
                                                        Class<? extends Entity> animal) {
        List<EntityAnimal> result = new ArrayList<EntityAnimal>();
        List<Entity> list = world.getEntitiesWithinAABB(animal,
                AxisAlignedBB.getBoundingBoxFromPool(
                        b.controlX - 5.0D, b.controlY, b.controlZ - 5.0D,
                        b.controlX + 5.0D, b.controlY + 2.0D, b.controlZ + 5.0D));
        if (list == null) {
            return result;
        }
        for (Entity e : list) {
            if (e instanceof EntityAnimal && !((EntityAnimal) e).isChild()) {
                result.add((EntityAnimal) e);
            }
        }
        return result;
    }

    private static boolean isRabbitRanch(String blueprintName) {
        return blueprintName != null && blueprintName.contains("养兔");
    }

    /** 向在线玩家广播一次养兔场说明（收益照常，只是 MITE 没兔子）。 */
    private static void noticeRabbitRanch(World world) {
        String msg = "§6[模拟城市] §f孩子们，MITE 没有兔子 §c[悲] §7——养兔场不出活体，小麦照常换算成鸡肉收益。";
        if (world.playerEntities != null) {
            for (Object o : world.playerEntities) {
                if (o instanceof net.minecraft.EntityPlayer) {
                    ((net.minecraft.EntityPlayer) o).addChatMessage(msg);
                }
            }
        }
        SimMod.LOGGER.info("[Sim] 养兔场说明：MITE 无 EntityRabbit，不出活体，收益走 FACTORY 配方。");
    }

    private static Entity newAnimal(World world, Class<? extends Entity> cls) {
        if (cls == EntityCow.class) {
            return new EntityCow(world);
        }
        if (cls == EntityPig.class) {
            return new EntityPig(world);
        }
        if (cls == EntitySheep.class) {
            return new EntitySheep(world);
        }
        if (cls == EntityChicken.class) {
            return new EntityChicken(world);
        }
        return null;
    }

    /** 与原版 {@code Job.placeInJobChest:270-340} 等价：塞进附近箱子，堆满则丢弃多余部分。 */
    private static void insert(List<IInventory> chests, Item item, int count) {
        if (item == null || count <= 0) {
            return;
        }
        int left = count;
        int itemMax = new ItemStack(item).getMaxStackSize();
        for (IInventory inv : chests) {
            int max = Math.min(itemMax, inv.getInventoryStackLimit());
            for (int i = 0; i < inv.getSizeInventory() && left > 0; i++) {
                ItemStack is = inv.getStackInSlot(i);
                if (is == null) {
                    int put = Math.min(left, max);
                    inv.setInventorySlotContents(i, new ItemStack(item, put));
                    left -= put;
                } else if (is.itemID == item.itemID && is.stackSize < max) {
                    int put = Math.min(left, max - is.stackSize);
                    is.stackSize += put;
                    left -= put;
                }
            }
            if (left <= 0) {
                break;
            }
        }
    }

    private static void insertBlock(List<IInventory> chests, int blockId, int count) {
        insert(chests, Item.itemsList[blockId], count);
    }
}
