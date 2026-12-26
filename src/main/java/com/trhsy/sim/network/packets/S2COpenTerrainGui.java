package com.trhsy.sim.network.packets;

import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.client.gui.GuiTerrainSelect;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.npc.NpcData;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;
import net.minecraft.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * S2C：打开地形规划选项界面（原版 {@code GuiBlockConstructorBlock} 第 13 页的 9 个
 * {@code packetTerra1..9} 按钮），携带该建筑在岗工人名单。
 */
public class S2COpenTerrainGui implements Packet {

    private final int x;
    private final int y;
    private final int z;
    private final List<String> workers; // "uuid|姓名"

    public S2COpenTerrainGui(int x, int y, int z, List<String> workers) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.workers = workers;
    }

    public S2COpenTerrainGui(PacketByteBuf buf) {
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        int n = buf.readInt();
        this.workers = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            this.workers.add(buf.readString());
        }
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeInt(this.workers.size());
        for (String s : this.workers) {
            buf.writeString(s);
        }
    }

    @Override
    public void apply(EntityPlayer player) {
        Minecraft.getMinecraft().displayGuiScreen(
                new GuiTerrainSelect(this.x, this.y, this.z, this.workers));
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.OPEN_TERRAIN_GUI;
    }

    public static void resend(ServerPlayer player, int x, int y, int z) {
        SimBuilding b = BuildingManager.getByControl(x, y, z);
        if (b == null) {
            return;
        }
        List<String> workers = new ArrayList<>();
        for (UUID u : b.workers) {
            NpcData npc = SimWorldData.npcs().get(u);
            if (npc != null && !npc.isDead()) {
                workers.add(u + "|" + npc.getFullName());
            }
        }
        SimNetwork.sendToClient(player, new S2COpenTerrainGui(x, y, z, workers));
    }
}
