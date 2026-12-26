package com.trhsy.sim.network.packets;

import com.trhsy.sim.bank.SimBank;
import com.trhsy.sim.client.gui.GuiBankATM;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * S2C：让客户端打开银行 ATM 界面（对齐原版 {@code PacketOpenBankATMGui}）。
 *
 * <p>原版包只带行长 UUID + 银行 workPlace 坐标（商品列表在客户端静态生成）。
 * 主树是服务端权威架构，额外下发当前上架商品快照（itemId|damage|qty|price），
 * 买入/卖出由 {@code C2SBankAtm} 在服务端校验并结算，客户端只负责显示。</p>
 */
public class S2COpenBankAtmGui implements Packet {

    private int bankX;
    private int bankY;
    private int bankZ;
    private int dimension;
    private int page;
    private List<String> commodities = new ArrayList<>();

    public S2COpenBankAtmGui() {
    }

    public S2COpenBankAtmGui(int x, int y, int z, int dimension, List<SimBank.Commodity> goods) {
        this(x, y, z, dimension, goods, 0);
    }

    public S2COpenBankAtmGui(int x, int y, int z, int dimension, List<SimBank.Commodity> goods, int page) {
        this.bankX = x;
        this.bankY = y;
        this.bankZ = z;
        this.dimension = dimension;
        this.page = page;
        if (goods != null) {
            for (SimBank.Commodity c : goods) {
                this.commodities.add(c.serialize());
            }
        }
    }

    public S2COpenBankAtmGui(PacketByteBuf buf) {
        this.bankX = buf.readInt();
        this.bankY = buf.readInt();
        this.bankZ = buf.readInt();
        this.dimension = buf.readInt();
        this.page = buf.readInt();
        int n = buf.readInt();
        for (int i = 0; i < n; i++) {
            this.commodities.add(buf.readString());
        }
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.bankX);
        buf.writeInt(this.bankY);
        buf.writeInt(this.bankZ);
        buf.writeInt(this.dimension);
        buf.writeInt(this.page);
        buf.writeInt(this.commodities.size());
        for (String s : this.commodities) {
            buf.writeString(s);
        }
    }

    @Override
    public void apply(EntityPlayer player) {
        List<SimBank.Commodity> goods = new ArrayList<>();
        for (String s : this.commodities) {
            SimBank.Commodity c = SimBank.Commodity.parse(s);
            if (c != null) {
                goods.add(c);
            }
        }
        Minecraft.getMinecraft().displayGuiScreen(
                new GuiBankATM(this.bankX, this.bankY, this.bankZ, this.dimension, goods, this.page));
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.OPEN_BANK_ATM_GUI;
    }

    /** 服务端：按银行控制箱坐标刷新 ATM 界面（每次买卖后回执，上架列表同步）。 */
    public static void resend(EntityPlayer player, int x, int y, int z, int page) {
        if (!(player instanceof net.minecraft.ServerPlayer sp)) {
            return;
        }
        // 原版商品列表只在为空时刷新，买卖后不重掷；这里同样保留当前上架快照。
        List<SimBank.Commodity> goods = SimBank.current().isEmpty()
                ? SimBank.refresh() : SimBank.current();
        SimNetwork.sendToClient(sp, new S2COpenBankAtmGui(x, y, z, player.dimension, goods, page));
    }
}
