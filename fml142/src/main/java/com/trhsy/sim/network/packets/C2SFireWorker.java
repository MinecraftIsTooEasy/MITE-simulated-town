package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.network.SimBuf;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.SimPacket;
import com.trhsy.sim.network.packets.S2COpenControllerGui;
import net.minecraft.EntityPlayer;
import net.minecraft.bjo;

import java.util.UUID;

/**
 * C2S：在控制器界面点击"解雇"，让某市民离开这栋工作建筑（保留其住所）。
 */
public class C2SFireWorker extends SimPacket {

    private int x;
    private int y;
    private int z;
    private String npcUuid;

    /** 反序列化所需的无参构造（Packet.getNewPacket 用 Class.newInstance() 实例化）。 */
    public C2SFireWorker() {
    }

    public C2SFireWorker(int x, int y, int z, String npcUuid) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.npcUuid = npcUuid;
    }

    /** 反序列化：由基类 readPacketData 调用，与 write 严格对称。 */
    @Override
    public void read(SimBuf buf) {
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        this.npcUuid = buf.readString();
    }

    @Override
    public void write(SimBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeString(this.npcUuid);
    }

    @Override
    public void apply(net.minecraft.ServerPlayer player) {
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

}
