package com.trhsy.sim.block;

import com.trhsy.sim.creativetab.SimCreativeTabs;
import java.lang.reflect.Field;
import java.util.Random;
import net.minecraft.BlockFluid;
import net.minecraft.Icon;
import net.minecraft.IconRegister;
import net.minecraft.Material;
import net.minecraft.World;

/**
 * 模拟城市牛奶流体方块，忠实对齐原版 1.12.2 {@code block/BlockMilk.java}（{@code BlockFluidClassic}）
 * 与 {@code fluid/FluidMilk.java}（密度 2000、粘度 2000、亮度 0、温度 300）。
 *
 * <p><b>MITE 1.6.4 平台适配</b>：无 Forge {@code FluidRegistry} / {@code BlockFluidClassic}，
 * 故以原生 {@link BlockFluid} 为基类自实现流动 tick。保留原版关键属性：
 * {@link Material#milk}（液体、可饮用）、硬度 100.0F、透光 3、不可被破坏掉落、
 * 上下表面 {@code sim:fluid/milk_still}、侧面 {@code sim:fluid/milk_flow}。
 * 桶放置 {@code meta=0} 为源块，1..7 为水平衰减，与 MITE 原生水/熔岩编码一致；
 * 调度间隔固定 10 tick（原版牛奶粘度 2000 为水 1000 的两倍，MITE 水 5 tick → 牛奶 10 tick），
 * 刻意不调用 {@link BlockFluid#tickRate(World)}（该函数对 {@code Material.milk} 返回 0，会导致每 tick 调度）。
 * 向下流与调度均限定世界高度 {@code 0 <= y < 256}（对齐原版 {@code BlockFluidBase} 的 y&gt;0 保护），
 * 防止牛奶在 y=0 漏到负 y 并调度非法 tick，导致 {@code WorldServer.tickUpdates} 刷
 * {@code checkChunksExist: got here}。</p>
 */
public class BlockMilk extends BlockFluid {

    private static final int FLOW_TICK = 10;
    private static final int[] DX = {0, 0, 1, -1};
    private static final int[] DZ = {1, -1, 0, 0};

    public BlockMilk(int id) {
        super(id, Material.milk);
        this.setHardness(100.0F);
        this.setLightOpacity(3);
        this.disableStats();
        this.setUnlocalizedName("fluidMilk");
        this.setTextureName("sim:fluid/milk_still");
        this.setCreativeTab(SimCreativeTabs.TAB);
    }

    /**
     * 父类 {@link BlockFluid#registerIcons(IconRegister)} 按 {@code material == lava} 二选一，
     * 将 {@code water_still}/{@code water_flow} 写入私有 {@code theIcon} 数组；
     * 这里替换为原版牛奶贴图，使 final {@code getIcon(side, meta)} 直接返回牛奶图标。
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

    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        this.schedule(world, x, y, z);
    }

    @Override
    public boolean onNeighborBlockChange(World world, int x, int y, int z, int neighborId) {
        boolean hardened = super.onNeighborBlockChange(world, x, y, z, neighborId);
        this.schedule(world, x, y, z);
        return hardened;
    }

    @Override
    public boolean updateTick(World world, int x, int y, int z, Random rand) {
        if (y < 0 || y >= 256 || world.getBlock(x, y, z) != this) {
            return false;
        }
        int decay = this.getEffectiveFlowDecay(world, x, y, z); // 0=源，1..7=衰减，-1=非牛奶
        if (decay < 0) {
            return false;
        }

        // 1) 优先向下流：源块向下复制源（同原版瀑布），流动块向下移动避免复制。
        // y > 0 保护对齐原版 BlockFluidBase，避免牛奶流进 y<0 并调度非法方块 tick。
        if (y > 0 && this.canDisplace(world, x, y - 1, z, 0)) {
            if (decay == 0) {
                world.setBlock(x, y - 1, z, this.blockID, 0, 3);
            } else {
                world.setBlock(x, y, z, 0, 0, 3);
                world.setBlock(x, y - 1, z, this.blockID, decay, 3);
            }
            this.schedule(world, x, y - 1, z);
            return true;
        }

        // 2) 水平扩散：每格衰减 +1，最多 7 格；不覆盖同流体更厚（decay 更小）的格子。
        int nextDecay = decay + 1;
        boolean spread = false;
        if (nextDecay <= 7) {
            for (int i = 0; i < 4; i++) {
                int nx = x + DX[i];
                int nz = z + DZ[i];
                if (this.canDisplace(world, nx, y, nz, nextDecay)) {
                    world.setBlock(nx, y, nz, this.blockID, nextDecay, 3);
                    this.schedule(world, nx, y, nz);
                    spread = true;
                }
            }
        }

        // 3) 源头消失后流动块逐渐流尽：四周及上方没有更近源、且无法继续扩散时清空自身。
        if (decay > 0 && !spread) {
            boolean supported = false;
            for (int i = 0; i < 4; i++) {
                int nx = x + DX[i];
                int nz = z + DZ[i];
                if (world.getBlockMaterial(nx, y, nz) == Material.milk
                        && this.getEffectiveFlowDecay(world, nx, y, nz) < decay) {
                    supported = true;
                    break;
                }
            }
            if (!supported && world.getBlockMaterial(x, y + 1, z) == Material.milk
                    && this.getEffectiveFlowDecay(world, x, y + 1, z) < decay) {
                supported = true;
            }
            if (!supported) {
                world.setBlock(x, y, z, 0, 0, 3);
            }
        }
        return true;
    }

    /** 目标格能否被指定衰减值的牛奶占据（空气、可被冲走的非固体非液体、或更薄的牛奶）。 */
    private boolean canDisplace(World world, int x, int y, int z, int incomingDecay) {
        if (y < 0 || y >= 256) {
            return false;
        }
        int id = world.getBlockId(x, y, z);
        if (id == 0) {
            return true;
        }
        Material material = world.getBlockMaterial(x, y, z);
        if (material == Material.milk) {
            return this.getEffectiveFlowDecay(world, x, y, z) > incomingDecay;
        }
        return !material.isSolid() && !material.isLiquid();
    }

    private void schedule(World world, int x, int y, int z) {
        if (y < 0 || y >= 256) {
            return;
        }
        world.scheduleBlockUpdate(x, y, z, this.blockID, FLOW_TICK);
    }
}
