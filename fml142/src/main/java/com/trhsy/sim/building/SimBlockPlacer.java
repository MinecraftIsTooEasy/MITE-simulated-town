package com.trhsy.sim.building;

import com.trhsy.sim.registry.SimBlocks;
import net.minecraft.Block;
import net.minecraft.BlockBed;
import net.minecraft.BlockMounted;
import net.minecraft.World;

/**
 * 建筑蓝图落块器（三端共用：顺序依赖 + 朝向修正 + 邻块合法性 + 双格伴侣原子放置）。
 *
 * <h3>根因（2027-01-01 实机「梅斯公主大城堡」截图复现）</h3>
 * <p>旧实现 {@code BuildingPlacer.build()} / {@code BuildJob.tick()} 按
 * {@code y → gz → gx} 线性顺序逐格 {@code world.setBlock(wx,wy,wz,id,meta,3)}。
 * MITE 1.6.4 中 {@code Block.isLegalAt}（见 R196 反编译
 * {@code Block.java:2211}、{@code BlockMounted.java:66-69}、{@code BlockBed.java:141-146}、
 * {@code BlockDoor.java:240-245}）在每次邻居变更与方块 tick 都会执行：
 * 不合法时 {@code Block.onNotLegal}（{@code Block.java:1780-1787}）直接
 * {@code dropBlockAsEntityItem} + {@code setBlockToAir}——<b>静默掉落成地上物品，日志无 ERROR</b>。</p>
 * <ul>
 *   <li>挂墙火把 / 梯子 / 活板门 / 按钮 / 拉杆 / 告示牌（均继承 {@link BlockMounted}）：
 *       支撑墙、地板或门框尚未放好时先放了挂载方块 → 数 tick 后掉落。</li>
 *   <li>床（{@link BlockBed}）、木门 / 铁门：伴侣格（床头 / 门上半）未写入，
 *       且 {@code isLegalAt} 还要求门后方有实心平面 → 单格写入即掉落。</li>
 *   <li>仙人掌 / 甘蔗 / 作物 / 花 / 雪 / 铁轨：依赖下方支撑，顺序颠倒即掉落。</li>
 *   <li>朝向：蓝图 meta 是 1.12.2 编码，必须经 {@link FacingUtil#rotateMeta} 转成 MITE 编码，
 *       旧 fml142 端甚至完全没做旋转。</li>
 * </ul>
 *
 * <h3>修复策略（不新增网络通道、不改存档 schema）</h3>
 * <ol>
 *   <li>{@link #placementOrder(Blueprint)} 按依赖阶段稳定排序，<b>不改动</b> {@code bp.cells}
 *       与线性索引语义，只输出一份访问顺序；{@code BuildJob.nextIndex} 仍是游标，旧档兼容。</li>
 *   <li>每个格子写入前检查 {@code block.isLegalAt(world, x, y, z, meta)}：
 *       挂载方块优先保持蓝图朝向，不合法则自适应到其它可挂载面（火把优先地面 meta 5），
 *       仍无合法面则跳过——<b>宁可少放一格，绝不让它变成掉落物</b>。</li>
 *   <li>床 / 门用 MITE 内建 {@code Block.is_being_placed} 标志把伴侣两格包在一次原子写入中，
 *       绕过「伴侣尚未存在」的中间态检查，同时保留门框与下方支撑校验。</li>
 * </ol>
 */
public final class SimBlockPlacer {

    /** 阶段 0：空气 / 气体 / 普通实体方块（地板、墙、平台、门框、支撑柱）。 */
    private static final int STAGE_BASE = 0;
    /** 阶段 1：依赖下方平面的植物 / 作物 / 铁轨 / 雪层。 */
    private static final int STAGE_SUPPORT = 1;
    /** 阶段 2：双格伴侣方块（床、木门、铁门）；此时门框与地板已就位。 */
    private static final int STAGE_PARTNER = 2;
    /** 阶段 3：挂载型方块（火把、梯子、活板门、按钮、拉杆、告示牌、红石火把等）。 */
    private static final int STAGE_MOUNTED = 3;

    private SimBlockPlacer() {
    }

    /** 是否为需要成对原子放置的双格方块。 */
    public static boolean isPartnerBlock(Block b) {
        return b == Block.bed || b == Block.doorWood || b == Block.doorIron;
    }

