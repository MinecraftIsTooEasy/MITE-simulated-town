package com.trhsy.sim.network.packets;

import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.tileentity.TileEntityWindmill;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.ItemStack;
import net.minecraft.ResourceLocation;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntity;
import net.minecraft.World;

/**
 * C2S：风车 2 格与玩家背包之间的服务端权威物品转移。
 *
 * <p>action：0=背包槽 → 风车输入槽；1=风车输入槽 → 背包；2=风车输出槽 → 背包。
 * 8 格距离校验 + 背包容量校验在服务端完成，操作后回执最新快照。</p>
 */
public class C2SWindmillTransfer implements Packet {

    public static final int PUT_INPUT = 0;
    public static final int TAKE_INPUT = 1;
    public static final int TAKE_OUTPUT = 2;

    private int x, y, z;
    private int action;
    private int slot;
    private int count;

    public C2SWindmillTransfer() {
    }

    public C2SWindmillTransfer(int x, int y, int z, int action, int slot, int count) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.slot = slot;
        this.count = count;
    }

    public C2SWindmillTransfer(PacketByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readInt(),
                buf.readInt(), buf.readInt(), buf.readInt());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeInt(this.action);
        buf.writeInt(this.slot);
        buf.writeInt(this.count);
    }

    @Override
    public void apply(EntityPlayer player) {
        if (!player.onServer() || !(player instanceof ServerPlayer sp)) {
            return;
        }
        World world = player.worldObj;
        if (world == null || world.isRemote) {
            return;
        }
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离风车太远了。");
            return;
        }
        TileEntity te = world.getBlockTileEntity(this.x, this.y, this.z);
        if (!(te instanceof TileEntityWindmill tile)) {
            return;
        }
        if (this.action == PUT_INPUT) {
            // 槽位合法性必须先于 getStackInSlot 校验：客户端伪造负数/越界 slot 时
            // 先访问数组会直接抛异常打断服务端 tick，而不是安静拒绝。
            if (this.slot < 0 || this.slot >= player.inventory.getSizeInventory()) {
                return;
            }
            ItemStack held = player.inventory.getStackInSlot(this.slot);
            if (held == null) {
                return;
            }
            ItemStack input = tile.getStackInSlot(0);
            int toMove = Math.max(1, Math.min(this.count > 0 ? this.count : held.stackSize, held.stackSize));
            if (input != null
                    && (input.itemID != held.itemID || input.getItemDamage() != held.getItemDamage())) {
                return;
            }
            int limit = Math.min(tile.getInventoryStackLimit(),
                    input == null ? held.getMaxStackSize() : input.getMaxStackSize());
            int existing = input == null ? 0 : input.stackSize;
            toMove = Math.min(toMove, limit - existing);
            if (toMove <= 0) {
                return;
            }
            if (input == null) {
                ItemStack copy = held.copy();
                copy.stackSize = toMove;
                tile.setInventorySlotContents(0, copy);
            } else {
                input.stackSize += toMove;
                tile.onInventoryChanged();
            }
            held.stackSize -= toMove;
            if (held.stackSize <= 0) {
                player.inventory.setInventorySlotContents(this.slot, null);
            }
        } else if (this.action == TAKE_INPUT || this.action == TAKE_OUTPUT) {
            int tileSlot = this.action == TAKE_INPUT ? 0 : 1;
            ItemStack stack = tile.getStackInSlot(tileSlot);
            if (stack == null) {
                return;
            }
            int toMove = Math.max(1, Math.min(this.count > 0 ? this.count : stack.stackSize, stack.stackSize));
            ItemStack taken = tile.decrStackSize(tileSlot, toMove);
            if (taken == null) {
                return;
            }
            if (!player.inventory.addItemStackToInventory(taken) && taken.stackSize > 0) {
                tile.setInventorySlotContents(tileSlot, taken);
                player.addChatMessage("§c[模拟城市] §f背包已满，无法取出。");
                return;
            }
        }
        SimNetwork.sendToClient(sp, S2COpenWindmillGui.create(tile));
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.WINDMILL_TRANSFER;
    }
}
