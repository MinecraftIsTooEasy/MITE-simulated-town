package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimData;
import com.trhsy.sim.bank.SimBank;
import com.trhsy.sim.data.SimEconomy;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.ResourceLocation;

/**
 * C2S：玩家在 ATM 界面点击出售/购买。服务端权威校验并结算。
 *
 * <p>原版 {@code GuiBankATM} 直接在客户端改钱与背包，专用服下会导致钱被客户端伪造、
 * 服务端不同步。主树把 money 收敛到 {@link SimEconomy}，这里做四道校验：
 * ①玩家在银行 8 格内；②物品确为银行回收品且槽位真实存在；
 * ③购买商品确在当前上架且数量/金额合法；④余额充足，否则拒绝。
 * 校验通过后由服务端改余额、扣/加背包，并重开 ATM 界面刷新上架列表。</p>
 */
public class C2SBankAtm implements Packet {

    public static final int SELL_ONE = 0;
    public static final int SELL_ALL = 1;
    public static final int BUY = 2;

    private final int bankX;
    private final int bankY;
    private final int bankZ;
    private final int action;
    private final int slot;
    private final int itemId;
    private final int quantity;
    /** 客户端当前页（0=START 1=DEPOSIT 2=COMMODITIES），回执时还原，避免每次买卖跳回主菜单。 */
    private final int page;

    public C2SBankAtm(int x, int y, int z, int action, int slot, int itemId, int quantity, int page) {
        this.bankX = x;
        this.bankY = y;
        this.bankZ = z;
        this.action = action;
        this.slot = slot;
        this.itemId = itemId;
        this.quantity = quantity;
        this.page = page;
    }

    public C2SBankAtm(PacketByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(),
                buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.bankX);
        buf.writeInt(this.bankY);
        buf.writeInt(this.bankZ);
        buf.writeInt(this.action);
        buf.writeInt(this.slot);
        buf.writeInt(this.itemId);
        buf.writeInt(this.quantity);
        buf.writeInt(this.page);
    }

    @Override
    public void apply(EntityPlayer player) {
        if (!player.onServer()) {
            return;
        }
        // ① 距离校验：玩家必须在银行控制箱 8 格内
        double dx = player.posX - (this.bankX + 0.5);
        double dy = player.posY - (this.bankY + 0.5);
        double dz = player.posZ - (this.bankZ + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离银行太远了。");
            return;
        }
        if (this.action == SELL_ONE || this.action == SELL_ALL) {
            sell(player);
        } else if (this.action == BUY) {
            buy(player);
        }
        S2COpenBankAtmGui.resend(player, this.bankX, this.bankY, this.bankZ, this.page);
    }

    /** 出售背包物品换钱（原版 DEPOSIT 页：按银行回收价逐个/整堆卖）。 */
    private void sell(EntityPlayer player) {
        if (this.slot < 0 || this.slot >= player.inventory.getSizeInventory()) {
            return;
        }
        ItemStack is = player.inventory.getStackInSlot(this.slot);
        if (is == null || !SimBank.isDepositable(is.getItem())) {
            player.addChatMessage("§c[模拟城市] §f本行不收这种物品。");
            return;
        }
        int count = this.action == SELL_ONE ? 1 : is.stackSize;
        if (count <= 0 || count > is.stackSize) {
            return;
        }
        // 创造模式冻结经济（原版 addMoney 的 gamemode==1 门控）：钱不增，就别白扣玩家物品
        if (com.trhsy.sim.SimData.gameMode == com.trhsy.sim.SimData.MODE_CREATIVE) {
            player.addChatMessage("§c[模拟城市] §f创造模式下城市经济已冻结。");
            return;
        }
        float gained = SimBank.depositPrice(is.getItem()) * count;
        SimEconomy.income(gained, "银行出售 " + is.getDisplayName() + "x" + count);
        com.trhsy.sim.audio.SimSounds.play(player.worldObj, player.posX, player.posY, player.posZ,
                com.trhsy.sim.audio.SimSounds.CASHSHORT, 1.0F, 1.0F);
        is.stackSize -= count;
        if (is.stackSize <= 0) {
            player.inventory.setInventorySlotContents(this.slot, null);
        }
        player.addChatMessage("§a[模拟城市] §f出售 " + count + " 个物品，获得 §e" + SimData.formatMoney(gained));
    }

    /** 购买一件上架商品（原版 COMMODITIES 页购物车结算）。 */
    private void buy(EntityPlayer player) {
        SimBank.Commodity c = SimBank.find(this.itemId);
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
        ItemStack add = new ItemStack(Item.itemsList[this.itemId], qty, c.damage);
        if (!player.inventory.addItemStackToInventory(add)) {
            player.addChatMessage("§c[模拟城市] §f背包已满，无法购买。");
            return;
        }
        SimEconomy.expense(cost, "银行购买 " + add.getDisplayName() + "x" + qty);
        com.trhsy.sim.audio.SimSounds.play(player.worldObj, player.posX, player.posY, player.posZ,
                com.trhsy.sim.audio.SimSounds.CASH, 1.0F, 1.0F);
        for (int i = 0; i < qty; i++) {
            SimBank.consume(this.itemId);
        }
        player.addChatMessage("§a[模拟城市] §f购买的商品价值 " + SimData.formatMoney(cost));
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.BANK_ATM;
    }
}
