package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimData;
import com.trhsy.sim.bank.SimBank;
import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.npc.SimCommodityStall;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.ResourceLocation;

/**
 * C2S：插花师 / 杂货商界面出售或购买（服务端权威结算，对齐原版
 * {@code GuiFlower.actionPerformed} / {@code GuiMerchants.actionPerformed}）。
 *
 * <p>原版直接在客户端改钱与背包；主树校验 ①玩家距摊位 8 格内 ②物品确属本摊回收品
 * 或当前上架商品 ③余额与背包容量，然后由服务端结算并回执刷新界面。</p>
 */
public class C2SStallTrade implements Packet {

    public static final int SELL_ONE = 0;
    public static final int SELL_ALL = 1;
    public static final int BUY = 2;

    private int stallType;
    private int x;
    private int y;
    private int z;
    private int action;
    private int slot;
    private int itemId;
    private int damage;
    private int quantity;
    private int page;

    public C2SStallTrade() {
    }

    public C2SStallTrade(int stallType, int x, int y, int z, int action,
                         int slot, int itemId, int damage, int quantity, int page) {
        this.stallType = stallType;
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.slot = slot;
        this.itemId = itemId;
        this.damage = damage;
        this.quantity = quantity;
        this.page = page;
    }

    public C2SStallTrade(PacketByteBuf buf) {
        this.stallType = buf.readInt();
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        this.action = buf.readInt();
        this.slot = buf.readInt();
        this.itemId = buf.readInt();
        this.damage = buf.readInt();
        this.quantity = buf.readInt();
        this.page = buf.readInt();
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.stallType);
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeInt(this.action);
        buf.writeInt(this.slot);
        buf.writeInt(this.itemId);
        buf.writeInt(this.damage);
        buf.writeInt(this.quantity);
        buf.writeInt(this.page);
    }

    @Override
    public void apply(EntityPlayer player) {
        if (!player.onServer()) {
            return;
        }
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离摊位太远了。");
            return;
        }
        if (this.action == SELL_ONE || this.action == SELL_ALL) {
            sell(player);
        } else if (this.action == BUY) {
            buy(player);
        }
        S2COpenStallGui.resend(player, this.stallType, this.x, this.y, this.z, this.page);
    }

    private void sell(EntityPlayer player) {
        if (this.slot < 0 || this.slot >= player.inventory.getSizeInventory()) {
            return;
        }
        ItemStack is = player.inventory.getStackInSlot(this.slot);
        if (is == null || !SimCommodityStall.isSellable(this.stallType, is.getItem())) {
            player.addChatMessage("§c[模拟城市] §f本店不收这种物品。");
            return;
        }
        int count = this.action == SELL_ONE ? 1 : is.stackSize;
        if (count <= 0 || count > is.stackSize) {
            return;
        }
        if (SimData.gameMode == SimData.MODE_CREATIVE) {
            player.addChatMessage("§c[模拟城市] §f创造模式下城市经济已冻结。");
            return;
        }
        float gained = SimCommodityStall.sellPrice(this.stallType, is.getItem()) * count;
        SimEconomy.income(gained, "摊位出售 " + is.getDisplayName() + "x" + count);
        com.trhsy.sim.audio.SimSounds.play(player.worldObj, player.posX, player.posY, player.posZ,
                com.trhsy.sim.audio.SimSounds.CASHSHORT, 1.0F, 1.0F);
        is.stackSize -= count;
        if (is.stackSize <= 0) {
            player.inventory.setInventorySlotContents(this.slot, null);
        }
        player.addChatMessage("§a[模拟城市] §f出售 " + count + " 个物品，获得 §e" + SimData.formatMoney(gained));
    }

    private void buy(EntityPlayer player) {
        SimBank.Commodity c = SimCommodityStall.find(this.stallType, this.itemId, this.damage);
        if (c == null) {
            player.addChatMessage("§c[模拟城市] §f该商品已售罄。");
            return;
        }
        int qty = Math.min(this.quantity, c.quantity);
        if (qty <= 0) {
            return;
        }
        float cost = c.priceEach * qty;
        if (Float.isNaN(cost) || Float.isInfinite(cost) || cost <= 0.0F) {
            return;
        }
        if (!SimEconomy.has(cost)) {
            player.addChatMessage("§c[模拟城市] §f费用是 " + SimData.formatMoney(cost)
                    + "，但你只有 " + SimData.formatMoney(SimEconomy.money()));
            return;
        }
        ItemStack add = new ItemStack(Item.itemsList[this.itemId], qty, this.damage);
        if (!player.inventory.addItemStackToInventory(add)) {
            player.addChatMessage("§c[模拟城市] §f背包已满，无法购买。");
            return;
        }
        SimEconomy.expense(cost, "摊位购买 " + add.getDisplayName() + "x" + qty);
        com.trhsy.sim.audio.SimSounds.play(player.worldObj, player.posX, player.posY, player.posZ,
                com.trhsy.sim.audio.SimSounds.CASH, 1.0F, 1.0F);
        for (int i = 0; i < qty; i++) {
            SimCommodityStall.consume(this.stallType, this.itemId, this.damage);
        }
        player.addChatMessage("§a[模拟城市] §f购买的商品价值 " + SimData.formatMoney(cost));
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.STALL_TRADE;
    }
}
