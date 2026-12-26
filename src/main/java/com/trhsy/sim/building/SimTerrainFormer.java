package com.trhsy.sim.building;

import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.audio.SimSounds;
import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.npc.SimNpcText;
import com.trhsy.sim.registry.SimBlocks;
import com.trhsy.sim.tileentity.WorkBoxHelper;
import net.minecraft.Block;
import net.minecraft.BlockBreakInfo;
import net.minecraft.EntityItem;
import net.minecraft.IInventory;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 地形规划执行器：忠实移植原版 1.12.2 {@code npcCode/job/JobTerrainFormer.java}
 * 与 {@code npcCode/task/JobTaskTerrain.java}（1028 行）的 9 种地形改造。
 *
 * <h3>原版依据与 MITE 映射</h3>
 * <ul>
 *   <li>{@code JobTaskTerrain.placeBlock():68}：经费门槛 {@code money < 0.02F}，
 *       每完成一格扣 {@code 0.002F}（创造模式免扣免料），节拍
 *       {@code 1000 - 100*skillBuilding} ms，扫描半径 30。</li>
 *   <li>原版方块 SRG 名按 1.12.2 MCP 对照表逐项映射到 MITE：
 *       {@code field_150350_a}=AIR(0)、{@code field_150346_d}=DIRT、{@code field_150349_c}=GRASS、
 *       {@code field_150345_g}=SAPLING、{@code field_150329_H}=TALLGRASS、
 *       {@code field_150327_N}=YELLOW_FLOWER→{@code Block.plantYellow}、
 *       {@code field_150328_O}=RED_FLOWER→{@code Block.plantRed}、
 *       {@code field_150355_j}=WATER→{@code Block.waterStill}、
 *       {@code field_150358_i}=FLOWING_WATER→{@code Block.waterMoving}、
 *       {@code field_150353_l}=LAVA→{@code Block.lavaStill}、
 *       {@code field_150356_k}=FLOWING_LAVA→{@code Block.lavaMoving}、
 *       {@code field_150343_Z}=OBSIDIAN、{@code field_150432_aD}=ICE、
 *       {@code field_150433_aE}=SNOW→{@code Block.blockSnow}、
 *       {@code field_150486_ae}=CHEST、{@code field_150357_h}=BEDROCK、
 *       {@code Items.field_151133_ar}=BUCKET→{@code Item.bucketIronEmpty}、
 *       {@code field_151131_as}=WATER_BUCKET→{@code Item.bucketIronWater}、
 *       {@code field_151129_at}=LAVA_BUCKET→{@code Item.bucketIronLava}。</li>
 *   <li>原版两处客户端/局部计数 bug 也按原版服务端实际表现保留：
 *       类型 6 的落雪分支原版写 {@code world.isRemote}（服务端永不触发）；
 *       类型 9 的 {@code int counter1 = 0; ++counter1 % 4 == 0} 永假（不返雪块）。</li>
 * </ul>
 */
public final class SimTerrainFormer {

    /** 原版 {@code JobTaskTerrain.placeBlock():68} 经费门槛。 */
    private static final float MONEY_GATE = 0.02F;
    /** 原版每操作一格扣 0.002。 */
    private static final float STEP_COST = 0.002F;
    /** 原版扫描半径常量 30。 */
    private static final int SCAN_RADIUS = 30;
    /** 原版 {@code findJobChests(5)} 半径。 */
    private static final int CHEST_RADIUS = 5;

