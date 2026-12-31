package com.trhsy.sim.block;

import java.lang.reflect.Field;
import java.util.Random;
import net.minecraft.Block;
import net.minecraft.BlockBreakInfo;
import net.minecraft.BlockFluid;
import net.minecraft.Icon;
import net.minecraft.IconRegister;
import net.minecraft.Material;
import net.minecraft.World;

/**
 * 牛奶流动方块 —— 逐行对齐 MITE 1.6.4 {@code BlockFlowing}（{@code Block.waterMoving}）的水分支。
 *
 * <p><b>为什么是两个方块</b>：MITE 的水由 {@code waterMoving}(id 8, BlockFlowing) 与
 * {@code waterStill}(id 9, BlockStationary) 成对组成，前者 {@code updateFlow()} 写死
 * {@code setBlock(x, y, z, blockID + 1, meta, 2)} 转静止态，后者 {@code setNotStationary()}
 * 写死 {@code blockID - 1} 转回流动态并重新调度。所以 {@code SimBlocks.MILK} 的 id 必须
 * 恰好比 {@link BlockMilkStill} 小 1（{@code IdUtil.getNextBlockID()} 递减，故 SimBlocks 里
 * 先分配静止态 {@link SimBlocks#MILK_STILL}、再分配流动态 {@link SimBlocks#MILK}）。</p>
 *
 * <p><b>meta 语义</b>（同 MITE 水）：{@code 0} 满/源，{@code 1..7} 水平衰减（数值越大越薄），
 * {@code >= 8} 下落液柱（{@code 8} 为满柱）。</p>
 *
 * <p><b>与水一致的机制</b>：
 * <ul>
 *   <li>tick 率 5（{@code BlockFluid.tickRate} 对 {@code Material.milk} 原本返回 0，由
 *       {@code mixin/BlockFluidMixin} 改为 5，与水同速）。</li>
 *   <li>自由下落（{@code handleFreefall}）：下方为空气、上方非牛奶、四邻无静止奶、16 格内有玩家时，
 *       本格清空、下方放流动奶 meta 0，并 8 tick 后由 {@code scheduleBlockChange} 降为 meta 1
 *       ——「源头下方无支撑时，源头下落并变成普通流动液体」。</li>
 *   <li>meta>0 时按四邻最小衰减重算：{@code newDecay = min + 1}，无源（min<0）或 >=8 时清空；
 *       相邻源 >=2 且下方有支撑（实心或下方同材质 meta 0）时合并为源（meta 0）。</li>
 *   <li>向下优先（{@code decay + 8}），被挡住时才按 {@code getOptimalFlowDirections} 的最优路径
 *       向四周扩散 {@code decay + 1}（>=8 不再扩散）；灌入前对草/花等可置换方块调用
 *       {@code dropBlockAsEntityItem(BlockBreakInfo.setFlooded)}。</li>
 * </ul></p>
 *
 * <p><b>唯一的平台保护</b>：MITE 的 {@code World.getBlockId} 对 y&lt;0 / y&gt;=256 返回 0（空气），
 * 若在 y=0 继续向下调度会触发 {@code WorldServer.tickUpdates} 刷 {@code checkChunksExist: got here}；
 * 这里对向下流动与调度加 {@code y > 0} / 高度范围守卫，水平扩散逻辑不变。</p>
 */
public class BlockMilk extends BlockFluid {

    int numAdjacentSources;
    boolean[] isOptimalFlowDirection = new boolean[4];
    int[] flowCost = new int[4];

    public BlockMilk(int id) {
        super(id, Material.milk);
        this.setHardness(100.0F);
        this.setLightOpacity(3);
        this.disableStats();
        this.setUnlocalizedName("fluidMilk");
        // 贴图仍走 sim:fluid/milk_still；实际渲染由 BlockFluidMixin.getFlowDirection 返回 -1000
        this.setTextureName("sim:fluid/milk_still");
    }

    /**
     * 父类 {@link BlockFluid#registerIcons(IconRegister)} 按 {@code material == lava} 二选一，
     * 将 {@code water_still}/{@code water_flow} 写入私有 {@code theIcon} 数组；
     * 这里替换为牛奶贴图，使 final {@code getIcon(side, meta)} 直接返回牛奶图标。
     */
    @Override
    public void registerIcons(IconRegister register) {
        super.registerIcons(register);
        Icon still = register.registerIcon("sim:fluid/milk_still");
        Icon flow = register.registerIcon("sim:fluid/milk_flow");
        try {
            Field field = BlockFluid.class.getDeclaredField("theIcon");
            field.setAccessible(true);
            field.set(this, new Icon[]{still, flow});
        } catch (Throwable ignored) {
            // 反射不可用时保留父类水贴图，至少不会崩溃；MITE 1.6.4 映射实测可读可写。
        }
    }

