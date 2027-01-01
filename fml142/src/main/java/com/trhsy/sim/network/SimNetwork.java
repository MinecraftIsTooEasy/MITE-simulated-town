package com.trhsy.sim.network;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.network.packets.C2SAssignWorkBox;
import com.trhsy.sim.network.packets.C2SBuildBlueprint;
import com.trhsy.sim.network.packets.C2SFireWorker;
import com.trhsy.sim.network.packets.C2SHireWorker;
import com.trhsy.sim.network.packets.C2SUpdatePathBox;
import com.trhsy.sim.network.packets.C2SUpdateWorkBox;
import com.trhsy.sim.network.packets.S2COpenBlueprintGui;
import com.trhsy.sim.network.packets.S2COpenControllerGui;
import com.trhsy.sim.network.packets.S2COpenPathBoxGui;
import com.trhsy.sim.network.packets.S2COpenWorkBoxGui;
import net.minecraft.Packet;
import net.minecraft.ServerPlayer;
import net.xiaoyu233.fml.reload.event.PacketRegisterEvent;

/**
 * 模拟城市的网络层（FML 1.4.2：原生 {@link Packet} 子类 + PacketRegisterEvent 注册）。
 *
 * <p>FML 1.4.2 没有 RIC 的 Channel/Reader 机制；自定义包走 {@code Packet.addIdClassMapping}
 * 等价物——在 {@code PacketRegisterEvent} 里按「ID + 是否客户端 + 是否服务端」注册。
 * </p>
 *
 * <p><b>⚠⚠⚠ 包 ID 铁律（R196 {@code Packet.writePacket} 实证，2026-11-01 踩坑）</b>：
 * 包 ID 在线上只占 <b>1 字节</b>（{@code DataOutput.write(int)} 只写低 8 位），合法范围
 * <b>0-255</b>。曾误用 700-709：服务端发出的线上 ID 是 {@code 700 & 0xFF = 188}，
 * 客户端白名单注册的是 700 → {@code IOException("Bad packet id 188")} → 连接静默死亡
 * （无崩溃报告、无异常栈）。已占用 ID（运行时 Packet.&lt;clinit&gt; 逐条枚举实证）：
 * MITE 本体 0-133 + 原版 200-209/250-255，ITF 180-182。本项目选 <b>210-219</b>。</p>
 */
public final class SimNetwork {

    // ---- 包 ID（0-255 内且不与 MITE/ITF/原版冲突；改动需双端同步）----
    private static final int ID_OPEN_BLUEPRINT_GUI   = 210;
    private static final int ID_BUILD_BLUEPRINT      = 211;
    private static final int ID_OPEN_CONTROLLER_GUI  = 212;
    private static final int ID_HIRE_WORKER          = 213;
    private static final int ID_FIRE_WORKER          = 214;
    private static final int ID_OPEN_PATH_BOX_GUI    = 215;
    private static final int ID_UPDATE_PATH_BOX      = 216;
    private static final int ID_OPEN_WORK_BOX_GUI    = 217;
    private static final int ID_UPDATE_WORK_BOX      = 218;
    private static final int ID_ASSIGN_WORK_BOX      = 219;

    private SimNetwork() {
    }

    /** 在 preInit 调用（两侧执行）：构造静态占位，确保类加载。 */
    public static void init() {
        SimMod.LOGGER.info("[Sim] 网络层初始化（FML 1.4.2 PacketRegisterEvent 制）");
    }

    /** 由 SimEvent.onPacketRegister 回调。 */
    public static void registerPackets(PacketRegisterEvent event) {
        // S2C：服务端发、客户端收
        event.register(ID_OPEN_BLUEPRINT_GUI, true, true, S2COpenBlueprintGui.class);
        event.register(ID_OPEN_CONTROLLER_GUI, true, true, S2COpenControllerGui.class);
        event.register(ID_OPEN_PATH_BOX_GUI, true, true, S2COpenPathBoxGui.class);
        event.register(ID_OPEN_WORK_BOX_GUI, true, true, S2COpenWorkBoxGui.class);
        // C2S：客户端发、服务端收
        event.register(ID_BUILD_BLUEPRINT, true, true, C2SBuildBlueprint.class);
        event.register(ID_HIRE_WORKER, true, true, C2SHireWorker.class);
        event.register(ID_FIRE_WORKER, true, true, C2SFireWorker.class);
        event.register(ID_UPDATE_PATH_BOX, true, true, C2SUpdatePathBox.class);
        event.register(ID_UPDATE_WORK_BOX, true, true, C2SUpdateWorkBox.class);
        event.register(ID_ASSIGN_WORK_BOX, true, true, C2SAssignWorkBox.class);
        SimMod.LOGGER.info("[Sim] 已注册 10 个自定义网络包(210-219)");
    }

    /** 服务端 → 指定玩家。 */
    public static void sendToClient(ServerPlayer player, Packet packet) {
        if (player != null) {
            player.sendPacket(packet);
        }
    }

    /** 客户端 → 服务端。 */
    public static void sendToServer(SimPacket packet) {
        packet.sendToServer();
    }
}
