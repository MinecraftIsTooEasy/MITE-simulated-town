package com.trhsy.sim.network.packets;

import com.trhsy.sim.client.gui.GuiPathBox;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.tileentity.TileEntityPath;
import com.trhsy.sim.tileentity.WorkBoxHelper;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;
import net.minecraft.ServerPlayer;
import net.minecraft.TileEntity;
import net.minecraft.World;

import java.util.ArrayList;
import java.util.List;

/**
 * S2C：让客户端打开「路径箱」界面，携带路线点 + 当前快递员 + 可派遣市民名单。
 */
public class S2COpenPathBoxGui implements Packet {

    private final int x;
    private final int y;
    private final int z;
    private final List<String> points;       // "名称|x|y|z"
    private final String workerEntry;         // "uuid|姓名|熟练度" 或 null
    private final List<String> candidates;    // "uuid|姓名|熟练度"（按建造熟练度降序）

    public S2COpenPathBoxGui(int x, int y, int z, List<String> points,
                            String workerEntry, List<String> candidates) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.points = points;
        this.workerEntry = workerEntry;
        this.candidates = candidates;
    }

    public S2COpenPathBoxGui(PacketByteBuf buf) {
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        int n = buf.readInt();
        this.points = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            this.points.add(buf.readString());
        }
        this.workerEntry = buf.readBoolean() ? buf.readString() : null;
        this.candidates = readList(buf);
    }

    @Override
   public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        int n = this.points == null ? 0 : this.points.size();
        buf.writeInt(n);
        if (n > 0) {
            for (String s : this.points) {
                buf.writeString(s);
            }
        }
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
                new GuiPathBox(this.x, this.y, this.z, this.points, this.workerEntry, this.candidates));
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.OPEN_PATH_BOX_GUI;
    }

    /** 操作后服务端主动把刷新后的界面推回客户端。 */
    public static void resend(EntityPlayer player, int x, int y, int z) {
        if (player instanceof ServerPlayer sp) {
            S2COpenPathBoxGui p = create(sp.worldObj, x, y, z);
            if (p != null) {
                SimNetwork.sendToClient(sp, p);
            }
        }
    }

    /** 服务端工厂：读取路径箱 TileEntity 的路线点、当前快递员与可派遣名单。 */
    public static S2COpenPathBoxGui create(World world, int x, int y, int z) {
        if (world == null) {
            return null;
        }
        TileEntity te0 = world.getBlockTileEntity(x, y, z);
        TileEntityPath te = te0 instanceof TileEntityPath ? (TileEntityPath) te0 : null;
        List<String> pts = te != null ? new ArrayList<>(te.getPoints()) : new ArrayList<>();
        String worker = te != null ? WorkBoxHelper.workerEntry(te.getWorkerId(), TileEntityPath.TYPE) : null;
        List<String> candidates = te != null ? WorkBoxHelper.candidateEntries(TileEntityPath.TYPE) : new ArrayList<>();
        return new S2COpenPathBoxGui(x, y, z, pts, worker, candidates);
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
