package com.trhsy.sim.item;

import com.trhsy.sim.SimData;
import com.trhsy.sim.SimMod;
import com.trhsy.sim.creativetab.SimCreativeTabs;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.S2COpenRunModGui;
import net.minecraft.EntityPlayer;
import net.minecraft.Item;
import net.minecraft.Material;
import net.minecraft.ServerPlayer;

/**
 * 模拟城市启动卷轴（对应原版 {@code com.trhsy.sim.item.ItemSimULoader}，内部名 {@code simReel}）。
 *
 * <p>原版行为：右键 → 打开设置界面（{@code PacketOpenSetupGui}），确认后把
 * {@code ModSimLoader.sim_is_running} 置为 true（即本项目 {@link SimData#running}），
 * 非创造模式会**消耗 1 个**。
 *
 * <p><b>本实现为最小可验证闭环</b>：右键直接开启城市玩法并给出聊天反馈，
 * 暂不弹设置界面（设置 GUI 属于后续的 GUI 批次）。
 * 这样整条存档链路——开启 → 定时备份 → 退出落盘 → 重进读回——现在就能实测。
 */
public class ItemSimULoader extends Item {

    public ItemSimULoader(int id) {
        // ★ 必须带 Material：MITE 启动时会跑 Item.verifyThatAllItemsHaveMaterialsDefined()，
        //   无材质的物品会打 ERROR「Warning: No materials defined for item.simReel.name」。
        //   卷轴本质是纸制品 → Material.paper（此前用无材质的 Item(id, texture) 构造器，故告警）。
        super(id, Material.paper, "sim:sim_u_loader");
        this.setUnlocalizedName("simReel");
        this.setMaxStackSize(1);
        this.setCreativeTab(SimCreativeTabs.TAB);
    }

    @Override
    public boolean onItemRightClick(EntityPlayer player, float partialTick, boolean ctrlIsDown) {
        // ★ 客户端也必须返回 true —— 否则 Minecraft.onPlayerRightClick 会认为"无动作"，
        //   根本不会把这次右键发给服务端（见 Minecraft.java:1279 `!filter.allowsNoActions()`）。
        //   这是 1.6.4/MITE 与 1.12.2 的重要差异：客户端要"占位"回执，服务端才收到 Packet81。
        if (!player.onServer()) {
            return true;
        }

        if (SimData.running) {
            player.addChatMessage("§e[模拟城市] §f城市玩法已经在运行中");
            return true;
        }

        // E3：右键不再直接开启，改为弹三模式选择界面（原版 PacketOpenSetupGui → GuiRunMod）。
        // 模式确认由 C2SSetupMod 在服务端权威处理（设置 running/gameMode + 存档）。
        if (player instanceof ServerPlayer serverPlayer) {
            S2COpenRunModGui packet = new S2COpenRunModGui();
            SimNetwork.sendToClient(serverPlayer, packet);
        }
        // 非创造模式消耗 1 个（原版 ItemSimULoader.onItemRightClick:26-28：右键就扣，不看是否确认）
        if (!player.inCreativeMode()) {
            player.convertOneOfHeldItem(null);
        }
        return true;
    }
}
