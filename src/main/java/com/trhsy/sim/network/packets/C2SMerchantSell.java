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
 * C2S：玩家在建筑商界面点「我想卖建筑材料」（原版 {@code PacketSellStuff}）。
 *
 * <p>服务端校验建筑/距离/在岗后，由 {@link SimMerchant#sell} 扫描建筑附近第一个容器，
 * 回收整组（一组个数按配置取原版 64 或 MITE 堆叠上限）的九种建材之一。</p>
 */
public class C2SMerchantSell implements Packet {

    private final int x;
    private final int y;
    private final int z;

    public C2SMerchantSell(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public C2SMerchantSell(PacketByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readInt());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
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
        SimMerchant.sell(player, b);
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.MERCHANT_SELL;
    }
}