    private static final int AIR = 0;
    private static final int DIRT = Block.dirt.blockID;
    private static final int GRASS = Block.grass.blockID;
    private static final int SAPLING = Block.sapling.blockID;
    private static final int TALLGRASS = Block.tallGrass.blockID;
    private static final int YELLOW_FLOWER = Block.plantYellow.blockID;
    private static final int RED_FLOWER = Block.plantRed.blockID;
    private static final int WATER = Block.waterStill.blockID;
    private static final int FLOWING_WATER = Block.waterMoving.blockID;
    private static final int LAVA = Block.lavaStill.blockID;
    private static final int FLOWING_LAVA = Block.lavaMoving.blockID;
    private static final int OBSIDIAN = Block.obsidian.blockID;
    private static final int ICE = Block.ice.blockID;
    private static final int SNOW = Block.blockSnow.blockID;
    private static final int BEDROCK = Block.bedrock.blockID;
    private static final int CHEST = Block.chest.blockID;
    private static final int CONSTRUCTOR_BOX = SimBlocks.CONSTRUCTOR_BOX.blockID;

    private static final int BUCKET = Item.bucketIronEmpty.itemID;
    private static final int WATER_BUCKET = Item.bucketIronWater.itemID;
    private static final int LAVA_BUCKET = Item.bucketIronLava.itemID;

    /** key=NpcData UUID，value=进行中的地形规划任务。 */
    private static final Map<UUID, TerrainJob> JOBS = new LinkedHashMap<>();

    private static final class TerrainJob {
        final UUID npcId;
        final int type;
        final int boxX;
        final int boxY;
        final int boxZ;
        /** 扫描结果 {x, y, z}，保持原版 HashMap.values() 的 insertion 顺序。 */
        List<int[]> blocks = new ArrayList<>();
        int total = 0;
        int stage = 0;
        /** 原版 JobTaskTerrain.counter（绿化每 5 次调用种 1 棵树）。 */
        int counter = 0;
        long lastActionMs = 0L;
        long lastNoticeMs = 0L;
        String missingBlock = "";
        String status = "";

        TerrainJob(UUID npcId, int type, int boxX, int boxY, int boxZ) {
            this.npcId = npcId;
            this.type = type;
            this.boxX = boxX;
            this.boxY = boxY;
            this.boxZ = boxZ;
        }
    }

    private SimTerrainFormer() {
    }

    /** 切档/重启清空所有地形任务。 */
    public static void reset() {
        JOBS.clear();
    }

    public static boolean hasJob(UUID npcId) {
        return npcId != null && JOBS.containsKey(npcId);
    }

    /**
     * 指派一名在岗市民执行地形规划（原版 {@code PacketSendTerrainType.Handler:63-71}）。
     * 上岗问候语音对齐 {@code JobTerrainFormer.java:54-67}。
     */
    public static void start(World world, NpcData npc, int boxX, int boxY, int boxZ, int type) {
        if (world == null || world.isRemote || npc == null || type < 1 || type > 9) {
            return;
        }
        JOBS.remove(npc.getId());
        TerrainJob job = new TerrainJob(npc.getId(), type, boxX, boxY, boxZ);
        JOBS.put(npc.getId(), job);
        npc.setTerrainTask(type, boxX, boxY, boxZ);
        SimWorldData.markDirty();
        npc.setJobStatus(SimNpcText.TERRA_SCANNING);
        if (com.trhsy.sim.config.SimConfig.folkTalking()) {
            String greet = npc.getGender() == 0 ? SimSounds.IM_READ_M : SimSounds.IM_READ_Y;
            SimSounds.play(world, boxX + 0.5, boxY + 0.5, boxZ + 0.5, greet, 1.0F, 1.0F);
        }
        SimMod.LOGGER.info("[Sim] {} 接受地形规划任务：{}（{}）于 ({},{},{})",
                npc.getFullName(), SimNpcText.TERRAIN_NAMES[type - 1], type, boxX, boxY, boxZ);
    }

