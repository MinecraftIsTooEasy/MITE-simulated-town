package com.trhsy.sim.network.packets;

import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;

import java.util.UUID;

/**
 * C2S：玩家在建筑盒界面指派 / 取消指派建筑师，服务端校验后写入 {@link SimWorldData}（N3）。
 *
 * <p>原版 {@code GuiBlockConstructorBlock.java:548-558} 在「雇佣」页确定时发
 * {@code PacketHireFolk}，把建筑师记在控制箱上供下次打开界面时恢复；主树没有控制箱
 * TileEntity，改为落盘 {@code city.dat} 的 {@code constructorArchitects} 段，跨会话保留。</p>
 */
public class C2SSetConstructorArchitect implements Packet {

    private final int x;
    private final int y;
    private final int z;
    private final String builderUuid;

    public C2SSetConstructorArchitect(int x, int y, int z, String builderUuid) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.builderUuid = builderUuid == null ? "" : builderUuid;
    }

    public C2SSetConstructorArchitect(PacketByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readInt(), buf.readString());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeString(this.builderUuid);
    }

    @Override
    public void apply(EntityPlayer player) {
        if (!player.onServer()) {
            return;
        }
        // 8 格距离校验（与 C2SBuildBlueprint 一致）
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            return;
        }
        if (!this.builderUuid.isEmpty()) {
            try {
                UUID uuid = UUID.fromString(this.builderUuid);
                com.trhsy.sim.npc.NpcData npc = SimWorldData.npcs().get(uuid);
                if (npc == null || npc.isDead()) {
                    return;
                }
            } catch (IllegalArgumentException e) {
                return;
            }
        }
        SimWorldData.setConstructorArchitect(this.x, this.y, this.z, this.builderUuid);
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.SET_CONSTRUCTOR_ARCHITECT;
    }
}
