package com.trhsy.sim.building;

import net.minecraft.Block;

/**
 * 建筑落位时的「朝向型方块 meta 修正」（2026-12-19）。
 *
 * <h3>为什么需要它</h3>
 * <p>蓝图来自 1.12.2，图例里的 meta 是<b>蓝图设计朝向</b>（DIR 基准）。原版
 * {@code JobBuilder:410-490} 在落位时对含 {@code facing} 属性的方块按
 * 「玩家朝向 vs 蓝图 DIR」做 rotateY / rotateYCCW / 180 旋转；主树此前
 * {@code BuildingPlacer.build()} / {@code BuildJob.tick()} 一律
 * {@code world.setBlock(..., cell.meta, 3)} 照搬 meta，导致建筑一转向，
 * 床 / 火把 / 梯子 / 门 / 楼梯的朝向全错（截图反馈）。完整方块（木板/石头/玻璃）
 * 的 meta 只是材质色号，看不出问题，所以只有非完整方块暴露了 bug。</p>
 *
 * <h3>编码依据（全部来自反编译源码，不用猜）</h3>
 * <ul>
 *   <li>统一方向索引 F = {0北, 1西, 2南, 3东}，与 {@link BuildingPlacer#FORWARD} 一致，
 *       旋转 k 步 = {@code (F + k) & 3}，k = 玩家朝向 dir − 蓝图 DIR。</li>
 *   <li>楼梯：MITE {@code BlockStairs.getMetadataForPlacement:315-332} = 0东 1西 2南 3北，
 *       bit2(4)=上下翻转；1.12.2 蓝图楼梯 meta 同为 0东 1西 2南 3北（standard4），编码一致。</li>
 *   <li>火把：{@code BlockTorch.getFaceMountedTo:35-47} = 1东 2西 3南 4北 5地面；编码一致。</li>
 *   <li>梯子：{@code BlockLadder.getFaceMountedTo:57-67} = 2北 3南 4西 5东；编码一致。</li>
 *   <li>栅栏门：{@code BlockFenceGate.getDirectionFacingStandard4:60-65} = 0南 1西 2北 3东，
 *       bit2(4)=开；编码一致。</li>
 *   <li>活塞：{@code BlockPistonBase.getDirectionFacing:304-309} = standard6
 *       (0下 1上 2北 3南 4西 5东)；编码一致。</li>
 *   <li>按钮：{@code BlockButton.getFaceMountedTo:57-68} = 1东 2西 3南 4北，bit3(8)=按下；编码一致。</li>
 *   <li>拉杆：{@code BlockLever.getFaceMountedTo:48-62} = 0/7底 1东 2西 3南 4北 5/6顶；编码一致。</li>
 *   <li>活板门：{@code BlockTrapDoor.java:9-11,131-150} = 0北 1南 2西 3东，
 *       bit2(4)=开、bit3(8)=上半（旧注释误写成 bit3=开，2027-01-01 按源码更正）；编码一致。</li>
 *   <li>告示牌：{@code BlockSign.getFaceMountedTo:72-86} = 2北 3南 4西 5东；编码一致。</li>
 *   <li>床：1.12.2 = 0南 1西 2北 3东 + bit3(8)床头；MITE {@code BlockBed.getDirectionFacing:25-32}
 *       = 0北 1东 2南 3西。<b>基准差 180°</b>，需要先 +2 转成 MITE 基准再旋转。</li>
 *   <li>门：1.12.2 = 0东 1南 2西 3北 + bit2(4)开 + bit3(8)上半；
 *       MITE {@code BlockDoor.getMetadataNotes:20-21} = 下半 0西 1北 2东 3南 + bit2(4)开，
 *       上半 bit3(8) + bit0(1)铰链反向。<b>基准差 180°</b>，同样先 +2。</li>
 * </ul>
 *
 * <p>高位标志（床头 +8 / 门上半 +8 / 楼梯翻转 +4 / 栅栏门开 +4 / 按钮按下 +8 /
 * 活板门开 +4、上半 +8）在旋转时按 MITE 实际位定义保留，只处理低位朝向位。</p>
 */
public final class FacingUtil {

    private FacingUtil() {
    }