    private static int stageOf(Block b) {
        if (b == null || b == SimBlocks.SPECIAL || b == SimBlocks.CONTROL_BOX) {
            return STAGE_BASE;
        }
        if (b instanceof BlockMounted) {
            return STAGE_MOUNTED;
        }
        if (isPartnerBlock(b)) {
            return STAGE_PARTNER;
        }
        if (b == Block.cactus || b == Block.reed || b == Block.crops
                || b == Block.plantRed || b == Block.plantYellow
                || b == Block.mushroomBrown || b == Block.mushroomRed
                || b == Block.snow || b == Block.sapling
                || b == Block.pumpkinStem || b == Block.melonStem
                || b == Block.deadBush || b == Block.tallGrass
                || b == Block.rail || b == Block.railPowered || b == Block.railDetector
                || b == Block.vine || b == Block.flowerPot || b == Block.cake) {
            return STAGE_SUPPORT;
        }
        return STAGE_BASE;
    }

    /**
     * 生成「按依赖排序」的蓝图格子访问顺序。
     *
     * <p>稳定排序：同阶段内保持原索引升序（原索引按 y 递增，因此下层先于上层）。
     * 返回数组长度恒等于 {@code bp.cells.length}，每个索引出现且仅出现一次。</p>
     */
    public static int[] placementOrder(Blueprint bp) {
        int n = bp.cells == null ? 0 : bp.cells.length;
        int[] order = new int[n];
        if (n == 0) {
            return order;
        }
        int[] count = new int[4];
        int[] stage = new int[n];
        for (int i = 0; i < n; i++) {
            Blueprint.Cell c = bp.cells[i];
            int s = stageOf(c == null ? null : c.block);
            stage[i] = s;
            count[s]++;
        }
        int[] cursor = new int[4];
        cursor[1] = count[0];
        cursor[2] = cursor[1] + count[1];
        cursor[3] = cursor[2] + count[2];
        for (int i = 0; i < n; i++) {
            order[cursor[stage[i]]++] = i;
        }
        return order;
    }

    /**
     * 按建筑朝向解出一个蓝图格子的世界坐标与修正后的 meta。
     *
     * @return 规范化后的 MITE meta；无法合法放置时返回 {@code -1}
     */
    public static int resolveMeta(Block b, int blueprintMeta, int rotationSteps,
                                  World world, int wx, int wy, int wz) {
        int meta = FacingUtil.rotateMeta(b, blueprintMeta, rotationSteps);
        // 火把 meta=0 在 1.12.2 蓝图中偶有出现，MITE BlockTorch.isValidMetadata 仅接受 1..5，
        // meta 0 会触发 getFaceMountedTo 的 setErrorMessage，兜底为地面火把 5。
        if ((b == Block.torchWood || b == Block.torchRedstoneIdle || b == Block.torchRedstoneActive)
                && (meta < 1 || meta > 5)) {
            meta = 5;
        }
        if (b.isLegalAt(world, wx, wy, wz, meta)) {
            return meta;
        }
        // 挂载方块：蓝图朝向在当前邻块下不可挂载时，自适应到其它合法面。
        // 绝不写非法 meta，避免 onNotLegal 掉落成地上物品。
        if (b instanceof BlockMounted) {
            int[] candidates = mountCandidates(b, meta);
            for (int cand : candidates) {
                if (cand != meta && b.isLegalAt(world, wx, wy, wz, cand)) {
                    return cand;
                }
            }
            return -1;
        }
        return -1;
    }

    /** 挂载方块的候选 meta（保持高位标志，优先地面/水平面，再试四侧）。 */
    private static int[] mountCandidates(Block b, int meta) {
        int flags = meta & ~7;
        if (b == Block.torchWood || b == Block.torchRedstoneIdle || b == Block.torchRedstoneActive) {
            return new int[]{5, 4, 3, 2, 1};
        }
        if (b == Block.ladder || b == Block.signWall) {
            return new int[]{2, 3, 4, 5};
        }
        if (b == Block.trapdoor) {
            return new int[]{flags | 0, flags | 1, flags | 2, flags | 3};
        }
        if (b == Block.stoneButton || b == Block.woodenButton || b == Block.lever) {
            return new int[]{flags | 1, flags | 2, flags | 3, flags | 4, flags | 5, flags | 6, flags | 7};
        }
        return new int[0];
    }

