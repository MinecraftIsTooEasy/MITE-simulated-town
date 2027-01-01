package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.network.SimBuf;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.SimPacket;
import com.trhsy.sim.registry.SimBlocks;
import com.trhsy.sim.tileentity.TileEntityFarm;
import com.trhsy.sim.tileentity.TileEntityMine;
import net.minecraft.Block;
import net.minecraft.EntityPlayer;
import net.minecraft.bjo;
import net.minecraft.World;

/**
 * C2S：玩家在养殖箱/采矿箱界面调整配置（启用开关、工作半径）。
 *
 * <p>服务端权威：按坐标判断是养殖箱还是采矿箱，更新对应 TileEntity，并刷新界面。
 * 实际的"派遣市民工作"逻辑待 T10（市民职业系统）接入，这里只落地配置与持久化。</p>
 */
public class C2SUpdateWorkBox extends SimPacket {

    private int x;
    private int y;
    private int z;
    private boolean active;
    private int radius;

    /** 反序列化所需的无参构造（Packet.getNewPacket 用 Class.newInstance() 实例化）。 */
    public C2SUpdateWorkBox() {
    }

    public C2SUpdateWorkBox(int x, int y, int z, boolean active, int radius) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.active = active;
        this.radius = radius;
    }

    /** 反序列化：由基类 readPacketData 调用，与 write 严格对称。 */
    @Override
    public void read(SimBuf buf) {
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        this.active = buf.readBoolean();
        this.radius = buf.readInt();
    }

    @Override
    public void write(SimBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeBoolean(this.active);
        buf.writeInt(this.radius);
    }

    @Override
    public void apply(net.minecraft.ServerPlayer player) {
        World world = player.worldObj;
        Block block = world.getBlock(this.x, this.y, this.z);
        int r = Math.max(2, Math.min(32, this.radius));
        if (block == SimBlocks.FARMING_BOX) {
            TileEntityFarm te = (TileEntityFarm) world.getBlockTileEntity(this.x, this.y, this.z);
            if (te == null) {
                player.addChatMessage("§c[模拟城市] §f养殖箱数据丢失，请重新放置。");
                return;
            }
            te.active = this.active;
            te.radius = r;
            te.onInventoryChanged();
            player.addChatMessage("§a[模拟城市] §f养殖箱已" + (this.active ? "启用" : "停用")
                    + "，工作半径 §e" + r);
            SimMod.LOGGER.info("[Sim] 养殖箱({},{},{}) active={} radius={}", this.x, this.y, this.z, this.active, r);
        } else if (block == SimBlocks.MINING_BOX) {
            TileEntityMine te = (TileEntityMine) world.getBlockTileEntity(this.x, this.y, this.z);
            if (te == null) {
                player.addChatMessage("§c[模拟城市] §f采矿箱数据丢失，请重新放置。");
                return;
            }
            te.active = this.active;
            te.radius = r;
            te.onInventoryChanged();
            player.addChatMessage("§a[模拟城市] §f采矿箱已" + (this.active ? "启用" : "停用")
                    + "，工作半径 §e" + r);
            SimMod.LOGGER.info("[Sim] 采矿箱({},{},{}) active={} radius={}", this.x, this.y, this.z, this.active, r);
        } else {
            player.addChatMessage("§c[模拟城市] §f这里不是养殖箱/采矿箱。");
            return;
        }
        S2COpenWorkBoxGui.resend(player, this.x, this.y, this.z);
    }

}
