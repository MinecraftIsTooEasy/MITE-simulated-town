package com.trhsy.sim.network;

import com.trhsy.sim.SimMod;
import net.minecraft.ClientPlayer;
import net.minecraft.Connection;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;
import net.minecraft.Packet;
import net.minecraft.PlayerConnection;
import net.minecraft.ServerPlayer;

import java.io.DataInput;
import java.io.DataOutput;

/**
 * 模拟城市自定义包基类（FML 1.4.2：原生 {@link Packet} 子类 + PacketRegisterEvent 注册）。
 *
 * <p>分发规则：{@code processPacket(Connection)} 按 {@code Connection} 实际类型分流——
 * 服务端（{@link PlayerConnection}）回调 {@link #apply(ServerPlayer)}，
 * 客户端（{@link NetClientHandler}）回调 {@link #applyClient()}。
 */
public abstract class SimPacket extends Packet {

    /** 服务端处理（C2S 包覆写；player 一定非 null）。 */
    public void apply(ServerPlayer player) {
    }

    /** 客户端处理（S2C 包覆写）。 */
    public void applyClient() {
    }

    /** 载荷写出。 */
    public abstract void write(SimBuf buf);

    /**
     * 载荷读入（与 write 严格对称），子类必须覆写以填充字段。
     *
     * <p><b>FML 1.4.2 铁律（R196 {@code Packet.readPacket} 实证）</b>：解码路径 =
     * 方向白名单校验 → {@code getNewPacket(id)} → {@code Class.newInstance()}
     * （<b>子类必须有公共无参构造</b>，否则 InstantiationException → null →
     * {@code IOException("Bad packet id")} → 连接静默死亡）→ {@code readPacketData}
     * → 本方法。因此反序列化只能走这里，<b>绝不能</b>依赖 {@code (SimBuf)} 构造器——
     * 原版解码路径永远不会调用它（2026-11-01 踩坑：建筑箱一发包客户端即"联机丢失"）。</p>
     */
    public void read(SimBuf buf) {
    }

    @Override
    public void readPacketData(DataInput in) {
        read(SimBuf.read(in));
    }

    @Override
    public void writePacketData(DataOutput out) {
        write(SimBuf.write(out));
    }

    @Override
    public void processPacket(Connection connection) {
        if (connection instanceof PlayerConnection) {
            // 服务端
            try {
                apply(((PlayerConnection) connection).playerEntity);
            } catch (Throwable t) {
                SimMod.LOGGER.warn("[Sim] 处理客户端包失败: " + this, t);
            }
        } else if (connection instanceof NetClientHandler) {
            // 客户端
            try {
                applyClient();
            } catch (Throwable t) {
                SimMod.LOGGER.warn("[Sim] 处理服务端包失败: " + this, t);
            }
        }
    }

    @Override
    public int getPacketSize() {
        // 1.6.4 仅用该值做压缩/分块阈值判断，返回保守值即可
        return 64;
    }

    /** 服务端 → 指定玩家。 */
    public void sendToPlayer(ServerPlayer player) {
        if (player != null) {
            player.sendPacket(this);
        }
    }

    /** 客户端 → 服务端。
     *
     * <p><b>⚠⚠⚠ R196 字节码铁律（2026-11-01 踩坑：点建筑箱蓝图即断连）</b>：
     * {@code NetClientHandler} 有两个泛型发包方法，极易混淆——
     * {@code b(Packet)} = {@code quitWithPacket}（addToSendQueue 后<b>立刻 serverShutdown()</b>，
     * 发包即自杀）；
     * {@code c(Packet)} = {@code addToSendQueue}（正常发包）。
     * 误用 b → 包发出去了但连接随即被客户端主动关闭 →「连接断开」页面，
     * 服务端无异常、无日志（包可能都到不了 handler）。</p>
     */
    public void sendToServer() {
        ClientPlayer cp = Minecraft.w().h;
        if (cp != null && cp.netClientHandler != null) {
            cp.netClientHandler.c(this);
        }
    }
}
