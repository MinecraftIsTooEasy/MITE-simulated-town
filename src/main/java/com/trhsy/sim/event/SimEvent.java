package com.trhsy.sim.event;

import com.google.common.eventbus.Subscribe;
import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.command.SimCommandHandler;
import com.trhsy.sim.entity.EntityNpc;
import com.trhsy.sim.item.SimItems;
import com.trhsy.sim.registry.SimBlocks;
import com.trhsy.sim.tileentity.TileEntityFarm;
import com.trhsy.sim.tileentity.TileEntityMine;
import com.trhsy.sim.tileentity.TileEntityPath;
import net.minecraft.ItemStack;
import net.minecraft.ServerPlayer;
import net.xiaoyu233.fml.reload.event.EntityRegisterEvent;
import net.xiaoyu233.fml.reload.event.EntityRendererRegistryEvent;
import net.xiaoyu233.fml.reload.event.HandleChatCommandEvent;
import net.xiaoyu233.fml.reload.event.ItemRegistryEvent;
import net.xiaoyu233.fml.reload.event.MITEEvents;
import net.xiaoyu233.fml.reload.event.PlayerLoggedInEvent;
import net.xiaoyu233.fml.reload.event.RecipeRegistryEvent;
import net.xiaoyu233.fml.reload.event.SoundsRegisterEvent;
import net.xiaoyu233.fml.reload.event.TileEntityRegisterEvent;
import net.xiaoyu233.fml.reload.event.TileEntityRendererRegisterEvent;
import net.xiaoyu233.fml.reload.utils.IdUtil;

/**
 * FishModLoader 事件枢纽（Guava {@code @Subscribe}）。
 *
 * <p>注意：1.6.4 的方块在构造时就写进 {@code Block.blocksList}，
 * 因此**不需要**方块注册事件（FutureMITE 1.1.1 也未使用 {@code BlockRegistryEvent}）；
 * 方块的物品形态统一走 {@link ItemRegistryEvent#registerItemBlock}。
 *
 * <p>这套 Fish 事件在 FML v4 中会被移除，RIC 侧的新事件见 {@link SimEventRIC}。
 */
public class SimEvent {

    /** 挂载到 FML 事件总线。 */
    public static void register() {
        MITEEvents.MITE_EVENT_BUS.register(new SimEvent());
        SimMod.LOGGER.info("[Sim] FML 事件已挂载");
    }

    /** 物品注册（含方块的物品形态）。 */
    @Subscribe
    public void onItemRegister(ItemRegistryEvent event) {
        SimBlocks.registerItemBlocks(event);
        SimItems.registerItems(event);
    }

    /** 合成与熔炼配方（T2：锡系全套）。 */
    @Subscribe
    public void onRecipeRegister(RecipeRegistryEvent event) {
        com.trhsy.sim.recipe.SimRecipes.register(event);
    }

    /** 音效注册：搬运原版 144 个有 ogg 资源的音效（对齐 {@code SoundRegistry.registerSounds}）。 */
    @Subscribe
    public void onSoundsRegister(SoundsRegisterEvent event) {
        int n = 0;
        for (String name : com.trhsy.sim.audio.SimSounds.ALL) {
            event.register(name);
            n++;
        }
        SimMod.LOGGER.info("[Sim] 已注册 {} 个模拟城市音效", n);
    }

    /** 实体注册。 */
    @Subscribe
    public void onEntityRegister(EntityRegisterEvent event) {
        event.register(EntityNpc.class, SimMod.MOD_ID, "npc", IdUtil.getNextEntityID());
        event.register(com.trhsy.sim.entity.EntityConBox.class, SimMod.MOD_ID, "conbox", IdUtil.getNextEntityID());
        event.register(com.trhsy.sim.entity.EntityDinkEmpty.class, SimMod.MOD_ID, "dinkEmpty", IdUtil.getNextEntityID());
        SimMod.LOGGER.info("[Sim] 已注册市民实体 EntityNpc、悬浮构建箱 EntityConBox 与空酒瓶投掷物 EntityDinkEmpty");
    }

    /** 实体渲染器注册。 */
    @Subscribe
    public void onEntityRendererRegistry(EntityRendererRegistryEvent event) {
        // P3：市民渲染器
    }

    /** TileEntity 注册。 */
    @Subscribe
    public void onTileEntityRegister(TileEntityRegisterEvent event) {
        // 三个工作箱（路径/养殖/采矿）的 TileEntity。名称即 NBT 持久化的 save-key，须唯一且稳定。
        // 未注册的自定义 TE 会在 writeToNBT 时抛 "missing a mapping" 崩存档，故必须在此登记。
        event.register(TileEntityPath.class, "SimPathBox");
        event.register(TileEntityFarm.class, "SimFarmingBox");
        event.register(TileEntityMine.class, "SimMiningBox");
        event.register(com.trhsy.sim.tileentity.TileEntityWindmill.class, "SimWindmill");
        SimMod.LOGGER.info("[Sim] 已注册 3 个工作箱 TileEntity 与风车 TileEntity");
    }

    /** TileEntity 渲染器注册。 */
    @Subscribe
    public void onTileEntityRendererRegister(TileEntityRendererRegisterEvent event) {
        // P1 后续
    }

    /**
     * 玩家登录。
     *
     * <p><b>开局赠送启动卷轴</b>（用户明确要求：卷轴应当是开局即赠送，而不是靠指令获得）。
     * 判定条件：城市玩法尚未开启 **且** 背包里没有卷轴时才发，因此
     * 捡回/丢掉的卷轴不会重复发放，开启后再登录也不会再给。
     */
    @Subscribe
    public void onPlayerLoggedIn(PlayerLoggedInEvent event) {
        ServerPlayer player = event.getPlayer();
        // ⚠ 必须放在任何 return 之前：专用服"先开服、玩家后进"时，补生成调度器
        // 早已超时放弃（gaveUp），这里不重新放行就永远没人补；running=true 的老档
        // 恰恰是最需要补生成的情况，不能被下面的 return 挡掉。
        com.trhsy.sim.data.SimNpcRebuildScheduler.onPlayerLoggedIn();
        // 无论新老档、玩法是否开启，登录即推送一次权威状态：客户端的 SimData/SimEconomy
        // 是各自 JVM 的静态副本，不推就永远显示"未开启/第0天/默认余额"。
        if (player != null && player.worldObj != null && !player.worldObj.isRemote) {
            com.trhsy.sim.network.SimNetwork.sendToClient(player,
                    com.trhsy.sim.network.packets.S2CHudState.capture(player.dimension));
            // 原版 SimConfigSync.playerLoggedIn：登录即下发服务端 Gameplay + Nameplay 配置
            com.trhsy.sim.network.SimNetwork.sendToClient(player,
                    com.trhsy.sim.network.packets.S2CSimConfigSync.fromServer());
        }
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

    /** 聊天命令。 */
    @Subscribe
    public void handleChatCommand(HandleChatCommandEvent event) {
        if (SimCommandHandler.handle(event)) {
            event.setExecuteSuccess(true);
        }
    }
}
