package com.trhsy.sim.network.packets;

import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.building.SimTerrainFormer;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.npc.SimNpcText;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;

import java.util.UUID;

/**
 * C2S：玩家选择地形类型后指派在岗规划师（原版 {@code PacketSendTerrainType}）。
 * 服务端重新校验建筑、在岗工人、玩家距离与类型范围，再启动 {@link SimTerrainFormer}。
 */
public class C2STerrainForm implements Packet {

    private final int x;
    private final int y;
    private final int z;
    private final String npcUuid;
    private final int type;

    public C2STerrainForm(int x, int y, int z, String npcUuid, int type) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.npcUuid = npcUuid;
        this.type = type;
    }

    public C2STerrainForm(PacketByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readInt(), buf.readString(), buf.readInt());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeString(this.npcUuid);
        buf.writeInt(this.type);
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
        if (this.type < 1 || this.type > SimNpcText.TERRAIN_NAMES.length) {
            return;
        }
        UUID id;
        try {
            id = UUID.fromString(this.npcUuid);
        } catch (Exception e) {
            return;
        }
        NpcData npc = SimWorldData.npcs().get(id);
        if (npc == null || npc.isDead() || !b.workers.contains(id)) {
            player.addChatMessage("§c[模拟城市] §f该市民并非这栋建筑的在岗工人。");
            return;
        }
        SimTerrainFormer.start(player.worldObj, npc, this.x, this.y, this.z, this.type);
        player.addChatMessage("§a[模拟城市] §f已指派 §e" + npc.getFullName()
                + " §f进行「" + SimNpcText.TERRAIN_NAMES[this.type - 1] + "」规划。");
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.TERRAIN_FORM;
    }
}
