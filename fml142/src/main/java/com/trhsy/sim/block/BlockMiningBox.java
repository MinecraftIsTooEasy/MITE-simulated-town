package com.trhsy.sim.block;

import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.S2COpenWorkBoxGui;
import com.trhsy.sim.tileentity.TileEntityMine;
import net.minecraft.EntityPlayer;
import net.minecraft.IContainer;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntity;
import net.minecraft.World;

/**
 * 采矿箱（对应原版 {@code com.trhsy.sim.block.BlockMiningBox}）。
 *
 * <p>原版数值：{@code Material.wood} / {@code SoundType.WOOD} / 硬度 2.0。
 * 市民在此采矿，产出矿石类收入。
 *
 * <p>实现 {@link IContainer} 以自动绑定 {@link TileEntityMine}（MITE 的 TE 创建机制，
 * 见 {@link BlockPathBox} 类注释）。右键下发 {@link S2COpenWorkBoxGui} 打开采矿箱配置界面。</p>
 */
public class BlockMiningBox extends BlockSimBox implements IContainer {

    public BlockMiningBox(int id) {
        super(id, "miningBox", "block_mining_box", 2.0F);
    }

    @Override
    public TileEntity createNewTileEntity(World world) {
        return new TileEntityMine();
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
