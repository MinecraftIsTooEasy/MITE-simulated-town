package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.Blueprint;
import com.trhsy.sim.building.BlueprintRegistry;
import com.trhsy.sim.building.BuildJobManager;
import com.trhsy.sim.network.SimBuf;
import com.trhsy.sim.network.SimPacket;
import java.util.List;

import net.minecraft.World;

/**
 * C2S：客户端在建筑盒界面里选定蓝图 + 建筑师，请求在指定建筑盒位置建造。
 *
 * <p>服务端是权威端：这里会重新校验"城市玩法是否开启""余额是否足够""建筑师是否可用"，
 * 客户端传来的只是意图（坐标 + 蓝图序号 + 建筑师 UUID）。</p>
 */
public class C2SBuildBlueprint extends SimPacket {

    private int x;
    private int y;
    private int z;
    private int blueprintIndex;
    /** 建筑师市民 UUID；空串 = 不指派（玩家自建）。 */
    private String builderId = "";

    /** 反序列化所需的无参构造（Packet.getNewPacket 用 Class.newInstance() 实例化）。 */
    public C2SBuildBlueprint() {
    }

    public C2SBuildBlueprint(int x, int y, int z, int blueprintIndex) {
        this(x, y, z, blueprintIndex, "");
    }

    public C2SBuildBlueprint(int x, int y, int z, int blueprintIndex, String builderId) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.blueprintIndex = blueprintIndex;
        this.builderId = builderId == null ? "" : builderId;
    }

    /** 反序列化：由基类 readPacketData 调用，与 write 严格对称。 */
    @Override
    public void read(SimBuf buf) {
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        this.blueprintIndex = buf.readInt();
        this.builderId = buf.readString();
    }

    @Override
    public void write(SimBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeInt(this.blueprintIndex);
        buf.writeString(this.builderId);
    }

    @Override
    public void apply(net.minecraft.ServerPlayer player) {
        // 只在服务端执行
        List<Blueprint> list = BlueprintRegistry.all();
        if (this.blueprintIndex < 0 || this.blueprintIndex >= list.size()) {
            SimMod.LOGGER.warn("[Sim] 非法的蓝图序号 {}（共 {} 个）", this.blueprintIndex, list.size());
            return;
        }
        // 距离校验：防止远距离凭空建造（8 格内）
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离建筑盒太远了。");
            return;
        }

        Blueprint bp = list.get(this.blueprintIndex);
        World world = player.worldObj;
        BuildJobManager.start(world, player, bp, this.x, this.y, this.z, this.builderId);
    }

}