    /**
     * 原子放置一个蓝图格子（床 / 门的伴侣两格一起写，挂载方块先做合法性校验）。
     *
     * <p>坐标公式与 {@link BuildingPlacer} / {@link BuildJob} 完全一致：
     * {@code wx = baseX + x*f[0] + z*r[0]}, {@code wy = baseY + y},
     * {@code wz = baseZ + x*f[1] + z*r[1]}。</p>
     *
     * @return 是否实际写入了至少一格（false = 跳过，不产生掉落物）
     */
    public static boolean placeCell(World world, Blueprint bp, int idx, int dir,
                                    int baseX, int baseY, int baseZ, int[] f, int[] r) {
        if (bp == null || bp.cells == null || idx < 0 || idx >= bp.cells.length || world == null) {
            return false;
        }
        Blueprint.Cell cell = bp.cells[idx];
        if (cell == null || cell.block == null || cell.block == SimBlocks.SPECIAL
                || cell.block == SimBlocks.CONTROL_BOX) {
            return false;
        }
        int floor = bp.length * bp.width;
        int y = idx / floor;
        int rem = idx % floor;
        int z = rem / bp.length;
        int x = rem % bp.length;

        int wx = baseX + x * f[0] + z * r[0];
        int wy = baseY + y;
        int wz = baseZ + x * f[1] + z * r[1];
        int rotation = (dir - bp.direction) & 3;
        Block b = cell.block;

        if (b == Block.bed) {
            return placeBed(world, bp, cell.meta, rotation, wx, wy, wz);
        }
        if (b == Block.doorWood || b == Block.doorIron) {
            return placeDoor(world, b, bp, cell.meta, rotation, wx, wy, wz);
        }

        int meta = resolveMeta(b, cell.meta, rotation, world, wx, wy, wz);
        if (meta < 0) {
            return false;
        }
        world.setBlock(wx, wy, wz, b.blockID, meta, 3);
        return true;
    }

    /** 床：脚 + 头按 MITE footBlockToHeadBlockMap 成对写入，绕开伴侣中间态。 */
    private static boolean placeBed(World world, Blueprint bp, int bpMeta, int rotation,
                                    int wx, int wy, int wz) {
        int meta = FacingUtil.rotateMeta(Block.bed, bpMeta, rotation);
        boolean head = (meta & 8) != 0;
        int direction = meta & 3;
        int[] off = BlockBed.footBlockToHeadBlockMap[direction];
        int px = head ? wx - off[0] : wx + off[0];
        int py = wy;
        int pz = head ? wz - off[1] : wz + off[1];
        int footMeta = direction;
        int headMeta = direction | 8;
        int metaAtW = head ? headMeta : footMeta;
        int metaAtP = head ? footMeta : headMeta;

        boolean saved = Block.bed.is_being_placed;
        try {
            Block.bed.is_being_placed = true;
            // 保留下方的 isLegalOn 校验（床必须有平坦实心底面），只跳过伴侣存在检查。
            if (!Block.bed.isLegalAt(world, wx, wy, wz, metaAtW)
                    || !Block.bed.isLegalAt(world, px, py, pz, metaAtP)) {
                return false;
            }
            world.setBlock(wx, wy, wz, Block.bed.blockID, metaAtW, 3);
            world.setBlock(px, py, pz, Block.bed.blockID, metaAtP, 3);
            return true;
        } finally {
            Block.bed.is_being_placed = saved;
        }
    }

    /** 门：下格 + 上格成对写入，并保留门框实心平面校验。 */
    private static boolean placeDoor(World world, Block door, Blueprint bp, int bpMeta, int rotation,
                                     int wx, int wy, int wz) {
        boolean upper = (bpMeta & 8) != 0;
        int dy = upper ? -1 : 1;
        int px = wx, py = wy + dy, pz = wz;
        // 由本格的蓝图 meta 反推下格的蓝图 meta（上半的 bit4 是 1.12.2 开门位，MITE 上半忽略）
        int lowerBpMeta = upper ? (bpMeta & 3) : bpMeta;
        int lowerMiteMeta = FacingUtil.rotateMeta(door, lowerBpMeta, rotation);
        int hinge = (bpMeta & 1) != 0 ? 1 : 0;
        int lowerMeta = lowerMiteMeta;
        int upperMeta = 8 | hinge;
        int metaAtW = upper ? upperMeta : lowerMeta;
        int metaAtP = upper ? lowerMeta : upperMeta;

        if (py < 0 || py >= 256) {
            return false;
        }
        boolean saved = door.is_being_placed;
        try {
            door.is_being_placed = true;
            if (!door.isLegalAt(world, wx, wy, wz, metaAtW)
                    || !door.isLegalAt(world, px, py, pz, metaAtP)) {
                return false;
            }
            world.setBlock(wx, wy, wz, door.blockID, metaAtW, 3);
            world.setBlock(px, py, pz, door.blockID, metaAtP, 3);
            return true;
        } finally {
            door.is_being_placed = saved;
        }
    }
}
