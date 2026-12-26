package com.trhsy.sim.network.packets;

import com.trhsy.sim.bank.SimBank;
import com.trhsy.sim.client.gui.GuiCommodityStall;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.npc.SimCommodityStall;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * S2C：打开插花师 / 杂货商商品界面（对齐原版 {@code PacketOpenFlowerGui} /
 * {@code PacketOpenMerchantsGui}）。
 *
 * <p>原版包只带市民 UUID 与工作地点，商品列表在客户端静态生成；主树服务端权威，
 * 随包下发当前上架快照（itemId|damage|qty|price），买卖由 {@link C2SStallTrade} 结算。</p>
 */
public class S2COpenStallGui implements Packet {

    private int stallType;
    private int x;
    private int y;
    private int z;
    private int page;
    private List<String> commodities = new ArrayList<String>();

    public S2COpenStallGui() {
    }

    public S2COpenStallGui(int stallType, int x, int y, int z, List<SimBank.Commodity> goods, int page) {
        this.stallType = stallType;
        this.x = x;
        this.y = y;
        this.z = z;
        this.page = page;
        if (goods != null) {
            for (SimBank.Commodity c : goods) {
                this.commodities.add(c.serialize());
            }
        }
    }

    public S2COpenStallGui(PacketByteBuf buf) {
        this.stallType = buf.readInt();
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        this.page = buf.readInt();
        int n = buf.readInt();
        for (int i = 0; i < n; i++) {
            this.commodities.add(buf.readString());
        }
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.stallType);
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeInt(this.page);
        buf.writeInt(this.commodities.size());
        for (String s : this.commodities) {
            buf.writeString(s);
        }
    }

    @Override
    public void apply(EntityPlayer player) {
        List<SimBank.Commodity> goods = new ArrayList<SimBank.Commodity>();
        for (String s : this.commodities) {
            SimBank.Commodity c = SimBank.Commodity.parse(s);
            if (c != null) {
                goods.add(c);
            }
        }
        Minecraft.getMinecraft().displayGuiScreen(
                new GuiCommodityStall(this.stallType, this.x, this.y, this.z, goods, this.page));
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.OPEN_STALL_GUI;
    }

    /** 服务端：买卖后回执，保留当前上架快照与所在页。 */
    public static void resend(EntityPlayer player, int stallType, int x, int y, int z, int page) {
        if (!(player instanceof net.minecraft.ServerPlayer sp)) {
            return;
        }
        SimNetwork.sendToClient(sp, new S2COpenStallGui(
                stallType, x, y, z, SimCommodityStall.current(stallType), page));
    }
}
