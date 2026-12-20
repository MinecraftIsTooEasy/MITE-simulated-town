package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.S2COpenControllerGui;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;

import java.util.UUID;

/**
 * C2S：在控制器界面点击"解雇"，让某市民离开这栋工作建筑（保留其住所）。
 */
public class C2SFireWorker implements Packet {

    private final int x;
    private final int y;
    private final int z;
    private final String npcUuid;

    public C2SFireWorker(int x, int y, int z, String npcUuid) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.npcUuid = npcUuid;
    }

    public C2SFireWorker(PacketByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readInt(), buf.readString());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeString(this.npcUuid);
    }

    @Override
    public void apply(EntityPlayer player) {
        if (!player.onServer()) {
            return;
        }
        SimBuilding b = BuildingManager.getByControl(this.x, this.y, this.z);
        if (b == null) {
            return;
        }
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离控制箱太远了。");
            return;
        }
        NpcData npc = com.trhsy.sim.data.SimWorldData.npcs().get(parseUuid(this.npcUuid));
        if (npc == null) {
            return;
        }
        if (npc.getWorkBuildingId() == null || !npc.getWorkBuildingId().equals(b.id)) {
            player.addChatMessage("§c[模拟城市] §f该市民并不在这栋建筑工作。");
            return;
        }
        npc.fire();
        player.addChatMessage("§a[模拟城市] §f已解除 §e" + npc.getFullName() + " §f的工作（" + b.workers.size() + "/" + b.maxWorkers + "）");
        SimMod.LOGGER.info("[Sim] {} 从 {} 离职", npc.getFullName(), b.blueprintName);
        // 操作后把刷新后的管理界面重新推回客户端
        S2COpenControllerGui.resend(player, this.x, this.y, this.z);
    }

    private static UUID parseUuid(String s) {
        try {
            return UUID.fromString(s);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.FIRE_WORKER;
    }
}
