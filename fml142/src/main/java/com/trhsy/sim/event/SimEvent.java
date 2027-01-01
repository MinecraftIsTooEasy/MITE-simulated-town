package com.trhsy.sim.event;

import com.google.common.eventbus.Subscribe;
import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.command.SimCommandHandler;
import com.trhsy.sim.creativetab.SimCreativeTabs;
import com.trhsy.sim.entity.EntityNpc;
import com.trhsy.sim.item.SimItems;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.recipe.SimRecipes;
import com.trhsy.sim.registry.SimBlocks;
import com.trhsy.sim.registry.SimRegistry;
import com.trhsy.sim.util.SimIdTablePatch;
import com.trhsy.sim.util.SimStatPatch;
import net.minecraft.ItemStack;
import net.minecraft.ServerPlayer;
import net.xiaoyu233.fml.reload.event.HandleChatCommandEvent;
import net.xiaoyu233.fml.reload.event.MITEEvents;
import net.xiaoyu233.fml.reload.event.PacketRegisterEvent;
import net.xiaoyu233.fml.reload.event.PlayerLoggedInEvent;

/**
 * 模拟城市 —— FML 1.4.2 事件与注册枢纽。
 *
 * <p>FML 1.4.2 只有 5 个事件；本类集中处理 {@code PacketRegisterEvent} /
 * {@code PlayerLoggedInEvent} / {@code HandleChatCommandEvent}。
 * 内容注册（方块/物品/配方/实体/TileEntity）改为 preInit 直接调用
 * （1.6.4 的方块与物品在构造时即写入 {@code blocksList}/{@code itemsList}）。
 */
public class SimEvent {

    private static boolean registered = false;

    /** 在 preInit 调用：完成全部静态注册 + 挂载事件。 */
    public static void registerAll() {
        if (registered) {
            return;
        }
        registered = true;

        // ★ 必须最先执行，且必须在任何 SimBlocks 引用之前：
        // 本模组方块 ID 从 1780 起，而 R196 的 Block.is_normal_cube_lookup 只有 256 长
        // （Block.<init> 在客户端 Block.java:781 按 blockID 写入）。装了 MITE-ITF 时由 ITF 扩容，
        // 无 ITF 的客户端必须由本补丁自己扩容，否则 SimBlocks.<clinit> 第一个方块就 AIOOBE，
        // 后续配方/蓝图/创世界全部连锁 NoClassDefFoundError（2026-11-06 实机日志实证）。
        SimIdTablePatch.apply();

        // 每步独立 try/catch：任何单步失败都不能阻断后续注册与事件挂载
        // （早期 EntityTypesMixin 在 mixin 包内被直引 → IllegalClassLoadError，
        //  会把后面的 SimItems/SimRecipes 注册、卷轴赠送、sim 指令全部拖垮）。

        // 方块静态构造即注册 blocksList；这里补物品形态
        try {
            SimBlocks.registerItemBlocks();
        } catch (Throwable t) {
            SimMod.LOGGER.error("[Sim] 方块物品形态注册失败", t);
        }

        try {
            SimCreativeTabs.register();
        } catch (Throwable t) {
            SimMod.LOGGER.error("[Sim] 创造页注册失败", t);
        }

        // 触发 SimItems 静态初始化（物品在构造时写入 itemsList）。
        // 此前从未被调用 → 锡锭/工具/护甲/食物/启动卷轴全部未注册（"物品消失"根因）。
        try {
            SimItems.init();
        } catch (Throwable t) {
            SimMod.LOGGER.error("[Sim] 物品注册失败", t);
        }

        // 注册全部配方（锡系/方块/食物/熔炼）。此前全项目无调用点。
        try {
            SimRecipes.register();
        } catch (Throwable t) {
            SimMod.LOGGER.error("[Sim] 配方注册失败", t);
        }

        // 实体注册（EntityTypes.addMapping 是 private static → 反射，已迁出 mixin 包）
        try {
            SimRegistry.registerSimNpc();
        } catch (Throwable t) {
            SimMod.LOGGER.error("[Sim] 市民实体注册失败", t);
        }

        // TileEntity 注册（名称即 NBT save-key，须唯一稳定；addMapping 是 private static → 反射）
        try {
            SimRegistry.registerTileEntities();
        } catch (Throwable t) {
            SimMod.LOGGER.error("[Sim] TileEntity 注册失败", t);
        }

        // 修补 MITE 的 mineBlockStatArray/objectUseStats/objectBreakStats：
        // 本模组方块 ID 从 1780 起，原表仅 256 长，挖高位方块会 AIOOBE 崩溃。
        // 必须在方块/物品均已写入 blocksList/itemsList 之后执行。
        try {
            SimStatPatch.fixStatArrays();
        } catch (Throwable t) {
            SimMod.LOGGER.error("[Sim] 统计数组修补调用失败", t);
        }

        // 事件挂载必须最后，且不被前面任何步骤阻断
        try {
            MITEEvents.MITE_EVENT_BUS.register(new SimEvent());
        } catch (Throwable t) {
            SimMod.LOGGER.error("[Sim] 事件总线注册失败", t);
        }
        SimMod.LOGGER.info("[Sim] FML 1.4.2 注册与事件挂载完成");
    }

    /** 自定义网络包注册（双端）。 */
    @Subscribe
    public void onPacketRegister(PacketRegisterEvent event) {
        SimNetwork.registerPackets(event);
    }

    /**
     * 玩家登录——开局赠送启动卷轴。
     *
     * <p>仅当城市玩法未开启且背包无卷轴时发放（防重复）。
     */
    @Subscribe
    public void onPlayerLoggedIn(PlayerLoggedInEvent event) {
        ServerPlayer player = event.getPlayer();
        if (player == null || SimData.running) {
            return;
        }
        if (player.inventory.hasItem(SimItems.SIM_U_LOADER.itemID)) {
            return;
        }
        player.inventory.addItemStackToInventoryOrDropIt(new ItemStack(SimItems.SIM_U_LOADER));
        player.addChatMessage("§6[模拟城市] §f欢迎！已赠予你一个 §e模拟城市启动卷轴");
        player.addChatMessage("§7右键使用即可开启城市玩法");
        SimMod.LOGGER.info("[Sim] 已向 {} 赠送启动卷轴", player.getEntityName());
    }

    /** 聊天命令（/sim ...）。 */
    @Subscribe
    public void handleChatCommand(HandleChatCommandEvent event) {
        if (SimCommandHandler.handle(event)) {
            event.setExecuteSuccess(true);
        }
    }
}