    /** 同 MITE {@code BlockFlowing.updateFlow}：流动奶转为静止奶（id+1），保留 meta。 */
    private void updateFlow(World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        world.setBlock(x, y, z, this.blockID + 1, meta, 2);
    }

    /** 同 MITE {@code BlockFlowing.hasStationaryPeerNeighbor}：四邻是否有静止奶（id+1）。 */
    private boolean hasStationaryPeerNeighbor(World world, int x, int y, int z) {
        if (world.getBlockId(x - 1, y, z) == this.blockID + 1) {
            return true;
        } else if (world.getBlockId(x + 1, y, z) == this.blockID + 1) {
            return true;
        } else {
            return world.getBlockId(x, y, z - 1) == this.blockID + 1
                    ? true : world.getBlockId(x, y, z + 1) == this.blockID + 1;
        }
    }

    /**
     * 同 MITE {@code BlockFlowing.handleFreefall}（水分支）：源头/液柱下方是空气时整体下落，
     * 落点先放 meta 0，8 tick 后经 {@code scheduleBlockChange} 降为 meta 1 流动液体。
     */
    private boolean handleFreefall(World world, int x, int y, int z) {
        if (y > 0
                && world.getDistanceSqToNearestPlayer(x, z) < 256.0
                && world.isAirBlock(x, y - 1, z)
                && world.getBlockMaterial(x, y + 1, z) != this.blockMaterial
                && !this.hasStationaryPeerNeighbor(world, x, y, z)) {
            world.setBlock(x, y, z, 0, 0, 2);
            world.setBlock(x, y - 1, z, this.blockID);
            // 水：scheduleBlockChange(x, y, z, blockID+1(=waterStill), waterMoving, 1, 8)
            world.scheduleBlockChange(x, y - 1, z, this.blockID + 1, this.blockID, 1, 8);
            return true;
        }
        return false;
    }

    @Override
    public boolean updateTick(World world, int x, int y, int z, Random rand) {
        if (y < 0 || y >= 256 || world.getBlockId(x, y, z) != this.blockID) {
            return false;
        }
        if (this.handleFreefall(world, x, y, z)) {
            return true;
        }
        boolean changed_state = false;
        int decay = this.getFlowDecay(world, x, y, z);
        int flowStep = 1; // 水：每格衰减 +1（熔岩才是 +2）
        int tickRate = this.tickRate(world);
        if (decay > 0) {
            int minDecay = -100;
            this.numAdjacentSources = 0;
            minDecay = this.getSmallestFlowDecay(world, x - 1, y, z, minDecay);
            minDecay = this.getSmallestFlowDecay(world, x + 1, y, z, minDecay);
            minDecay = this.getSmallestFlowDecay(world, x, y, z - 1, minDecay);
            minDecay = this.getSmallestFlowDecay(world, x, y, z + 1, minDecay);
            int newDecay = minDecay + flowStep;
            if (newDecay >= 8 || minDecay < 0) {
                newDecay = -1;
            }
            if (this.getFlowDecay(world, x, y + 1, z) >= 0) {
                int above = this.getFlowDecay(world, x, y + 1, z);
                newDecay = above >= 8 ? above : above + 8;
            }
            if (this.numAdjacentSources >= 2) {
                // 与 MITE 水一致：两个相邻源且下方有支撑（实心或下方同材质源）时合并成源
                Material below = y > 0 ? world.getBlockMaterial(x, y - 1, z) : null;
                if (below != null && below.isSolid()) {
                    newDecay = 0;
                } else if (below == this.blockMaterial
                        && world.getBlockMetadata(x, y - 1, z) == 0) {
                    newDecay = 0;
                }
            }
            if (newDecay == decay) {
                this.updateFlow(world, x, y, z);
                changed_state = true;
            } else {
                decay = newDecay;
                if (newDecay < 0) {
                    world.setBlockToAir(x, y, z);
                } else {
                    world.setBlockMetadataWithNotify(x, y, z, newDecay, 2);
                    world.scheduleBlockUpdate(x, y, z, this.blockID, tickRate);
                    world.notifyBlocksOfNeighborChange(x, y, z, this.blockID);
                }
                changed_state = true;
            }
        } else {
            this.updateFlow(world, x, y, z);
            changed_state = true;
        }

        if (y > 0 && this.liquidCanDisplaceBlock(world, x, y - 1, z)) {
            if (decay >= 8) {
                this.flowIntoBlock(world, x, y - 1, z, decay);
            } else {
                this.flowIntoBlock(world, x, y - 1, z, decay + 8);
            }
        } else if (decay >= 0 && (decay == 0 || y <= 0 || world.doesBlockBlockFluids(x, y - 1, z))) {
            boolean[] dirs = this.getOptimalFlowDirections(world, x, y, z);
            int next = decay + flowStep;
            if (decay >= 8) {
                next = 1;
            }
            if (next >= 8) {
                return changed_state;
            }
            if (dirs[0]) {
                this.flowIntoBlock(world, x - 1, y, z, next);
            }
            if (dirs[1]) {
                this.flowIntoBlock(world, x + 1, y, z, next);
            }
            if (dirs[2]) {
                this.flowIntoBlock(world, x, y, z - 1, next);
            }
            if (dirs[3]) {
                this.flowIntoBlock(world, x, y, z + 1, next);
            }
        }
        return changed_state;
    }

