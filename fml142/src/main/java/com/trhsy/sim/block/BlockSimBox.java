package com.trhsy.sim.block;

import net.minecraft.Block;
import com.trhsy.sim.SimData;
import com.trhsy.sim.tileentity.TileEntityFarm;
import com.trhsy.sim.tileentity.TileEntityMine;
import com.trhsy.sim.tileentity.TileEntityPath;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumFace;
import net.minecraft.Material;
import net.minecraft.TileEntity;
import net.minecraft.World;

/**
 * 模拟城市各类工作箱的公共基类。
 *
 * <p>对应原版的一族方块（`BlockConstructorBox` / `BlockFarmingBox` / `BlockMiningBox` / `BlockPathBox`），
 * 它们在原版的共性完全相同：`Material.wood` + `SoundType.WOOD` + 右键播声音并打开各自的管理界面。
 *
 * <p>本类把共性收拢，子类只给出名称与贴图；右键行为由子类覆写 {@link #onActivated}。
 *
 * <p>TODO（后续批次）：原版右键是「播提示音 + 发网络包打开 GUI」。
 * 目前先给聊天反馈，GUI 与网络包在 GUI 批次统一接入。
 */
public abstract class BlockSimBox extends BlockBase {

    protected BlockSimBox(int id, String unlocalizedName, String textureName, float hardness) {
        super(id, Material.wood, unlocalizedName, textureName, hardness, com.trhsy.sim.creativetab.SimCreativeTabs.TAB_BLOCK);
        this.setStepSound(Block.soundWoodFootstep);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z,
                                   EntityPlayer player, EnumFace face,
                                   float offsetX, float offsetY, float offsetZ) {
        // 只在服务端处理，避免两端各执行一次
        if (world.isRemote) {
            return true;
        }
        // 城市玩法未开启时给一句提示，避免玩家对着箱子点半天没反应
        if (!SimData.running) {
            player.addChatMessage("§c[模拟城市] §f城市玩法尚未开启，请先使用 §e模拟城市启动卷轴");
            return true;
        }
        onActivated(world, x, y, z, player);
        return true;
    }

    /** 子类实现各自的交互。仅在服务端被调用。 */
    protected abstract void onActivated(World world, int x, int y, int z, EntityPlayer player);

    /**
     * 方块被挖掉时，立即释放被派遣到本箱的市民（清 {@code NpcData} 的工作箱派遣状态），
     * 否则市民会一直记着这个坐标、站在空地"工作"。
     */
    @Override
    public void breakBlock(World world, int x, int y, int z, int id, int meta) {
        TileEntity te = world.getBlockTileEntity(x, y, z);
        if (te instanceof TileEntityFarm) {
            ((TileEntityFarm) te).releaseWorker();
        } else if (te instanceof TileEntityMine) {
            ((TileEntityMine) te).releaseWorker();
        } else if (te instanceof TileEntityPath) {
            ((TileEntityPath) te).releaseWorker();
        }
        super.breakBlock(world, x, y, z, id, meta);
    }
}
