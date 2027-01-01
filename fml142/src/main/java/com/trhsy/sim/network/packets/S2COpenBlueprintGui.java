package com.trhsy.sim.network.packets;

import com.trhsy.sim.client.gui.GuiBlueprintList;
import com.trhsy.sim.network.SimBuf;
import com.trhsy.sim.network.SimPacket;
import net.minecraft.Minecraft;

import java.util.ArrayList;
import java.util.List;

/**
 * S2C：让玩家客户端打开「建筑盒」界面（分类 → 建筑 → 建筑师 → 确认页）。
 *
 * <p>携带被点击的建筑盒坐标，以及<b>可选建筑师名单</b>（服务端权威数据，客户端只读）。
 * 客户端选定蓝图与建筑师后，把坐标 + 蓝图序号 + 建筑师 UUID 回传给服务端
 * （见 {@link C2SBuildBlueprint}）。1.6.4 没有容器式 GUI 打开包可用，
 * 自定义界面走"自定义包 + displayGuiScreen"这条路（FutureMITE 的 {@code S2COpenWindow} 同款做法）。</p>
 *
 * <h3>为什么建筑师名单由服务端下发</h3>
 * <p>市民数据（{@code NpcData}）是服务端权威的，客户端并没有完整市民表；而原版流程要求
 * 「选择某个城市居民作为建筑师」，所以必须把候选名单随开界面一起推给客户端。
 * 每项编码为 {@code "uuid|姓名|建造熟练度"}，客户端只做展示与选择，服务端 {@code apply} 时
 * 会重新按 UUID 校验（不存在 / 已死亡 / 已在别的工地 → 拒绝）。</p>
 */
public class S2COpenBlueprintGui extends SimPacket {

    private int x;
    private int y;
    private int z;
    /** 建筑师候选（每项 "uuid|姓名|熟练度"）。 */
    private List<String> builders = new ArrayList<>();

    /**
     * 反序列化所需的无参构造。
     *
     * <p><b>FML 1.4.2 铁律（R196 {@code Packet.readPacket} 实证）</b>：解码 =
     * {@code getNewPacket(id)} → {@code Class.newInstance()}（<b>必须有公共无参构造</b>）→
     * {@code readPacketData(DataInput)}。缺无参构造时 newInstance 抛
     * InstantiationException → getNewPacket 返回 null → {@code IOException("Bad packet id")}
     * → 客户端连接静默死亡（"连接已丢失"，无崩溃报告）。</p>
     */
    public S2COpenBlueprintGui() {
    }

    public S2COpenBlueprintGui(int x, int y, int z) {
        this(x, y, z, new ArrayList<String>());
    }

    public S2COpenBlueprintGui(int x, int y, int z, List<String> builders) {
        this.x = x;
        this.y = y;
        this.z = z;
        if (builders != null) {
            this.builders = builders;
        }
    }

    /** 反序列化：由基类 {@code readPacketData} 调用，与 {@link #write} 严格对称。 */
    @Override
    public void read(SimBuf buf) {
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        int n = buf.readInt();
        this.builders = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            this.builders.add(buf.readString());
        }
    }

    @Override
    public void write(SimBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeInt(this.builders.size());
        for (String s : this.builders) {
            buf.writeString(s);
        }
    }

    @Override
    public void applyClient() {
        // 客户端：打开界面（分类 → 建筑 → 建筑师 → 确认页）
        Minecraft.w().a(new GuiBlueprintList(this.x, this.y, this.z, this.builders));
    }

}
