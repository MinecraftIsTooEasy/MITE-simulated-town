package com.trhsy.sim.network.packets;

import com.trhsy.sim.client.gui.GuiBlueprintList;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * S2C：让玩家客户端打开「建筑盒」界面（分类 → 建筑 → 建筑师 → 确认页）。
 *
 * <p>携带被点击的建筑盒坐标，以及<b>可选建筑师名单</b>（服务端权威数据，客户端只读）。
 * 客户端选定蓝图与建筑师后，把坐标 + 蓝图序号 + 建筑师 UUID 回传给服务端
 * （见 {@link C2SBuildBlueprint}）。1.6.4 没有容器式 GUI 打开包可用，
 * 自定义界面走"自定义包 + displayGuiScreen"这条路（FutureMITE 的
 * {@code S2COpenWindow} 同款做法）。</p>
 *
 * <h3>为什么建筑师名单由服务端下发</h3>
 * <p>市民数据（{@code NpcData}）是服务端权威的，客户端并没有完整市民表；而原版流程要求
 * 「选择某个城市居民作为建筑师」，所以必须把候选名单随开界面一起推给客户端。
 * 每项编码为 {@code "uuid|姓名|建造熟练度"}，客户端只做展示与选择，服务端
 * {@code BuildJobManager.start} 会重新按 UUID 校验（不存在 / 已死亡 / 已在别的工地 → 拒绝）。</p>
 */
public class S2COpenBlueprintGui implements Packet {

    private final int x;
    private final int y;
    private final int z;
    /** 建筑师候选（每项 "uuid|姓名|熟练度"）。 */
    private final List<String> builders;
    /** dev 免耗建造标志：true 时客户端提交走 buildDev，服务端会二次校验 dev 环境。 */
    private final boolean dev;
    /** 该建筑盒上次指派的建筑师 UUID（空串 = 不指派；null = 从未指派）。 */
    private final String savedBuilderUuid;

    public S2COpenBlueprintGui(int x, int y, int z) {
        this(x, y, z, new ArrayList<>(), false, null);
    }

    public S2COpenBlueprintGui(int x, int y, int z, List<String> builders) {
        this(x, y, z, builders, false, null);
    }

    public S2COpenBlueprintGui(int x, int y, int z, List<String> builders, boolean dev) {
        this(x, y, z, builders, dev, null);
    }

    public S2COpenBlueprintGui(int x, int y, int z, List<String> builders, boolean dev, String savedBuilderUuid) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.builders = builders == null ? new ArrayList<>() : builders;
        this.dev = dev;
        this.savedBuilderUuid = savedBuilderUuid;
    }

    /** 反序列化构造（PacketSupplier 要求），与 {@link #write} 严格对称。 */
    public S2COpenBlueprintGui(PacketByteBuf buf) {
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        int n = buf.readInt();
        List<String> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(buf.readString());
        }
        this.builders = list;
        this.dev = buf.readBoolean();
        this.savedBuilderUuid = buf.readString();
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeInt(this.builders.size());
        for (String s : this.builders) {
            buf.writeString(s);
        }
        buf.writeBoolean(this.dev);
        buf.writeString(this.savedBuilderUuid == null ? "" : this.savedBuilderUuid);
    }

    @Override
    public void apply(EntityPlayer player) {
        // 客户端：打开界面（分类 → 建筑 → 建筑师 → 确认页）
        Minecraft.getMinecraft().displayGuiScreen(
                new GuiBlueprintList(this.x, this.y, this.z, this.builders, this.dev, this.savedBuilderUuid));
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.OPEN_BLUEPRINT_GUI;
    }
}