    /**
     * 按建筑朝向修正一个蓝图方块的 meta。
     *
     * @param block       要放置的方块（决定用哪套编码表）
     * @param blueprintMeta 蓝图图例里的 meta（1.12.2 编码）
     * @param rotationSteps 旋转步数 = (玩家朝向 dir − 蓝图 DIR) &amp; 3（0=不转）
     * @return 修正后的 MITE meta；非朝向型方块原样返回
     */
    public static int rotateMeta(Block block, int blueprintMeta, int rotationSteps) {
        if (block == null || ((rotationSteps & 3) == 0 && !needsBaseConvert(block)
                && !(isTorch(block) && (blueprintMeta < 1 || blueprintMeta > 5)))) {
            return blueprintMeta;
        }
        int k = rotationSteps & 3;

        // 床 / 门：1.12.2 与 MITE 基准差 180°，先转换到 MITE 基准的低位朝向。
        if (block == Block.bed) {
            int head = blueprintMeta & 8;             // bit3 床头
            int f = bedBlueprintToF(blueprintMeta & 3); // → F 索引(0北1西2南3东)
            return head | bedFToMite(f, k);
        }
        if (block == Block.doorWood || block == Block.doorIron) {
            if ((blueprintMeta & 8) != 0) {
                // MITE 门上半：bit3 恒置，bit0=铰链反向；朝向由下方门格决定
                return 8 | (blueprintMeta & 1);
            }
            int open = blueprintMeta & 4;             // bit2 开
            int f = doorBlueprintToF(blueprintMeta & 3);
            return open | doorFToMite(f, k);
        }

        // 楼梯：0东 1西 2南 3北 + bit2 翻转
        if (isStairs(block)) {
            int flip = blueprintMeta & 4;
            int f = stairMetaToF(blueprintMeta & 3);
            return flip | fToStairMeta(rotate(f, k));
        }
        // 火把：1东 2西 3南 4北 5地面；非法 meta(0/6+) 兜底为地面火把
        if (isTorch(block)) {
            if (blueprintMeta == 5 || blueprintMeta < 1 || blueprintMeta > 5) {
                return 5;
            }
            int f = torchMetaToF(blueprintMeta);
            return torchFToMeta(rotate(f, k));
        }
        // 梯子 / 告示牌：2北 3南 4西 5东
        if (block == Block.ladder || block == Block.signWall) {
            if (blueprintMeta < 2 || blueprintMeta > 5) {
                return blueprintMeta;
            }
            int f = ladderMetaToF(blueprintMeta);
            return ladderFToMeta(rotate(f, k));
        }
        // 栅栏门：0南 1西 2北 3东 + bit2 开
        if (block == Block.fenceGate) {
            int open = blueprintMeta & 4;
            int f = standard4MetaToF(blueprintMeta & 3);
            return open | fToStandard4Meta(rotate(f, k));
        }
        // 活塞：standard6 0下 1上 2北 3南 4西 5东（上下不转）
        if (block == Block.pistonBase || block == Block.pistonStickyBase) {
            int low = blueprintMeta & 3;
            if (low <= 1) {
                return blueprintMeta; // 朝上/朝下不转
            }
            int f = pistonMetaToF(blueprintMeta & 7);
            return pistonFToMeta(rotate(f, k));
        }
        // 按钮：1东 2西 3南 4北 + bit3 按下
        if (block == Block.stoneButton || block == Block.woodenButton) {
            int pressed = blueprintMeta & 8;
            int dir = blueprintMeta & 7;
            if (dir < 1 || dir > 4) {
                return blueprintMeta;
            }
            int f = buttonMetaToF(dir);
            return pressed | buttonFToMeta(rotate(f, k));
        }
        // 拉杆：1东 2西 3南 4北（0/7底，5/6顶不转）+ bit3 开
        if (block == Block.lever) {
            int on = blueprintMeta & 8;
            int dir = blueprintMeta & 7;
            if (dir == 0 || dir == 5 || dir == 6 || dir == 7) {
                return blueprintMeta; // 底面/顶面无水平朝向
            }
            int f = buttonMetaToF(dir); // 与按钮同编码
            return on | buttonFToMeta(rotate(f, k));
        }
        // 活板门：0北 1南 2西 3东 + bit2(4)开 + bit3(8)上半
        if (block == Block.trapdoor) {
            int flags = blueprintMeta & 12;
            int f = trapdoorMetaToF(blueprintMeta & 3);
            return flags | trapdoorFToMeta(rotate(f, k));
        }
        return blueprintMeta;
    }

