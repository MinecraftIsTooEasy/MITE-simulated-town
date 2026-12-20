package com.trhsy.sim.network;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.network.packets.C2SBuildBlueprint;
import com.trhsy.sim.network.packets.C2SFireWorker;
import com.trhsy.sim.network.packets.C2SRotateFacing;
import com.trhsy.sim.network.packets.C2SHireWorker;
import com.trhsy.sim.network.packets.C2SUpdatePathBox;
import com.trhsy.sim.network.packets.C2SUpdateWorkBox;
import com.trhsy.sim.network.packets.C2SAssignWorkBox;
import com.trhsy.sim.network.packets.C2SSetupMod;
import com.trhsy.sim.network.packets.S2COpenBlueprintGui;
import com.trhsy.sim.network.packets.S2COpenControllerGui;
import com.trhsy.sim.network.packets.S2COpenPathBoxGui;
import com.trhsy.sim.network.packets.S2COpenRunModGui;
import com.trhsy.sim.network.packets.S2COpenWorkBoxGui;
import com.trhsy.sim.network.packets.S2CHudState;
import moddedmite.rustedironcore.network.Network;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketReader;
import net.minecraft.ResourceLocation;
import net.minecraft.ServerPlayer;

/**
 * 模拟城市的网络层（基于 RustedIronCore 的 {@code Network}/{@code Packet}，Fabric 风格）。
 *
 * <p>通道命名：{@code sim:<用途>}。客户端与服务端各自注册自己能收到的包
 * （{@code registerClientPacketReader} / {@code registerServerPacketReader}）。</p>
 */
public final class SimNetwork {

    /** S2C：让客户端打开蓝图选择界面。 */
    public static final ResourceLocation OPEN_BLUEPRINT_GUI = new ResourceLocation("sim", "open_blueprint_gui");
    /** C2S：客户端选定蓝图并要求建造。 */
    public static final ResourceLocation BUILD_BLUEPRINT = new ResourceLocation("sim", "build_blueprint");
    /** S2C：让客户端打开建筑管理（控制器）界面。 */
    public static final ResourceLocation OPEN_CONTROLLER_GUI = new ResourceLocation("sim", "open_controller_gui");
    /** C2S：雇佣某市民为工人。 */
    public static final ResourceLocation HIRE_WORKER = new ResourceLocation("sim", "hire_worker");
    /** C2S：解雇某工人。 */
    public static final ResourceLocation FIRE_WORKER = new ResourceLocation("sim", "fire_worker");
    /** C2S：建筑管理界面「转动朝向」按钮（旋转整栋建筑内的朝向型方块）。 */
    public static final ResourceLocation ROTATE_FACING = new ResourceLocation("sim", "rotate_facing");
    /** S2C：让客户端打开路径箱路线点管理界面。 */
    public static final ResourceLocation OPEN_PATH_BOX_GUI = new ResourceLocation("sim", "open_path_box_gui");
    /** C2S：路径箱路线点操作（登记 / 清空）。 */
    public static final ResourceLocation UPDATE_PATH_BOX = new ResourceLocation("sim", "update_path_box");
    /** S2C：让客户端打开养殖箱 / 采矿箱配置界面。 */
    public static final ResourceLocation OPEN_WORK_BOX_GUI = new ResourceLocation("sim", "open_work_box_gui");
    /** C2S：养殖箱 / 采矿箱配置更新（启用 / 半径）。 */
    public static final ResourceLocation UPDATE_WORK_BOX = new ResourceLocation("sim", "update_work_box");
    /** C2S：玩家手动指派 / 解除某市民到工作箱。 */
    public static final ResourceLocation ASSIGN_WORK_BOX = new ResourceLocation("sim", "assign_work_box");
    /** S2C：右键启动卷轴 → 客户端弹出模式选择界面（原版 PacketOpenSetupGui）。 */
    public static final ResourceLocation OPEN_RUN_MOD_GUI = new ResourceLocation("sim", "open_run_mod_gui");
    /** C2S：选定启动模式（原版 PacketSetupMod）。 */
    public static final ResourceLocation SETUP_MOD = new ResourceLocation("sim", "setup_mod");
    /** S2C：城市运行状态同步（原版 PacketUpdateMoney），供数据 UI 显示。 */
    public static final ResourceLocation HUD_STATE = new ResourceLocation("sim", "hud_state");

