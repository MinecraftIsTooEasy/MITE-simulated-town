package com.trhsy.sim.network.packets;

import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.client.gui.GuiController;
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
 * S2C：让客户端打开「建筑管理」界面（住宅显示居民，工作建筑显示可雇佣列表）。
 *
 * <p>携带控制箱坐标（界面雇佣/解雇时原样回传服务端）+ 建筑信息 + 居民/工人/可雇佣名单。</p>
 */
public class S2COpenControllerGui implements Packet {

    private final int x;
    private final int y;
    private final int z;
    private final String type;
    private final String name;
    private final String workType;
    private final int maxResidents;
    private final int maxWorkers;
    private final List<String> residents;   // "uuid|姓名"
    private final List<String> workers;      // "uuid|姓名"
    private final List<String> hireable;     // "uuid|姓名"（仅工作建筑有值）

    public S2COpenControllerGui(int x, int y, int z, SimBuilding b,
                               List<String> residents, List<String> workers, List<String> hireable) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.type = b.type;
        this.name = b.blueprintName;
        this.workType = b.workType;
        this.maxResidents = b.maxResidents;
        this.maxWorkers = b.maxWorkers;
        this.residents = residents;
        this.workers = workers;
        this.hireable = hireable;
    }

    public S2COpenControllerGui(PacketByteBuf buf) {
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        this.type = buf.readString();
        this.name = buf.readString();
        this.workType = buf.readString();
        this.maxResidents = buf.readInt();
        this.maxWorkers = buf.readInt();
        this.residents = readList(buf);
        this.workers = readList(buf);
        this.hireable = readList(buf);
    }

    private static List<String> readList(PacketByteBuf buf) {
        int n = buf.readInt();
        List<String> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(buf.readString());
        }
        return list;
    }

    private static void writeList(PacketByteBuf buf, List<String> list) {
        buf.writeInt(list.size());
        for (String s : list) {
            buf.writeString(s);
        }
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeString(this.type);
        buf.writeString(this.name);
        buf.writeString(this.workType);
        buf.writeInt(this.maxResidents);
        buf.writeInt(this.maxWorkers);
        writeList(buf, this.residents);
        writeList(buf, this.workers);
        writeList(buf, this.hireable);
    }

    @Override
    public void apply(EntityPlayer player) {
        // 客户端：打开界面
        Minecraft.getMinecraft().displayGuiScreen(
                new GuiController(this.x, this.y, this.z, this.type, this.name, this.workType,
                        this.maxResidents, this.maxWorkers, this.residents, this.workers, this.hireable));
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.OPEN_CONTROLLER_GUI;
    }

    /**
     * 雇佣/解雇成功后，服务端主动把刷新后的控制器界面推回客户端（实现"操作后即时刷新列表"）。
     */
    public static void resend(EntityPlayer player, int x, int y, int z) {
        if (player instanceof ServerPlayer sp) {
            S2COpenControllerGui p = create(x, y, z);
            if (p != null) {
                SimNetwork.sendToClient(sp, p);
            }
        }
    }

    /**
     * 服务端工厂：按控制箱坐标反查建筑，收集居民/工人/可雇佣名单，构造完整数据包。
     *
     * <p>可雇佣 = 无业且未死亡的市民，且离控制箱 48 格以内（避免列表过长）。</p>
     */
    public static S2COpenControllerGui create(int x, int y, int z) {
        SimBuilding b = BuildingManager.getByControl(x, y, z);
        if (b == null) {
            return null;
        }
        List<String> residents = new ArrayList<>();
        for (UUID u : b.residents) {
            NpcData npc = com.trhsy.sim.data.SimWorldData.npcs().get(u);
            if (npc != null && !npc.isDead()) {
                residents.add(u + "|" + npc.getFullName());
            }
        }
        List<String> workers = new ArrayList<>();
        for (UUID u : b.workers) {
            NpcData npc = com.trhsy.sim.data.SimWorldData.npcs().get(u);
            if (npc != null && !npc.isDead()) {
                workers.add(u + "|" + npc.getFullName());
            }
        }
        List<String> hireable = new ArrayList<>();
        if (b.isWork()) {
            double cx = x + 0.5, cy = y + 0.5, cz = z + 0.5;
            for (NpcData npc : com.trhsy.sim.data.SimWorldData.npcs().values()) {
                // 工作箱派遣的市民也不算可雇佣（否则一人两份工）
                if (npc.isDead() || npc.hasActiveWork()) {
                    continue;
                }
                com.trhsy.sim.entity.EntityNpc e = npc.getEntity();
                if (e == null) {
                    continue;
                }
                double dx = e.posX - cx, dy = e.posY - cy, dz = e.posZ - cz;
                if (dx * dx + dy * dy + dz * dz > 48.0 * 48.0) {
                    continue;
                }
                hireable.add(npc.getId() + "|" + npc.getFullName());
            }
        }
        return new S2COpenControllerGui(x, y, z, b, residents, workers, hireable);
    }
}
