package com.trhsy.sim.network.packets;

import com.trhsy.sim.client.gui.GuiRunMod;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;

/**
 * S2C：服务端收到启动卷轴右键后，让客户端弹出三模式选择界面
 * （对应原版右键卷轴 → {@code PacketOpenSetupGui} → {@code GuiRunMod}）。
 */
public class S2COpenRunModGui implements Packet {

    public S2COpenRunModGui() {
    }

    public S2COpenRunModGui(PacketByteBuf buf) {
        // 无载荷
    }

    @Override
    public void write(PacketByteBuf buf) {
        // 无载荷
    }

    @Override
    public void apply(EntityPlayer player) {
        Minecraft.getMinecraft().displayGuiScreen(new GuiRunMod());
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.OPEN_RUN_MOD_GUI;
    }
}
