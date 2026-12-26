package com.trhsy.sim.network;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.network.packets.C2SBuildBlueprint;
import com.trhsy.sim.network.packets.C2SSetConstructorArchitect;
import com.trhsy.sim.network.packets.C2SFireWorker;
import com.trhsy.sim.network.packets.C2SRotateFacing;
import com.trhsy.sim.network.packets.C2SDemolishBuilding;
import com.trhsy.sim.network.packets.C2SHireWorker;
import com.trhsy.sim.network.packets.C2SUpdatePathBox;
import com.trhsy.sim.network.packets.C2SUpdateWorkBox;
import com.trhsy.sim.network.packets.C2SAssignWorkBox;
import com.trhsy.sim.network.packets.C2SSetupMod;
import com.trhsy.sim.network.packets.C2SOpenFolkGui;
import com.trhsy.sim.network.packets.C2SBankAtm;
import com.trhsy.sim.network.packets.C2SMerchantBuy;
import com.trhsy.sim.network.packets.C2SMerchantSell;
import com.trhsy.sim.network.packets.C2SStallTrade;
import com.trhsy.sim.network.packets.C2SPourMilk;
import com.trhsy.sim.network.packets.S2COpenStallGui;
import com.trhsy.sim.network.packets.S2CSimConfigSync;
import com.trhsy.sim.network.packets.S2COpenWindmillGui;
import com.trhsy.sim.network.packets.C2SWindmillTransfer;
import com.trhsy.sim.network.packets.C2SOpenTerrainGui;
import com.trhsy.sim.network.packets.C2STerrainForm;
import com.trhsy.sim.network.packets.S2COpenTerrainGui;
import com.trhsy.sim.network.packets.S2COpenBankAtmGui;
import com.trhsy.sim.network.packets.S2COpenMerchantGui;
import com.trhsy.sim.network.packets.S2COpenBlueprintGui;
import com.trhsy.sim.network.packets.S2COpenControllerGui;
import com.trhsy.sim.network.packets.S2COpenPathBoxGui;
import com.trhsy.sim.network.packets.S2COpenRunModGui;
import com.trhsy.sim.network.packets.S2COpenWorkBoxGui;
import com.trhsy.sim.network.packets.S2COpenFolkGui;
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
    /** C2S：建筑盒界面指派 / 取消指派建筑师（原版 PacketHireFolk）。 */
    public static final ResourceLocation SET_CONSTRUCTOR_ARCHITECT = new ResourceLocation("sim", "set_constructor_architect");
    /** S2C：让客户端打开建筑管理（控制器）界面。 */
    public static final ResourceLocation OPEN_CONTROLLER_GUI = new ResourceLocation("sim", "open_controller_gui");
    /** C2S：雇佣某市民为工人。 */
    public static final ResourceLocation HIRE_WORKER = new ResourceLocation("sim", "hire_worker");
    /** C2S：解雇某工人。 */
    public static final ResourceLocation FIRE_WORKER = new ResourceLocation("sim", "fire_worker");
    /** C2S：建筑管理界面「转动朝向」按钮（旋转整栋建筑内的朝向型方块）。 */
    public static final ResourceLocation ROTATE_FACING = new ResourceLocation("sim", "rotate_facing");
    /** C2S：建筑管理界面「拆除建筑」按钮（清结构方块 + 驱逐居民/解雇工人 + 注销）。 */
    public static final ResourceLocation DEMOLISH_BUILDING = new ResourceLocation("sim", "demolish_building");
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
    /** C2S：右键市民请求打开其信息界面（原版 EntityNpc 右键 → PacketOpenFolkGui 触发链）。 */
    public static final ResourceLocation OPEN_FOLK_GUI = new ResourceLocation("sim", "open_folk_gui");
    /** S2C：携带市民展示数据，命令客户端打开 GuiFolk（原版 PacketOpenFolkGui）。 */
    public static final ResourceLocation FOLK_DATA = new ResourceLocation("sim", "folk_data");
    /** C2S：ATM 出售/购买请求（原版 GuiBankATM 客户端直改钱，主树改服务端权威）。 */
    public static final ResourceLocation BANK_ATM = new ResourceLocation("sim", "bank_atm");
    /** S2C：携带银行坐标与上架商品，命令客户端打开 GuiBankATM（原版 PacketOpenBankATMGui）。 */
    public static final ResourceLocation OPEN_BANK_ATM_GUI = new ResourceLocation("sim", "open_bank_atm_gui");
    /** S2C：携带建筑坐标与 9 档建材买价，命令客户端打开 GuiMerchant（原版 PacketOpenMerchantGui）。 */
    public static final ResourceLocation OPEN_MERCHANT_GUI = new ResourceLocation("sim", "open_merchant_gui");
    /** C2S：建筑商界面「* 购买 *」（原版 PacketBuyStuff）。 */
    public static final ResourceLocation MERCHANT_BUY = new ResourceLocation("sim", "merchant_buy");
    /** C2S：建筑商界面「我想卖建筑材料」（原版 PacketSellStuff）。 */
    public static final ResourceLocation MERCHANT_SELL = new ResourceLocation("sim", "merchant_sell");
    /** S2C：打开插花师 / 杂货商商品界面（原版 PacketOpenFlowerGui / PacketOpenMerchantsGui）。 */
    public static final ResourceLocation OPEN_STALL_GUI = new ResourceLocation("sim", "open_stall_gui");
    /** C2S：插花师 / 杂货商界面出售或购买请求。 */
    public static final ResourceLocation STALL_TRADE = new ResourceLocation("sim", "stall_trade");
    /** S2C：玩家登录时下发服务端权威配置与原版可配姓名表（原版 ConfigSyncPacket）。 */
    public static final ResourceLocation CONFIG_SYNC = new ResourceLocation("sim", "config_sync");
    /** S2C：打开风车熔炼界面（原版 PacketOpenWindmillGui）。 */
    public static final ResourceLocation OPEN_WINDMILL_GUI = new ResourceLocation("sim", "open_windmill_gui");
    /** C2S：风车 2 格与玩家背包之间的物品转移。 */
    public static final ResourceLocation WINDMILL_TRANSFER = new ResourceLocation("sim", "windmill_transfer");
    /** S2C：打开地形规划选项界面（原版 GuiBlockConstructorBlock 第 13 页）。 */
    public static final ResourceLocation OPEN_TERRAIN_GUI = new ResourceLocation("sim", "open_terrain_gui");
    /** C2S：请求打开地形规划选项界面。 */
    public static final ResourceLocation REQUEST_TERRAIN_GUI = new ResourceLocation("sim", "request_terrain_gui");
    /** C2S：指派在岗工人执行指定地形规划（原版 PacketSendTerrainType）。 */
    public static final ResourceLocation TERRAIN_FORM = new ResourceLocation("sim", "terrain_form");
    /** C2S：Ctrl+右键奶桶（MITE 原生 / sim:bucket_milk），倒出液体牛奶源块。 */
    public static final ResourceLocation POUR_MILK = new ResourceLocation("sim", "pour_milk");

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
        PacketReader.registerClientPacketReader(FOLK_DATA, S2COpenFolkGui::new);
        PacketReader.registerClientPacketReader(OPEN_BANK_ATM_GUI, S2COpenBankAtmGui::new);
        PacketReader.registerClientPacketReader(OPEN_MERCHANT_GUI, S2COpenMerchantGui::new);
        PacketReader.registerClientPacketReader(OPEN_STALL_GUI, S2COpenStallGui::new);
        PacketReader.registerClientPacketReader(CONFIG_SYNC, S2CSimConfigSync::new);
        PacketReader.registerClientPacketReader(OPEN_WINDMILL_GUI, S2COpenWindmillGui::new);
        PacketReader.registerClientPacketReader(OPEN_TERRAIN_GUI, S2COpenTerrainGui::new);
        // 服务端收：建造请求 / 雇佣 / 解雇 / 路径箱操作 / 养殖采矿箱操作 / 启动模式
        PacketReader.registerServerPacketReader(BUILD_BLUEPRINT, C2SBuildBlueprint::new);
        PacketReader.registerServerPacketReader(SET_CONSTRUCTOR_ARCHITECT, C2SSetConstructorArchitect::new);
        PacketReader.registerServerPacketReader(HIRE_WORKER, C2SHireWorker::new);
        PacketReader.registerServerPacketReader(FIRE_WORKER, C2SFireWorker::new);
        PacketReader.registerServerPacketReader(ROTATE_FACING, C2SRotateFacing::new);
        PacketReader.registerServerPacketReader(DEMOLISH_BUILDING, C2SDemolishBuilding::new);
        PacketReader.registerServerPacketReader(UPDATE_PATH_BOX, C2SUpdatePathBox::new);
        PacketReader.registerServerPacketReader(UPDATE_WORK_BOX, C2SUpdateWorkBox::new);
        PacketReader.registerServerPacketReader(ASSIGN_WORK_BOX, C2SAssignWorkBox::new);
        PacketReader.registerServerPacketReader(SETUP_MOD, C2SSetupMod::new);
        PacketReader.registerServerPacketReader(OPEN_FOLK_GUI, C2SOpenFolkGui::new);
        PacketReader.registerServerPacketReader(BANK_ATM, C2SBankAtm::new);
        PacketReader.registerServerPacketReader(MERCHANT_BUY, C2SMerchantBuy::new);
        PacketReader.registerServerPacketReader(MERCHANT_SELL, C2SMerchantSell::new);
        PacketReader.registerServerPacketReader(STALL_TRADE, C2SStallTrade::new);
        PacketReader.registerServerPacketReader(WINDMILL_TRANSFER, C2SWindmillTransfer::new);
        PacketReader.registerServerPacketReader(REQUEST_TERRAIN_GUI, C2SOpenTerrainGui::new);
        PacketReader.registerServerPacketReader(TERRAIN_FORM, C2STerrainForm::new);
        PacketReader.registerServerPacketReader(POUR_MILK, C2SPourMilk::new);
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
