package com.trhsy.sim.network.packets;

import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.npc.SimMerchant;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;

/**
 * C2S：玩家在建筑商界面点「* 购买 *」（原版 {@code PacketBuyStuff}）。
 *
 * <p>原版包带商人 UUID 与 9 档数量，直接调 {@code fd.job.buyStuff(quantities)}。
 * 主树服务端权威：校验建筑是建筑商工作地、玩家在 8 格内、建筑商在岗，
 * 再由 {@link SimMerchant#buy} 校验余额并结算。</p>
 */
public class C2SMerchantBuy implements Packet {

    private final int x;
    private final int y;
    private final int z;
    private final int[] quantities = new int[9];

    public C2SMerchantBuy(int x, int y, int z, int[] quantities) {
        this.x = x;
        this.y = y;
        this.z = z;
        if (quantities != null) {
            System.arraycopy(quantities, 0, this.quantities, 0, Math.min(9, quantities.length));
        }
    }

    public C2SMerchantBuy(PacketByteBuf buf) {
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        for (int i = 0; i < 9; i++) {
            this.quantities[i] = buf.readInt();
        }
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        for (int i = 0; i < 9; i++) {
            buf.writeInt(this.quantities[i]);
        }
    }

    @Override
    public void apply(EntityPlayer player) {
        if (!player.onServer()) {
            return;
        }
        SimBuilding b = BuildingManager.getByControl(this.x, this.y, this.z);
        if (b == null || !"建筑商".equals(b.workType)) {
            return;
        }
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离建筑商太远了。");
            return;
        }
        if (!SimMerchant.isMerchantOnDuty(b)) {
            player.addChatMessage("§c[模拟城市] §f建筑商不在岗位上。");
            return;
        }
        SimMerchant.buy(player, b, this.quantities);
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.MERCHANT_BUY;
    }
}
