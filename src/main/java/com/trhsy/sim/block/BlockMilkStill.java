package com.trhsy.sim.block;

import java.lang.reflect.Field;
import java.util.Random;
import net.minecraft.BlockFluid;
import net.minecraft.Icon;
import net.minecraft.IconRegister;
import net.minecraft.Material;
import net.minecraft.World;

/**
 * 牛奶静止方块 —— 对齐 MITE 1.6.4 {@code BlockStationary}（{@code Block.waterStill}）的水分支。
 *
 * <p>由 {@link BlockMilk#updateFlow} 以 {@code blockID + 1} 转入（保存 meta），静止后不再主动 tick；
 * 一旦邻块变化，{@code onNeighborBlockChange} 经 {@code blockID - 1} 转回 {@link BlockMilk}
 * 并按 {@code tickRate} 重新调度，与 MITE 水的 {@code BlockStationary.setNotStationary} 一致。</p>
 *
 * <p>构造顺序必须保证 {@code this.blockID == SimBlocks.MILK.blockID + 1}。</p>
 */
public class BlockMilkStill extends BlockFluid {

    public BlockMilkStill(int id) {
        super(id, Material.milk);
        // 同 BlockStationary：水不随机 tick（熔岩才 tick）；牛奶按水处理
        this.setTickRandomly(false);
        this.setHardness(100.0F);
        this.setLightOpacity(3);
        this.disableStats();
        this.setUnlocalizedName("fluidMilkStill");
        this.setTextureName("sim:fluid/milk_still");
    }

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
    public boolean onNeighborBlockChange(World world, int x, int y, int z, int neighbor_block_id) {
        if (super.onNeighborBlockChange(world, x, y, z, neighbor_block_id)) {
            return true;
        } else if (world.getBlockId(x, y, z) == this.blockID) {
            this.setNotStationary(world, x, y, z);
            return true;
        } else {
            return false;
        }
    }

    /** 同 MITE {@code BlockStationary.setNotStationary}：静止奶转回流动奶（id-1）并重新调度。 */
    private void setNotStationary(World world, int x, int y, int z) {
        int meta = world.getBlockMetadata(x, y, z);
        world.setBlock(x, y, z, this.blockID - 1, meta, 2);
        world.scheduleBlockUpdate(x, y, z, this.blockID - 1, this.tickRate(world));
    }

    /** 同 MITE {@code BlockStationary.updateTick} 的水分支：静止奶不主动 tick。 */
    @Override
    public boolean updateTick(World world, int x, int y, int z, Random rand) {
        return false;
    }
}
