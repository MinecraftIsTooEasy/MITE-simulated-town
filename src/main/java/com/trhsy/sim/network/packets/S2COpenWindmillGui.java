package com.trhsy.sim.network.packets;

import com.trhsy.sim.client.gui.GuiWindmill;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.tileentity.TileEntityWindmill;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.ItemStack;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;

/**
 * S2C：打开风车熔炼界面（对齐原版 {@code PacketOpenWindmillGui}）。
 *
 * <p>携带坐标、2 格物品快照（{@code itemId|damage|size}）与熔炼进度；
 * 所有移入/移出由 {@link C2SWindmillTransfer} 服务端权威执行后回执刷新。</p>
 */
public class S2COpenWindmillGui implements Packet {

    private int x, y, z;
    private String input = "";
    private String output = "";
    private int cookTime;
    private int burnTime;

    public S2COpenWindmillGui() {
    }

    public static S2COpenWindmillGui create(TileEntityWindmill tile) {
        if (tile == null) {
            return null;
        }
        S2COpenWindmillGui p = new S2COpenWindmillGui();
        p.x = tile.xCoord;
        p.y = tile.yCoord;
        p.z = tile.zCoord;
        p.input = serialize(tile.getStackInSlot(0));
        p.output = serialize(tile.getStackInSlot(1));
        p.cookTime = tile.cookTime;
        p.burnTime = tile.burnTime;
        return p;
    }

    private static String serialize(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return "";
        }
        return stack.itemID + "|" + stack.getItemDamage() + "|" + stack.stackSize;
    }

    public S2COpenWindmillGui(PacketByteBuf buf) {
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        this.input = buf.readString();
        this.output = buf.readString();
        this.cookTime = buf.readInt();
        this.burnTime = buf.readInt();
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeString(this.input == null ? "" : this.input);
        buf.writeString(this.output == null ? "" : this.output);
        buf.writeInt(this.cookTime);
        buf.writeInt(this.burnTime);
    }

    @Override
    public void apply(EntityPlayer player) {
        Minecraft.getMinecraft().displayGuiScreen(new GuiWindmill(this));
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.OPEN_WINDMILL_GUI;
    }

    public int x() { return this.x; }
    public int y() { return this.y; }
    public int z() { return this.z; }
    public String input() { return this.input; }
    public String output() { return this.output; }
    public int cookTime() { return this.cookTime; }
    public int burnTime() { return this.burnTime; }
}
