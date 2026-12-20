package com.trhsy.sim.network.packets;

import com.trhsy.sim.client.gui.GuiWorkBox;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.tileentity.TileEntityFarm;
import com.trhsy.sim.tileentity.TileEntityMine;
import com.trhsy.sim.tileentity.WorkBoxHelper;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;
import net.minecraft.ServerPlayer;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.List;

/**
 * S2C：让客户端打开「养殖箱 / 采矿箱」配置界面，携带当前启用状态、工作半径、当前派遣与可派遣市民名单。
 */
public class S2COpenWorkBoxGui implements Packet {

    private final int x;
    private final int y;
    private final int z;
    private final String title;      // "养殖箱" / "采矿箱"
    private final String workType;   // "farm" / "mine"
    private final boolean active;
    private final int radius;
    private final String workerEntry;        // "uuid|姓名|熟练度" 或 null
    private final List<String> candidates;   // "uuid|姓名|熟练度"（按相关熟练度降序）

    public S2COpenWorkBoxGui(int x, int y, int z, String title, String workType,
                            boolean active, int radius, String workerEntry, List<String> candidates) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.title = title;
        this.workType = workType;
        this.active = active;
        this.radius = radius;
        this.workerEntry = workerEntry;
        this.candidates = candidates;
    }

    public S2COpenWorkBoxGui(PacketByteBuf buf) {
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        this.title = buf.readString();
        this.workType = buf.readString();
        this.active = buf.readBoolean();
        this.radius = buf.readInt();
        this.workerEntry = buf.readBoolean() ? buf.readString() : null;
        this.candidates = readList(buf);
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeString(this.title);
        buf.writeString(this.workType);
        buf.writeBoolean(this.active);
        buf.writeInt(this.radius);
        if (this.workerEntry != null) {
            buf.writeBoolean(true);
            buf.writeString(this.workerEntry);
        } else {
            buf.writeBoolean(false);
        }
        writeList(buf, this.candidates);
    }

    @Override
    public void apply(EntityPlayer player) {
        Minecraft.getMinecraft().displayGuiScreen(
                new GuiWorkBox(this.x, this.y, this.z, this.title, this.workType,
                        this.active, this.radius, this.workerEntry, this.candidates));
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.OPEN_WORK_BOX_GUI;
    }

    /** 操作后服务端主动把刷新后的界面推回客户端。 */
    public static void resend(EntityPlayer player, int x, int y, int z) {
        if (player instanceof ServerPlayer sp) {
            S2COpenWorkBoxGui p = create(sp.worldObj, x, y, z);
            if (p != null) {
                SimNetwork.sendToClient(sp, p);
            }
        }
    }

    /** 服务端工厂：按坐标判断养殖箱/采矿箱并读取其 TileEntity 配置 + 派遣名单。 */
    public static S2COpenWorkBoxGui create(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        if (world.getBlock(x, y, z) == com.trhsy.sim.registry.SimBlocks.FARMING_BOX) {
            TileEntityFarm te = (TileEntityFarm) world.getBlockTileEntity(x, y, z);
            if (te == null) {
                return null;
            }
            int type = TileEntityFarm.TYPE;
            return new S2COpenWorkBoxGui(x, y, z, "养殖箱", "farm", te.active, te.radius,
                    WorkBoxHelper.workerEntry(te.getWorkerId(), type),
                    WorkBoxHelper.candidateEntries(type));
        }
        if (world.getBlock(x, y, z) == com.trhsy.sim.registry.SimBlocks.MINING_BOX) {
            TileEntityMine te = (TileEntityMine) world.getBlockTileEntity(x, y, z);
            if (te == null) {
                return null;
            }
            int type = TileEntityMine.TYPE;
            return new S2COpenWorkBoxGui(x, y, z, "采矿箱", "mine", te.active, te.radius,
                    WorkBoxHelper.workerEntry(te.getWorkerId(), type),
                    WorkBoxHelper.candidateEntries(type));
        }
        return null;
    }

    private static List<String> readList(PacketByteBuf buf) {
        int n = buf.readInt();
        List<String> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(buf.readString());
        }
        return list;
    }

    private static void writeList(PacketByteBuf buf, List<String> list) {
        int n = list == null ? 0 : list.size();
        buf.writeInt(n);
        if (n > 0) {
            for (String s : list) {
                buf.writeString(s);
            }
        }
    }
}