    /** 由 {@code SimSaveScheduler.onServerTick} 每 tick 调用。 */
    public static void onTick(World world) {
        if (world == null || world.isRemote) {
            return;
        }
        // 对齐原版 NpcData.java:426-438：读档后从 NBT 恢复未完成的地形规划任务。
        // 只恢复实体已加载的市民，否则下面的「实体为空即清理」分支会立刻把刚恢复的任务清掉。
        if (JOBS.isEmpty()) {
            for (NpcData npc : SimWorldData.npcs().values()) {
                int type = npc.getTerrainType();
                if (type >= 1 && type <= 9 && npc.getWorkBuildingId() != null && !npc.isDead()
                        && npc.getEntity() != null && !npc.getEntity().isDead) {
                    int[] box = npc.getTerrainBox();
                    JOBS.put(npc.getId(), new TerrainJob(npc.getId(), type, box[0], box[1], box[2]));
                }
            }
        }
        if (JOBS.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        // ⚠ placeBlock 内部在任务完成/空扫描/未知类型时会直接 JOBS.remove(npc.getId())，
        // 直接迭代 JOBS.entrySet() 会触发 ConcurrentModificationException 并打断服务端 tick；
        // 改用 key 快照遍历，每轮从 JOBS 现取，已移除的任务直接跳过。
        for (UUID npcId : new ArrayList<>(JOBS.keySet())) {
            TerrainJob job = JOBS.get(npcId);
            if (job == null) {
                continue;
            }
            NpcData npc = SimWorldData.npcs().get(job.npcId);
            if (npc == null || npc.getWorkBuildingId() == null
                    || npc.getEntity() == null || npc.getEntity().isDead) {
                if (npc != null) {
                    npc.clearTerrainTask();
                }
                JOBS.remove(npcId);
                continue;
            }
            try {
                placeBlock(world, npc, job, now);
                npc.setJobStatus(job.status);
            } catch (Exception e) {
                SimMod.LOGGER.warn("[Sim] 地形规划任务 {} 出错：{}", npc.getFullName(), e.toString());
                JOBS.remove(npcId);
            }
        }
    }

    /**
     * 原版 {@code JobTaskTerrain.placeBlock():64-864} 的一次调用。
     * 每次调用最多处理一格（原版由 {@code onUpdate} 每 tick 调一次，节拍由
     * {@code 1000 - 100*skillBuilding} ms 控制）。
     */
    private static void placeBlock(World w, NpcData npc, TerrainJob job, long now) {
        job.missingBlock = "";
        if (SimEconomy.money() < MONEY_GATE) {
            job.status = SimNpcText.NO_MONEY_BUILDER;
            if (now - job.lastNoticeMs > 60000L) {
                job.lastNoticeMs = now;
                SimMod.LOGGER.info("[Sim] {}：{}", npc.getFullName(), SimNpcText.NO_MONEY_BUILDER);
            }
            return;
        }
        boolean creative = SimData.gameMode == 1;
        List<IInventory> chests = WorkBoxHelper.findClosestInventories(
                w, job.boxX, job.boxY, job.boxZ, CHEST_RADIUS);
        int bx = job.boxX;
        int by = job.boxY;
        int bz = job.boxZ;

        switch (job.type) {
            case 1 -> {
                // 填海：控制箱下方一层的水 → 泥土（JobTaskTerrain:82-159）
                if (job.stage == 0) {
                    job.blocks = scanOfType(w, bx, by - 1, bz, new int[]{WATER, FLOWING_WATER},
                            SCAN_RADIUS, false, true, true, false);
                    job.total = job.blocks.size();
                    job.stage = 1;
                }
                if (finishedNothing(w, npc, job)) {
                    return;
                }
                int[] v = job.blocks.get(0);
                progressStatus(job, v);
                boolean missing = true;
                if (!creative) {
                    if (!ready(npc, job, now)) {
                        return;
                    }
                    missing = !takeAny(chests, DIRT);
                    if (missing) {
                        job.status = SimNpcText.TERRA_DIRT;
                        job.missingBlock = "dirt";
                        job.lastActionMs = now;
                        return;
                    }
                    charge();
                }
                w.setBlock(v[0], v[1], v[2], DIRT, 0, 3);
            }
            case 2 -> {
                // 绿化：见天泥土/草 → 每 5 次种 1 棵树苗 + 20% 概率旁侧放花（:160-263）
                if (job.stage == 0) {
                    job.blocks = scanOfType(w, bx, by + 1, bz, new int[]{DIRT, GRASS},
                            SCAN_RADIUS, true, true, false, false);
                    job.total = job.blocks.size();
                    job.stage = 1;
                }
                if (finishedNothing(w, npc, job)) {
                    return;
                }
                int[] v = job.blocks.get(0);
                progressStatus(job, v);
                job.counter++;
                if (job.counter % 5 != 0) {
                    break;
                }
                if (!creative) {
                    if (!takeAny(chests, SAPLING)) {
                        job.counter = 4;
                        job.status = SimNpcText.TERRA_SAPLINGS;
                        job.missingBlock = "sapling";
                        return;
                    }
                    if (!ready(npc, job, now)) {
                        return;
                    }
                    charge();
                }
                if (v[1] < 255) {
                    w.setBlock(v[0], v[1] + 1, v[2], SAPLING, 0, 3);
                    int r = RANDOM.nextInt(10);
                    if (r == 2) {
                        w.setBlock(v[0] + 1, v[1] + 1, v[2], RED_FLOWER, 0, 3);
                    } else if (r == 5) {
                        w.setBlock(v[0] + 1, v[1] + 1, v[2], YELLOW_FLOWER, 0, 3);
                    }
                }
            }
            case 3 -> {
                // 除草：高草/红花/黄花 → 挖掉收掉落（:264-347）
                if (job.stage == 0) {
                    job.blocks = scanOfType(w, bx, by + 1, bz,
                            new int[]{TALLGRASS, RED_FLOWER, YELLOW_FLOWER},
                            SCAN_RADIUS, false, true, false, false);
                    job.total = job.blocks.size();
                    job.stage = 1;
                }
                if (finishedNothing(w, npc, job)) {
                    return;
                }
                int[] v = job.blocks.get(0);
                progressStatus(job, v);
                if (!creative && !ready(npc, job, now)) {
                    return;
                }
                job.lastActionMs = now;
                mineToChest(w, v[0], v[1], v[2], chests);
                if (!creative) {
                    charge();
                }
            }
            case 4 -> {
                // 平整化：清空控制箱周围 30 层内除空气/基岩/建筑盒/箱子外的所有方块（:348-423）
                if (job.stage == 0) {
                    job.blocks = scanOfType(w, bx, by, bz,
                            new int[]{AIR, BEDROCK, CONSTRUCTOR_BOX, CHEST},
                            SCAN_RADIUS, false, false, false, true);
                    job.total = job.blocks.size();
                    job.stage = 1;
                }
                if (finishedNothing(w, npc, job)) {
                    return;
                }
                int[] v = job.blocks.get(0);
                progressStatus(job, v);
                if (!creative && !ready(npc, job, now)) {
                    return;
                }
                job.lastActionMs = now;
                mineToChest(w, v[0], v[1], v[2], chests);
                if (!creative) {
                    charge();
                }
            }
            case 5 -> {
                // 超值套装：空气/草花 → 泥土（:424-502，原版从箱子取任意一件物品）
                if (job.stage == 0) {
                    job.blocks = scanOfType(w, bx, by - 1, bz,
                            new int[]{AIR, TALLGRASS, RED_FLOWER, YELLOW_FLOWER},
                            SCAN_RADIUS, false, true, true, false);
                    job.total = job.blocks.size();
                    job.stage = 1;
                }
                if (finishedNothing(w, npc, job)) {
                    return;
                }
                int[] v = job.blocks.get(0);
                progressStatus(job, v);
                if (!creative) {
                    if (!ready(npc, job, now)) {
                        return;
                    }
                    if (!takeAny(chests, -1)) {
                        job.status = SimNpcText.TERRA_DIRT;
                        job.missingBlock = "dirt";
                        return;
                    }
                    charge();
                }
                w.setBlock(v[0], v[1], v[2], DIRT, 0, 3);
            }
            case 6 -> {
                // 冰川：水 → 冰；原版落雪分支写 world.isRemote，服务端实际只产冰（:503-603）
                if (job.stage == 0) {
                    job.blocks = scanOfType(w, bx, by, bz, new int[]{WATER, FLOWING_WATER},
                            SCAN_RADIUS, true, true, false, false);
                    job.total = job.blocks.size();
                    job.stage = 1;
                }
                if (finishedNothing(w, npc, job)) {
                    return;
                }
                int[] v = job.blocks.get(0);
                progressStatus(job, v);
                if (!creative && !ready(npc, job, now)) {
                    return;
                }
                job.lastActionMs = now;
                int id = w.getBlockId(v[0], v[1], v[2]);
                if (id != AIR && id != TALLGRASS) {
                    if (id != WATER && id != FLOWING_WATER) {
                        break;
                    }
                    w.setBlock(v[0], v[1], v[2], ICE, 0, 3);
                    if (!creative) {
                        charge();
                    }
                } else {
                    int below = w.getBlockId(v[0], v[1] - 1, v[2]);
                    if (below != AIR && below != ICE && below != WATER && below != FLOWING_WATER
                            && below != SNOW && w.isRemote) {
                        // 忠实原版：此处 isRemote 判定使服务端永不落雪
                        w.setBlock(v[0], v[1], v[2], SNOW, 0, 3);
                        if (!creative) {
                            charge();
                        }
                    }
                }
            }
            case 7 -> {
                // 湿润化：熔岩正下方放黑曜石（原版需消耗一桶水，:604-678）
                if (job.stage == 0) {
                    job.blocks = scanOfType(w, bx, by, bz, new int[]{FLOWING_LAVA, LAVA},
                            SCAN_RADIUS, false, false, false, false);
                    job.total = job.blocks.size();
                    job.stage = 1;
                }
                if (finishedNothing(w, npc, job)) {
                    return;
                }
                int[] v = job.blocks.get(0);
                progressStatus(job, v);
                if (creative) {
                    if (v[1] > 0) {
                        w.setBlock(v[0], v[1] - 1, v[2], OBSIDIAN, 0, 3);
                    }
                } else {
                    if (!ready(npc, job, now)) {
                        return;
                    }
                    if (!takeAny(chests, WATER_BUCKET)) {
                        job.status = SimNpcText.TERRA_WATER;
                        job.missingBlock = "water_bucket";
                        return;
                    }
                    charge();
                    if (v[1] > 0) {
                        w.setBlock(v[0], v[1] - 1, v[2], OBSIDIAN, 0, 3);
                    }
                }
            }
            case 8 -> {
                // 收集岩浆：熔岩 → 空桶装岩浆桶入箱（:679-750）
                if (job.stage == 0) {
                    job.blocks = scanOfType(w, bx, by, bz, new int[]{FLOWING_LAVA, LAVA},
                            SCAN_RADIUS, false, true, false, false);
                    job.total = job.blocks.size();
                    job.stage = 1;
                }
                if (finishedNothing(w, npc, job)) {
                    return;
                }
                int[] v = job.blocks.get(0);
                progressStatus(job, v);
                // 原版 :715 先清空该格，再取空桶（缺桶时该格已清空，忠实保留）
                w.setBlock(v[0], v[1], v[2], AIR, 0, 3);
                if (creative) {
                    insertIntoChests(chests, LAVA_BUCKET, 1);
                    break;
                }
                if (!ready(npc, job, now)) {
                    return;
                }
                if (!takeAny(chests, BUCKET)) {
                    job.status = SimNpcText.TERRA_BUCKETS;
                    job.missingBlock = "bucket";
                    return;
                }
                charge();
                insertIntoChests(chests, LAVA_BUCKET, 1);
            }
            case 9 -> {
                // 除雪：雪块 → 草（:751-812；原版局部 counter1 永不为 4 的倍数，不返雪块）
                if (job.stage == 0) {
                    job.blocks = scanOfType(w, bx, by, bz, new int[]{SNOW},
                            SCAN_RADIUS, false, true, false, false);
                    job.total = job.blocks.size();
                    job.stage = 1;
                }
                if (finishedNothing(w, npc, job)) {
                    return;
                }
                int[] v = job.blocks.get(0);
                progressStatus(job, v);
                if (!creative && !ready(npc, job, now)) {
                    return;
                }
                job.lastActionMs = now;
                if (!creative) {
                    charge();
                }
                w.setBlock(v[0], v[1], v[2], GRASS, 0, 3);
            }
            default -> {
                npc.clearTerrainTask();
                JOBS.remove(npc.getId());
                return;
            }
        }

        // 原版 :815-827：移除已处理格，涨 skillBuilding（<10 时 +0.001/floor(skill)），跨级广播
        job.blocks.remove(0);
        int beforeLevel = (int) Math.floor(npc.getSkillBuilding());
        if (npc.getSkillBuilding() < 10.0F && beforeLevel > 0) {
            WorkBoxHelper.growSkill(npc, 2, 0.001F / beforeLevel);
        }
        int afterLevel = (int) Math.floor(npc.getSkillBuilding());
        if (beforeLevel != afterLevel) {
            broadcast(npc.getFullName() + SimNpcText.BUILDER_LEVELLED + afterLevel);
        }
        if (job.blocks.isEmpty()) {
            // 原版 :829-858
            broadcast(npc.getFullName() + SimNpcText.TERRA_HAS_COMPLETED);
            SimSounds.play(w, npc.getEntity().posX, npc.getEntity().posY, npc.getEntity().posZ,
                    SimSounds.CASH, 1.0F, 1.0F);
            npc.fire();
            JOBS.remove(npc.getId());
            job.status = "";
        }
    }

    // ---------------------------------------------------------------- 通用工具

    /** 原版 {@code JobTaskTerrain:866-936} + {:961-1027} 的两个扫描器合二为一。 */
    private static List<int[]> scanOfType(World w, int cx, int cy, int cz, int[] ids,
                                          int distanceLimit, boolean needsToSeeSky,
                                          boolean scanDownwards, boolean oneLayerOnly,
                                          boolean invert) {
        Map<String, int[]> found = new LinkedHashMap<>();
        int layers = oneLayerOnly ? 1 : distanceLimit;
        for (int i = 0; i < layers; i++) {
            int sy = scanDownwards ? cy - i : cy + i;
            // MITE World.getBlockId 对 y<0 / y>=256 直接返回 AIR(0)：不拦会让 invert=true
            // 的平整化把整层越界空气当成可挖方块，随后 setBlockToAir 触发 checkChunksExist 刷屏/异常。
            if (sy < 0 || sy >= 256) {
                continue;
            }
            for (int j = 1; j < distanceLimit; j++) {
                for (int xo = -j; xo <= j; xo++) {
                    for (int zo = -j; zo <= j; zo++) {
                        int sx = cx + xo;
                        int sz = cz + zo;
                        int id = w.getBlockId(sx, sy, sz);
                        boolean match = contains(ids, id);
                        if (invert) {
                            match = !match;
                        }
                        if (match && (!needsToSeeSky || w.getBlockId(sx, sy + 1, sz) == AIR)) {
                            String key = sx + "," + sy + "," + sz;
                            found.putIfAbsent(key, new int[]{sx, sy, sz});
                        }
                    }
                }
            }
        }
        return new ArrayList<>(found.values());
    }

    private static boolean contains(int[] ids, int id) {
        for (int v : ids) {
            if (v == id) {
                return true;
            }
        }
        return false;
    }

    /** 原版 :94-105 等：扫描为空时广播、解雇并结束。 */
    private static boolean finishedNothing(World w, NpcData npc, TerrainJob job) {
        if (job.total != 0) {
            return false;
        }
        job.status = SimNpcText.TERRA_NOTHING;
        broadcast(SimNpcText.TERRA_TERRAFORMED);
        npc.fire();
        JOBS.remove(npc.getId());
        return true;
    }

    /** 原版 :107-121 等进度百分比文案。 */
    private static void progressStatus(TerrainJob job, int[] v) {
        double percent = (job.total - job.blocks.size()) * 100.0D / job.total;
        job.status = SimNpcText.TERRA_TERRAFORMING + "- " + percent + " % " + SimNpcText.TERRA_COMPLETE;
    }

    /** 原版 :132 / :241 / :303 等节拍。 */
    private static boolean ready(NpcData npc, TerrainJob job, long now) {
        long interval = (long) (1000.0F - 100.0F * npc.getSkillBuilding());
        if (now - job.lastActionMs <= interval) {
            return false;
        }
        job.lastActionMs = now;
        return true;
    }

    private static void charge() {
        if (SimData.gameMode != 1) {
            SimEconomy.expense(STEP_COST, "地形规划");
        }
    }

    /** 原版 {@code findJobChests(5)} 取料；id=-1 表示任意物品（类型 5 的原版行为）。 */
    private static boolean takeAny(List<IInventory> chests, int id) {
        for (IInventory inv : chests) {
            for (int i = 0; i < inv.getSizeInventory(); i++) {
                ItemStack is = inv.getStackInSlot(i);
                if (is != null && (id < 0 || is.itemID == id)) {
                    inv.decrStackSize(i, 1);
                    return true;
                }
            }
        }
        return false;
    }

    private static void insertIntoChests(List<IInventory> chests, int id, int count) {
        Item item = Item.itemsList[id];
        if (item == null) {
            return;
        }
        int left = count;
        int max = new ItemStack(item).getMaxStackSize();
        for (IInventory inv : chests) {
            for (int i = 0; i < inv.getSizeInventory() && left > 0; i++) {
                ItemStack is = inv.getStackInSlot(i);
                if (is == null) {
                    int put = Math.min(left, max);
                    inv.setInventorySlotContents(i, new ItemStack(item, put));
                    left -= put;
                } else if (is.itemID == id && is.stackSize < max) {
                    int put = Math.min(left, max - is.stackSize);
                    is.stackSize += put;
                    left -= put;
                }
            }
            if (left <= 0) {
                return;
            }
        }
    }

    /** 原版 {@code translateBlockWhenMined}：走 MITE 方块掉落规则并把 EntityItem 收入附近箱子。 */
    private static void mineToChest(World w, int x, int y, int z, List<IInventory> chests) {
        int id = w.getBlockId(x, y, z);
        if (id == AIR) {
            return;
        }
        Block block = Block.blocksList[id];
        int before = w.loadedEntityList.size();
        if (block != null) {
            block.dropBlockAsEntityItem(new BlockBreakInfo(w, x, y, z));
        }
        for (int i = before; i < w.loadedEntityList.size(); i++) {
            Object e = w.loadedEntityList.get(i);
            if (e instanceof EntityItem ei) {
                ItemStack drop = ei.getEntityItem();
                if (drop != null) {
                    insertIntoChests(chests, drop.itemID, drop.stackSize);
                }
                ei.setDead();
            }
        }
        w.setBlockToAir(x, y, z);
    }

    private static void broadcast(String text) {
        com.trhsy.sim.npc.SimFamilyBroadcaster.broadcast(text);
        SimMod.LOGGER.info("[Sim] {}", text);
    }

    private static final java.util.Random RANDOM = new java.util.Random();
}