    /**
     * 就地旋转 90°（供建筑管理界面的「转动朝向」按钮用，对齐原版
     * {@code Building.rotateStairs}）。与 {@link #rotateMeta} 的区别：
     * 这里传入的是<b>世界里当前的 MITE meta</b>（不是蓝图 meta），直接解出朝向 +1 步再编码回去。
     *
     * @return 旋转后的 MITE meta；非朝向型方块原样返回
     */
    public static int rotateMetaInPlace(Block block, int meta) {
        return rotateMeta(block, meta, 1, true);
    }

    /** 内部统一实现：blueprintEncoding=true 走蓝图基准（床/门 +180°），false 走 MITE 当前基准。 */
    private static int rotateMeta(Block block, int meta, int rotationSteps, boolean blueprintEncoding) {
        if (block == null) {
            return meta;
        }
        int k = rotationSteps & 3;
        if (k == 0 && !(blueprintEncoding && needsBaseConvert(block))) {
            return meta;
        }

        if (block == Block.bed) {
            int head = meta & 8;
            int f = blueprintEncoding ? bedBlueprintToF(meta & 3) : bedMiteToF(meta & 3);
            return head | bedFToMite(f, k);
        }
        if (block == Block.doorWood || block == Block.doorIron) {
            if ((meta & 8) != 0) {
                // 门上半只含铰链位，朝向由下半决定，原地旋转时原样返回
                return meta;
            }
            int open = meta & 4;
            int f = blueprintEncoding ? doorBlueprintToF(meta & 3) : doorMiteToF(meta & 3);
            return open | doorFToMite(rotate(f, k), 0);
        }
        // 其余方块 1.12.2 与 MITE 编码一致，两套入口共用同一套 decode/encode。
        return rotateMeta(block, meta, k);
    }

    /** MITE 床 meta(0北1东2南3西) → F(0北1西2南3东) */
    private static int bedMiteToF(int m) {
        switch (m) {
            case 0: return 0; // 北
            case 1: return 3; // 东
            case 2: return 2; // 南
            case 3: return 1; // 西
            default: return 0;
        }
    }

    /** MITE 门 meta(0西1北2东3南) → F(0北1西2南3东) */
    private static int doorMiteToF(int m) {
        switch (m) {
            case 0: return 1; // 西
            case 1: return 0; // 北
            case 2: return 3; // 东
            case 3: return 2; // 南
            default: return 0;
        }
    }

    /** 这些方块即使不旋转也需要做基准转换（床/门），不能因 k=0 提前返回。 */
    private static boolean needsBaseConvert(Block b) {
        return b == Block.bed || b == Block.doorWood || b == Block.doorIron;
    }

    /** 旋转 F 索引 k 步（0北1西2南3东，逆时针为正）。 */
    private static int rotate(int f, int k) {
        return (f + k) & 3;
    }

    // ---- 楼梯：MITE meta 0东 1西 2南 3北 ----
    private static boolean isStairs(Block b) {
        return b == Block.stairsWoodOak || b == Block.stairsWoodSpruce
                || b == Block.stairsWoodBirch || b == Block.stairsWoodJungle
                || b == Block.stairsCobblestone || b == Block.stairsBrick
                || b == Block.stairsStoneBrick || b == Block.stairsSandStone
                || b == Block.stairsNetherBrick || b == Block.stairsNetherQuartz;
    }

    /** meta(0东1西2南3北) → F(0北1西2南3东) */
    private static int stairMetaToF(int m) {
        switch (m) {
            case 0: return 3; // 东
            case 1: return 1; // 西
            case 2: return 2; // 南
            case 3: return 0; // 北
            default: return 0;
        }
    }

    private static int fToStairMeta(int f) {
        switch (f) {
            case 0: return 3; // 北
            case 1: return 1; // 西
            case 2: return 2; // 南
            case 3: return 0; // 东
            default: return 0;
        }
    }

    // ---- 火把：1东 2西 3南 4北 ----
    private static boolean isTorch(Block b) {
        return b == Block.torchWood || b == Block.torchRedstoneIdle || b == Block.torchRedstoneActive;
    }

    private static int torchMetaToF(int m) {
        switch (m) {
            case 1: return 3; // 东
            case 2: return 1; // 西
            case 3: return 2; // 南
            case 4: return 0; // 北
            default: return 0;
        }
    }

