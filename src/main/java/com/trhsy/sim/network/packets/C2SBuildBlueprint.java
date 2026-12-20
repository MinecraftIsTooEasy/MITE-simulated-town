package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.Blueprint;
import com.trhsy.sim.building.BlueprintRegistry;
import com.trhsy.sim.building.BuildJobManager;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;
import net.minecraft.World;

/**
 * C2S：客户端在建筑盒界面里选定蓝图 + 建筑师，请求在指定建筑盒位置建造。
 *
 * <p>服务端是权威端：这里会重新校验"城市玩法是否开启""余额是否足够""建筑师是否可用"，
 * 客户端传来的只是意图（坐标 + 蓝图序号 + 建筑师 UUID）。</p>
 */
public class C2SBuildBlueprint implements Packet {

    private final int x;
    private final int y;
    private final int z;
    private final int blueprintIndex;
    /** 建筑师市民 UUID 字符串；空串 = 不指派（玩家自建，默认速度）。 */
    private final String builderId;
    /** dev 免耗建造标志：来自 /sim build 打开的界面。服务端二次校验 dev 环境后才生效。 */
    private final boolean dev;

    public C2SBuildBlueprint(int x, int y, int z, int blueprintIndex) {
        this(x, y, z, blueprintIndex, "", false);
    }

    public C2SBuildBlueprint(int x, int y, int z, int blueprintIndex, String builderId) {
        this(x, y, z, blueprintIndex, builderId, false);
    }

    public C2SBuildBlueprint(int x, int y, int z, int blueprintIndex, String builderId, boolean dev) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.blueprintIndex = blueprintIndex;
        this.builderId = builderId == null ? "" : builderId;
        this.dev = dev;
    }

    /** 反序列化构造（PacketSupplier 要求），与 {@link #write} 严格对称。 */
    public C2SBuildBlueprint(PacketByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readString(), buf.readBoolean());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeInt(this.blueprintIndex);
        buf.writeString(this.builderId);
        buf.writeBoolean(this.dev);
    }

    @Override
    public void apply(EntityPlayer player) {
        // 只在服务端执行
        if (!player.onServer()) {
            return;
        }
        var list = BlueprintRegistry.all();
        if (this.blueprintIndex < 0 || this.blueprintIndex >= list.size()) {
            SimMod.LOGGER.warn("[Sim] 非法的蓝图序号 {}（共 {} 个）", this.blueprintIndex, list.size());
            return;
        }
        // 距离校验：防止远距离凭空建造（8 格内）
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离建筑箱太远了。");
            return;
        }

        // dev 免耗建造：必须由服务端二次确认 dev 环境，防止客户端伪造包绕过扣费/材料校验。
        // 正常建筑盒界面（dev=false）保持原样走 BuildJobManager.start（持久施工任务）。
        if (this.dev && !com.trhsy.sim.DevModDetector.isDevModLoaded()) {
            player.addChatMessage("§c[模拟城市] §f本次建造标记为 dev 免耗，但服务端未检测到 dev 环境，已拒绝。");
            return;
        }

        Blueprint bp = list.get(this.blueprintIndex);
        World world = player.worldObj;
        if (this.dev) {
            // 与 /sim build 原指令一致：瞬时落成、以玩家所在格为基点、不扣钱不耗料。
            com.trhsy.sim.building.BuildingPlacer.buildDev(world, player, bp, this.x, this.y, this.z);
        } else {
            BuildJobManager.start(world, player, bp, this.x, this.y, this.z, this.builderId);
        }
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.BUILD_BLUEPRINT;
    }
}
