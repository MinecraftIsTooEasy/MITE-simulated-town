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
 * C2S：玩家在控制器界面点击"雇佣"，请求把某市民招为这栋工作建筑的工人。
 *
 * <p>服务端权威：重新校验建筑是工作建筑、有空位、目标市民无业、玩家在合理距离内。</p>
 */
public class C2SHireWorker implements Packet {

    private final int x;
    private final int y;
    private final int z;
    private final String npcUuid;
    private final String workType;

    public C2SHireWorker(int x, int y, int z, String npcUuid, String workType) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.npcUuid = npcUuid;
        this.workType = workType;
    }

    public C2SHireWorker(PacketByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readInt(), buf.readString(), buf.readString());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeString(this.npcUuid);
        buf.writeString(this.workType);
    }

    @Override
    public void apply(EntityPlayer player) {
        if (!player.onServer()) {
            return;
        }
        SimBuilding b = BuildingManager.getByControl(this.x, this.y, this.z);
        if (b == null || !b.isWork()) {
            player.addChatMessage("§c[模拟城市] §f这里不是可招募的工作建筑。");
            return;
        }
        // 距离校验
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离控制箱太远了。");
            return;
        }
        if (!b.hasFreeWorkerSlot()) {
            player.addChatMessage("§c[模拟城市] §f「" + b.blueprintName + "」工人已满（" + b.maxWorkers + " 名）。");
            return;
        }
        NpcData npc = com.trhsy.sim.data.SimWorldData.npcs().get(parseUuid(this.npcUuid));
        if (npc == null) {
            player.addChatMessage("§c[模拟城市] §f该市民不存在或已离线。");
            return;
        }
        // 用 hasActiveWork()（建筑雇佣 ∨ 工作箱派遣）而非 isEmployed()：
        // 否则被派去工作箱的市民仍可被建筑雇佣，造成"一人两份工"、工作箱工人槽被占用。
        if (npc.hasActiveWork()) {
            player.addChatMessage("§c[模拟城市] §f" + npc.getFullName() + " 已经有工作了。");
            return;
        }
        npc.hireAt(b, this.workType);
        player.addChatMessage("§a[模拟城市] §f已雇佣 §e" + npc.getFullName()
                + " §f到「" + b.blueprintName + "」工作（" + b.workers.size() + "/" + b.maxWorkers + "）");
        SimMod.LOGGER.info("[Sim] {} 受雇于 {}", npc.getFullName(), b.blueprintName);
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
        return SimNetwork.HIRE_WORKER;
    }
}
