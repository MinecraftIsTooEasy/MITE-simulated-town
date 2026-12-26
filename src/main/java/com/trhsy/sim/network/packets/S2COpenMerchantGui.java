package com.trhsy.sim.network.packets;

import com.trhsy.sim.client.gui.GuiMerchant;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;

/**
 * S2C：让客户端打开建筑商（Vocation11）建材买卖界面（原版 {@code PacketOpenMerchantGui}）。
 *
 * <p>原版包只带商人 UUID；主树额外下发建筑控制箱坐标、当前 9 档买入价快照与 9 档每包个数
 * （专用服下客户端与服务端不同 JVM，客户端本地的 {@code PricesForBlocks} 拿不到服务端
 * 动态调价后的结果；每包个数按服务端配置与是否装载原版堆叠模组决定，统一以服务端为准）。</p>
 */
public class S2COpenMerchantGui implements Packet {

    private int x;
    private int y;
    private int z;
    private final float[] prices = new float[9];
    private final int[] packSizes = new int[9];

    public S2COpenMerchantGui(int x, int y, int z, float[] prices, int[] packSizes) {
        this.x = x;
        this.y = y;
        this.z = z;
        if (prices != null) {
            System.arraycopy(prices, 0, this.prices, 0, Math.min(9, prices.length));
        }
        if (packSizes != null) {
            System.arraycopy(packSizes, 0, this.packSizes, 0, Math.min(9, packSizes.length));
        } else {
            java.util.Arrays.fill(this.packSizes, 64);
        }
    }

    public S2COpenMerchantGui(PacketByteBuf buf) {
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        for (int i = 0; i < 9; i++) {
            this.prices[i] = buf.readFloat();
        }
        for (int i = 0; i < 9; i++) {
            this.packSizes[i] = buf.readInt();
        }
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        for (int i = 0; i < 9; i++) {
            buf.writeFloat(this.prices[i]);
        }
        for (int i = 0; i < 9; i++) {
            buf.writeInt(this.packSizes[i]);
        }
    }

    @Override
    public void apply(EntityPlayer player) {
        Minecraft.getMinecraft().displayGuiScreen(
                new GuiMerchant(this.x, this.y, this.z, this.prices, this.packSizes));
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.OPEN_MERCHANT_GUI;
    }
}
