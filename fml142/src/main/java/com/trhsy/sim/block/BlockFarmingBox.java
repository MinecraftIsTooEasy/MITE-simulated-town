package com.trhsy.sim.block;

import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.S2COpenWorkBoxGui;
import com.trhsy.sim.tileentity.TileEntityFarm;
import net.minecraft.EntityPlayer;
import net.minecraft.IContainer;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntity;
import net.minecraft.World;

/**
 * 养殖箱（对应原版 {@code com.trhsy.sim.block.BlockFarmingBox}）。
 *
 * <p>原版数值：{@code Material.wood} / {@code SoundType.WOOD} / 硬度 2.0。
 * 供市民务农、养牲畜，产出食物与收入。
 *
 * <p>实现 {@link IContainer} 以自动绑定 {@link TileEntityFarm}（MITE 的 TE 创建机制，
 * 见 {@link BlockPathBox} 类注释）。右键下发 {@link S2COpenWorkBoxGui} 打开养殖箱配置界面。</p>
 */
public class BlockFarmingBox extends BlockSimBox implements IContainer {

    public BlockFarmingBox(int id) {
        super(id, "farmingBox", "block_farming_box", 2.0F);
    }

    @Override
    public TileEntity createNewTileEntity(World world) {
        return new TileEntityFarm();
    }

    @Override
    protected void onActivated(World world, int x, int y, int z, EntityPlayer player) {
        if (player instanceof ServerPlayer) {
            ServerPlayer sp = (ServerPlayer) player;
            S2COpenWorkBoxGui packet = S2COpenWorkBoxGui.create(world, x, y, z);
            if (packet != null) {
                SimNetwork.sendToClient(sp, packet);
            }
        }
    }
}
