package com.trhsy.sim.network.packets;

import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;
import net.minecraft.ServerPlayer;

/**
 * C2S：玩家在建筑管理界面点击「地形改造」，请求打开原版 {@code GuiBlockConstructorBlock}
 * 的地形选项页（{@code currentPage == 13}，9 个选项）。服务端权威校验建筑与距离。
 */
public class C2SOpenTerrainGui implements Packet {

    private final int x;
    private final int y;
    private final int z;

    public C2SOpenTerrainGui(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public C2SOpenTerrainGui(PacketByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readInt());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
    }

    @Override
    public void apply(EntityPlayer player) {
        if (!player.onServer()) {
            return;
        }
        SimBuilding b = BuildingManager.getByControl(this.x, this.y, this.z);
        if (b == null || !b.isWork()) {
            player.addChatMessage("§c[模拟城市] §f这里不是可指派地形规划的工作建筑。");
            return;
        }
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离控制箱太远了。");
            return;
        }
        if (player instanceof ServerPlayer sp) {
            S2COpenTerrainGui.resend(sp, this.x, this.y, this.z);
        }
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.REQUEST_TERRAIN_GUI;
    }
}
