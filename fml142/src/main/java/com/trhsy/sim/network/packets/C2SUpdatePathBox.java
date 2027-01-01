package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.network.SimBuf;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.SimPacket;
import com.trhsy.sim.tileentity.TileEntityPath;
import net.minecraft.EntityPlayer;
import net.minecraft.bjo;
import net.minecraft.World;

/**
 * C2S：玩家在路径箱界面操作路线点。
 *
 * <p>{@code action}：0 = 在玩家当前位置登记命名路线点；1 = 清空全部路线点。
 * 服务端权威：按坐标取路径箱 TileEntity，更新后把刷新后的界面推回客户端。</p>
 */
public class C2SUpdatePathBox extends SimPacket {

    public static final int ADD = 0;
    public static final int CLEAR = 1;

    private int x;
    private int y;
    private int z;
    private int action;
    private String name;

    /** 反序列化所需的无参构造（Packet.getNewPacket 用 Class.newInstance() 实例化）。 */
    public C2SUpdatePathBox() {
    }

    public C2SUpdatePathBox(int x, int y, int z, int action, String name) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.name = name;
    }

    /** 反序列化：由基类 readPacketData 调用，与 write 严格对称。 */
    @Override
    public void read(SimBuf buf) {
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
        this.action = buf.readInt();
        this.name = buf.readString();
    }

    @Override
    public void write(SimBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeInt(this.action);
        buf.writeString(this.name);
    }

    @Override
    public void apply(net.minecraft.ServerPlayer player) {
        World world = player.worldObj;
        TileEntityPath te = (TileEntityPath) world.getBlockTileEntity(this.x, this.y, this.z);
        if (te == null) {
            player.addChatMessage("§c[模拟城市] §f路径箱数据丢失，请重新放置。");
            return;
        }
        if (this.action == ADD) {
            String nm = this.name == null || this.name.trim().isEmpty()
                    ? ("路线点" + (te.getPoints().size() + 1)) : this.name.trim();
            int px = (int) Math.floor(player.posX);
            int py = (int) Math.floor(player.posY);
            int pz = (int) Math.floor(player.posZ);
            te.addPoint(nm, px, py, pz);
            player.addChatMessage("§a[模拟城市] §f已登记路线点 §e" + nm
                    + " §7(" + px + "," + py + "," + pz + ")");
            SimMod.LOGGER.info("[Sim] 路径箱({},{},{}) 新增路线点 {}", this.x, this.y, this.z, nm);
        } else if (this.action == CLEAR) {
            te.clearPoints();
            player.addChatMessage("§a[模拟城市] §f已清空全部路线点");
        }
        S2COpenPathBoxGui.resend(player, this.x, this.y, this.z);
    }

}