    /** 同 MITE {@code BlockFlowing.flowIntoBlock}（水分支：冲掉可置换方块并放入流动奶）。 */
    private void flowIntoBlock(World world, int x, int y, int z, int meta) {
        if (y < 0 || y >= 256) {
            return;
        }
        if (this.liquidCanDisplaceBlock(world, x, y, z)) {
            int id = world.getBlockId(x, y, z);
            if (id > 0) {
                Block block = Block.blocksList[id];
                block.dropBlockAsEntityItem(new BlockBreakInfo(world, x, y, z).setFlooded(this));
            }
            world.setBlock(x, y, z, this.blockID, meta, 3);
        }
    }

    /** 同 MITE {@code BlockFlowing.calculateFlowCost}：沿可扩散方向找最近的下落口的成本。 */
    private int calculateFlowCost(World world, int x, int y, int z, int cost, int fromDir) {
        int best = 1000;
        for (int dir = 0; dir < 4; dir++) {
            if ((dir == 0 && fromDir == 1) || (dir == 1 && fromDir == 0)
                    || (dir == 2 && fromDir == 3) || (dir == 3 && fromDir == 2)) {
                continue;
            }
            int nx = x;
            int nz = z;
            if (dir == 0) {
                nx = x - 1;
            } else if (dir == 1) {
                nx = x + 1;
            } else if (dir == 2) {
                nz = z - 1;
            } else {
                nz = z + 1;
            }
            if (!world.doesBlockBlockFluids(nx, y, nz)
                    && (world.getBlockMaterial(nx, y, nz) != this.blockMaterial
                    || world.getBlockMetadata(nx, y, nz) != 0)) {
                if (y <= 0 || !world.doesBlockBlockFluids(nx, y - 1, nz)) {
                    return cost;
                }
                if (cost < 4) {
                    int sub = this.calculateFlowCost(world, nx, y, nz, cost + 1, dir);
                    if (sub < best) {
                        best = sub;
                    }
                }
            }
        }
        return best;
    }

    /** 同 MITE {@code BlockFlowing.getOptimalFlowDirections}：选扩散成本最低的方向。 */
    private boolean[] getOptimalFlowDirections(World world, int x, int y, int z) {
        for (int dir = 0; dir < 4; dir++) {
            this.flowCost[dir] = 1000;
            int nx = x;
            int nz = z;
            if (dir == 0) {
                nx = x - 1;
            } else if (dir == 1) {
                nx = x + 1;
            } else if (dir == 2) {
                nz = z - 1;
            } else {
                nz = z + 1;
            }
            if (!world.doesBlockBlockFluids(nx, y, nz)
                    && (world.getBlockMaterial(nx, y, nz) != this.blockMaterial
                    || world.getBlockMetadata(nx, y, nz) != 0)) {
                if (y > 0 && world.doesBlockBlockFluids(nx, y - 1, nz)) {
                    this.flowCost[dir] = this.calculateFlowCost(world, nx, y, nz, 1, dir);
                } else {
                    this.flowCost[dir] = 0;
                }
            }
        }
        int minCost = this.flowCost[0];
        for (int dir = 1; dir < 4; dir++) {
            if (this.flowCost[dir] < minCost) {
                minCost = this.flowCost[dir];
            }
        }
        for (int dir = 0; dir < 4; dir++) {
            this.isOptimalFlowDirection[dir] = this.flowCost[dir] == minCost;
        }
        return this.isOptimalFlowDirection;
    }

    /**
     * 同 MITE {@code BlockFlowing.getSmallestFlowDecay}：返回四邻最小衰减，
     * 同时统计相邻源个数（meta 0），meta >= 8 下落柱视为 0。
     */
    protected int getSmallestFlowDecay(World world, int x, int y, int z, int current) {
        int d = this.getFlowDecay(world, x, y, z);
        if (d < 0) {
            return current;
        }
        if (d == 0) {
            this.numAdjacentSources++;
        }
        if (d >= 8) {
            d = 0;
        }
        return current >= 0 && d >= current ? current : d;
    }

    /** 同 MITE {@code BlockFlowing.liquidCanDisplaceBlock}。 */
    private boolean liquidCanDisplaceBlock(World world, int x, int y, int z) {
        Material material = world.getBlockMaterial(x, y, z);
        return material == this.blockMaterial ? false
                : (material == Material.lava ? false : !world.doesBlockBlockFluids(x, y, z));
    }

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        if (world.getBlockId(x, y, z) == this.blockID) {
            world.scheduleBlockUpdate(x, y, z, this.blockID, this.tickRate(world));
        }
    }
}
