package com.trhsy.sim.block;

import com.trhsy.sim.audio.SimSounds;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.registry.SimBlocks;
import com.trhsy.sim.network.packets.S2COpenWindmillGui;
import com.trhsy.sim.tileentity.TileEntityWindmill;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumFace;
import net.minecraft.Icon;
import net.minecraft.IconRegister;
import net.minecraft.ITileEntityProvider;
import net.minecraft.ItemStack;
import net.minecraft.Material;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntity;
import net.minecraft.World;
import java.util.Random;

/**
 * 风车方块（忠实移植原版 1.12.2 {@code block/BlockWindmill.java}）。
 *
 * <p>原版有静止/燃烧两个 blockID（{@code BURNING} 属性），切换时保留 2 格物品；
 * 燃烧态每 tick 有 10% 概率播 {@code windmill} 音效（音量 0.5、音高 1.0±0.1）。
 * 右键由服务端打开风车熔炼界面（主树用 S2C 包 + 自绘 GUI 代替 1.12.2 的 Container）。</p>
 */
public class BlockWindmill extends BlockBase implements ITileEntityProvider {

    /** 静态守卫：两态切换时不要让 breakBlock 掉出风车内容物（对齐 MITE BlockFurnace.keepFurnaceInventory）。 */
    private static boolean keepInventory = false;

    private final boolean isBurning;
    private Icon sideIcon;

    public BlockWindmill(int id, boolean isBurning) {
        super(id, Material.wood, "windmill", "sim:block_windmill", 0.1F);
        this.isBurning = isBurning;
        this.setStepSound(soundWoodFootstep);
    }

    public boolean isBurning() {
        return this.isBurning;
    }

    @Override
    public void registerIcons(IconRegister register) {
        // MITE 方块图集 basePath 已是 "textures/blocks"，注册名不可再带 blocks/ 段
        String tex = this.isBurning ? "sim:lit_block_windmill" : "sim:block_windmill";
        this.sideIcon = register.registerIcon(tex);
    }

    @Override
    public Icon getIcon(int side, int meta) {
        return this.sideIcon != null ? this.sideIcon : super.getIcon(side, meta);
    }

    @Override
    public TileEntity createNewTileEntity(World world) {
        return new TileEntityWindmill();
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z,
                                   EntityPlayer player, EnumFace face,
                                   float offsetX, float offsetY, float offsetZ) {
        if (world.isRemote) {
            return true;
        }
        TileEntity te = world.getBlockTileEntity(x, y, z);
        if (te instanceof TileEntityWindmill tile && player instanceof ServerPlayer sp) {
            SimNetwork.sendToClient(sp, S2COpenWindmillGui.create(tile));
        }
        return true;
    }

    /** 原版 BlockWindmill.randomDisplayTick:93-111。 */
    @Override
    public void randomDisplayTick(World world, int x, int y, int z, Random rand) {
        if (this.isBurning && rand.nextDouble() < 0.1) {
            SimSounds.play(world, x + 0.5, y, z, SimSounds.WINDMILL,
                    0.5F, 1.0F + (rand.nextFloat() - 0.5F) * 0.2F);
        }
    }

    /** 两态切换（对齐 MITE BlockFurnace.updateFurnaceBlockState 的 TE 保护写法）。 */
    public static void setState(boolean burning, World world, int x, int y, int z) {
        TileEntity te = world.getBlockTileEntity(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        BlockWindmill current = null;
        try {
            current = (BlockWindmill) net.minecraft.Block.blocksList[world.getBlockId(x, y, z)];
        } catch (Throwable ignored) {
        }
        if (current == null) {
            return;
        }
        int target = burning ? SimBlocks.WINDMILL_ACTIVE.blockID : SimBlocks.WINDMILL.blockID;
        if (world.getBlockId(x, y, z) == target) {
            return;
        }
        keepInventory = true;
        world.setBlock(x, y, z, target, meta, 3);
        keepInventory = false;
        if (te != null) {
            te.validate();
            world.setBlockTileEntity(x, y, z, te);
        }
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, int id, int meta) {
        if (!keepInventory && !world.isRemote) {
            TileEntity te = world.getBlockTileEntity(x, y, z);
            if (te instanceof TileEntityWindmill tile) {
                for (int i = 0; i < tile.getSizeInventory(); i++) {
                    ItemStack stack = tile.getStackInSlot(i);
                    if (stack != null) {
                        net.minecraft.BlockBreakInfo info = new net.minecraft.BlockBreakInfo(world, x, y, z);
                        this.dropBlockAsEntityItem(info, stack);
                    }
                }
            }
        }
        super.breakBlock(world, x, y, z, id, meta);
    }
}
