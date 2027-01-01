package com.trhsy.sim.block;

import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.S2COpenPathBoxGui;
import com.trhsy.sim.tileentity.TileEntityPath;
import net.minecraft.EntityPlayer;
import net.minecraft.IContainer;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntity;
import net.minecraft.World;

/**
 * 路径箱（对应原版 {@code com.trhsy.sim.block.BlockPathBox}）。
 *
 * <p>原版数值：{@code Material.wood} / {@code SoundType.WOOD} / 硬度 10.0。
 * 用于规划快递路线（原版把路线点存进 {@code CourierPoints/<id>.sk2}）。
 *
 * <p>MITE 的 TileEntity 机制：{@link net.minecraft.Block#hasTileEntity()} 仅返回
 * {@code this instanceof IContainer}，因此本类实现 {@link IContainer}
 * 即可让 {@code Chunk.setBlock} 在放置时自动创建并绑定 {@link TileEntityPath}（无需重写 onBlockAdded）。
 * 右键时由服务端权威读取 TE 中的路线点并下发 {@link S2COpenPathBoxGui} 打开管理界面。</p>
 */
public class BlockPathBox extends BlockSimBox implements IContainer {

    public BlockPathBox(int id) {
        super(id, "pathBox", "block_path_box", 10.0F);
    }

    @Override
    public TileEntity createNewTileEntity(World world) {
        return new TileEntityPath();
    }

    @Override
    protected void onActivated(World world, int x, int y, int z, EntityPlayer player) {
        if (player instanceof ServerPlayer) {
            ServerPlayer sp = (ServerPlayer) player;
            S2COpenPathBoxGui packet = S2COpenPathBoxGui.create(world, x, y, z);
            if (packet != null) {
                SimNetwork.sendToClient(sp, packet);
            }
        }
    }
}
