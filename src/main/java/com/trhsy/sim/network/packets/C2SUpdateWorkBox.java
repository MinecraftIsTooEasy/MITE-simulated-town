package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.registry.SimBlocks;
import com.trhsy.sim.tileentity.TileEntityFarm;
import com.trhsy.sim.tileentity.TileEntityMine;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.Block;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;
import net.minecraft.World;

/**
 * C2S：玩家在养殖箱/采矿箱界面调整配置（启用开关、工作半径）。
 *
 * <p>服务端权威：按坐标判断是养殖箱还是采矿箱，更新对应 TileEntity，并刷新界面。
 * 实际的"派遣市民工作"逻辑待 T10（市民职业系统）接入，这里只落地配置与持久化。</p>
 */
public class C2SUpdateWorkBox implements Packet {

    private final int x;
    private final int y;
    private final int z;
    private final boolean active;
    private final int radius;

    public C2SUpdateWorkBox(int x, int y, int z, boolean active, int radius) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.active = active;
        this.radius = radius;
    }

    public C2SUpdateWorkBox(PacketByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readInt(), buf.readBoolean(), buf.readInt());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeBoolean(this.active);
        buf.writeInt(this.radius);
    }

    @Override
    public void apply(EntityPlayer player) {
        if (!player.onServer()) {
            return;
        }
        // 距离校验（8 格内），与其它 C2S 操作包一致，防止远程操作任意坐标的工作箱。
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离工作箱太远了。");
            return;
        }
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

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.UPDATE_WORK_BOX;
    }
}