    private SimNetwork() {
    }

    /** 在 main 入口点调用（两侧都会执行）。 */
    public static void init() {
        // 客户端收：打开蓝图界面 / 建筑管理界面 / 路径箱界面 / 养殖采矿箱界面
        PacketReader.registerClientPacketReader(OPEN_BLUEPRINT_GUI, S2COpenBlueprintGui::new);
        PacketReader.registerClientPacketReader(OPEN_CONTROLLER_GUI, S2COpenControllerGui::new);
        PacketReader.registerClientPacketReader(OPEN_PATH_BOX_GUI, S2COpenPathBoxGui::new);
        PacketReader.registerClientPacketReader(OPEN_WORK_BOX_GUI, S2COpenWorkBoxGui::new);
        PacketReader.registerClientPacketReader(OPEN_RUN_MOD_GUI, S2COpenRunModGui::new);
        PacketReader.registerClientPacketReader(HUD_STATE, S2CHudState::new);
        // 服务端收：建造请求 / 雇佣 / 解雇 / 路径箱操作 / 养殖采矿箱操作 / 启动模式
        PacketReader.registerServerPacketReader(BUILD_BLUEPRINT, C2SBuildBlueprint::new);
        PacketReader.registerServerPacketReader(HIRE_WORKER, C2SHireWorker::new);
        PacketReader.registerServerPacketReader(FIRE_WORKER, C2SFireWorker::new);
        PacketReader.registerServerPacketReader(ROTATE_FACING, C2SRotateFacing::new);
        PacketReader.registerServerPacketReader(UPDATE_PATH_BOX, C2SUpdatePathBox::new);
        PacketReader.registerServerPacketReader(UPDATE_WORK_BOX, C2SUpdateWorkBox::new);
        PacketReader.registerServerPacketReader(ASSIGN_WORK_BOX, C2SAssignWorkBox::new);
        PacketReader.registerServerPacketReader(SETUP_MOD, C2SSetupMod::new);
        SimMod.LOGGER.info("[Sim] 网络通道已注册");
    }

    public static void sendToClient(ServerPlayer player, Packet packet) {
        Network.sendToClient(player, packet);
    }

    public static void sendToServer(Packet packet) {
        Network.sendToServer(packet);
    }

    /** 向所有在线玩家推送（原版 {@code NetWorkLoader.net.sendToAll}）。 */
    public static void sendToAll(Packet packet) {
        Network.sendToAllPlayers(packet);
    }

    /**
     * 推送一次城市运行状态到所有在线客户端（数据 UI 同步的唯一入口）。
     *
     * <p>逐玩家按各自真实 dimension 取样：原版 UI 用 dimension==1 决定 20 像素下移，
     * 若统一用主世界 0 覆盖，会把正在下界的玩家的 UI 位置推回主世界。无在线玩家时
     * 退化为 sendToAll（Dimension 不影响离线玩家）。</p>
     */
    public static void syncHudState() {
        try {
            net.minecraft.server.MinecraftServer server = net.minecraft.server.MinecraftServer.getServer();
            if (server == null || server.worldServers == null) {
                return;
            }
            boolean sent = false;
            for (net.minecraft.World w : server.worldServers) {
                if (w == null || w.playerEntities == null) {
                    continue;
                }
                for (Object o : w.playerEntities) {
                    if (o instanceof net.minecraft.ServerPlayer) {
                        net.minecraft.ServerPlayer sp = (net.minecraft.ServerPlayer) o;
                        sendToClient(sp, S2CHudState.capture(sp.dimension));
                        sent = true;
                    }
                }
            }
            if (!sent) {
                sendToAll(S2CHudState.capture(0));
            }
        } catch (Throwable t) {
            // 专用服未完全启动 / 无 configurationManager 时不能让业务调用方崩掉
            com.trhsy.sim.SimMod.LOGGER.warn("[Sim] 推送城市数据 UI 状态失败", t);
        }
    }
}