    private static int torchFToMeta(int f) {
        switch (f) {
            case 0: return 4; // 北
            case 1: return 2; // 西
            case 2: return 3; // 南
            case 3: return 1; // 东
            default: return 4;
        }
    }

    // ---- 梯子/告示牌：2北 3南 4西 5东 ----
    private static int ladderMetaToF(int m) {
        switch (m) {
            case 2: return 0; // 北
            case 3: return 2; // 南
            case 4: return 1; // 西
            case 5: return 3; // 东
            default: return 0;
        }
    }

    private static int ladderFToMeta(int f) {
        switch (f) {
            case 0: return 2; // 北
            case 1: return 4; // 西
            case 2: return 3; // 南
            case 3: return 5; // 东
            default: return 2;
        }
    }

    // ---- standard4：0南 1西 2北 3东（栅栏门）----
    private static int standard4MetaToF(int m) {
        switch (m) {
            case 0: return 2; // 南
            case 1: return 1; // 西
            case 2: return 0; // 北
            case 3: return 3; // 东
            default: return 0;
        }
    }

    private static int fToStandard4Meta(int f) {
        switch (f) {
            case 0: return 2; // 北
            case 1: return 1; // 西
            case 2: return 0; // 南
            case 3: return 3; // 东
            default: return 0;
        }
    }

    // ---- 活塞 standard6：2北 3南 4西 5东 ----
    private static int pistonMetaToF(int m) {
        switch (m) {
            case 2: return 0; // 北
            case 3: return 2; // 南
            case 4: return 1; // 西
            case 5: return 3; // 东
            default: return 0;
        }
    }

    private static int pistonFToMeta(int f) {
        switch (f) {
            case 0: return 2; // 北
            case 1: return 4; // 西
            case 2: return 3; // 南
            case 3: return 5; // 东
            default: return 2;
        }
    }

    // ---- 按钮/拉杆：1东 2西 3南 4北 ----
    private static int buttonMetaToF(int m) {
        switch (m) {
            case 1: return 3; // 东
            case 2: return 1; // 西
            case 3: return 2; // 南
            case 4: return 0; // 北
            default: return 0;
        }
    }

    private static int buttonFToMeta(int f) {
        switch (f) {
            case 0: return 4; // 北
            case 1: return 2; // 西
            case 2: return 3; // 南
            case 3: return 1; // 东
            default: return 4;
        }
    }

    // ---- 活板门：0北 1南 2西 3东 ----
    private static int trapdoorMetaToF(int m) {
        switch (m) {
            case 0: return 0; // 北
            case 1: return 2; // 南
            case 2: return 1; // 西
            case 3: return 3; // 东
            default: return 0;
        }
    }

    private static int trapdoorFToMeta(int f) {
        switch (f) {
            case 0: return 0; // 北
            case 1: return 2; // 西
            case 2: return 1; // 南
            case 3: return 3; // 东
            default: return 0;
        }
    }

    // ---- 床：1.12.2 meta(0南1西2北3东) → F，再旋转 → MITE meta(0北1东2南3西) ----
    private static int bedBlueprintToF(int m) {
        switch (m) {
            case 0: return 2; // 南
            case 1: return 1; // 西
            case 2: return 0; // 北
            case 3: return 3; // 东
            default: return 0;
        }
    }

    private static int bedFToMite(int f, int k) {
        int rf = rotate(f, k);
        // MITE: 0北 1东 2南 3西 → F(0北1西2南3东) 的编码
        switch (rf) {
            case 0: return 0; // 北
            case 1: return 3; // 西
            case 2: return 2; // 南
            case 3: return 1; // 东
            default: return 0;
        }
    }

    // ---- 门：1.12.2 meta(0东1南2西3北) → F，再旋转 → MITE meta(0西1北2东3南) ----
    private static int doorBlueprintToF(int m) {
        switch (m) {
            case 0: return 3; // 东
            case 1: return 2; // 南
            case 2: return 1; // 西
            case 3: return 0; // 北
            default: return 0;
        }
    }

    private static int doorFToMite(int f, int k) {
        int rf = rotate(f, k);
        // MITE: 0西 1北 2东 3南
        switch (rf) {
            case 0: return 1; // 北
            case 1: return 0; // 西
            case 2: return 3; // 南
            case 3: return 2; // 东
            default: return 0;
        }
    }
}
