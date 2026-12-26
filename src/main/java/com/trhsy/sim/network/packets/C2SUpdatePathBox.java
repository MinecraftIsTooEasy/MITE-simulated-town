package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.tileentity.TileEntityPath;
import com.trhsy.sim.tileentity.WorkBoxHelper;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;
import net.minecraft.TileEntity;
import net.minecraft.World;

/**
 * C2S：玩家在路径箱界面操作路线点。
 *
 * <p>{@code action}：0 = 在玩家当前位置登记命名路线点；1 = 清空全部路线点。
 * 服务端权威：按坐标取路径箱 TileEntity，更新后把刷新后的界面推回客户端。</p>
 */
public class C2SUpdatePathBox implements Packet {

    public static final int ADD = 0;
    public static final int CLEAR = 1;

    private final int x;
    private final int y;
    private final int z;
    private final int action;
    private final String name;

    public C2SUpdatePathBox(int x, int y, int z, int action, String name) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.name = name;
    }

    public C2SUpdatePathBox(PacketByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readString());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeInt(this.action);
        buf.writeString(this.name);
    }

    @Override
    public void apply(EntityPlayer player) {
        if (!player.onServer()) {
            return;
        }
        // 距离校验（8 格内），与其它 C2S 操作包一致，防止远程操作任意坐标的路径箱。
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离路径箱太远了。");
            return;
        }
        World world = player.worldObj;
        // 先核对方块身份再取 TileEntity：客户端伪造坐标指向别的 TileEntity 时，
        // 直接强转会抛 ClassCastException 打断服务端 tick（与 C2SUpdateWorkBox 同口径）。
        if (world.getBlock(this.x, this.y, this.z) != com.trhsy.sim.registry.SimBlocks.PATH_BOX) {
            player.addChatMessage("§c[模拟城市] §f该位置不是路径箱。");
            return;
        }
        TileEntity te0 = world.getBlockTileEntity(this.x, this.y, this.z);
        if (!(te0 instanceof TileEntityPath te)) {
            player.addChatMessage("§c[模拟城市] §f路径箱数据丢失，请重新放置。");
            return;
        }
        if (this.action == ADD) {
            String nm = this.name == null || this.name.trim().isEmpty()
                    ? ("路线点" + (te.getPoints().size() + 1)) : this.name.trim();
            int px = (int) Math.floor(player.posX);
            int py = (int) Math.floor(player.posY);
            int pz = (int) Math.floor(player.posZ);
            // 原版 GuiPathBox：快递点附近 5 格内必须至少有一个箱子（Markers6）
            if (WorkBoxHelper.findClosestInventories(world, px, py, pz, 5).isEmpty()) {
                player.addChatMessage("§c[模拟城市] §f错误：将至少一个箱子靠近标记。");
                return;
            }
            if (!te.addPoint(nm, px, py, pz)) {
                // 原版 Markers7/Markers8：地址必须唯一
                player.addChatMessage("§c[模拟城市] §f错误：地址必须是唯一的，'"
                        + px + "," + py + "," + pz + "' 已被使用。");
                return;
            }
            player.addChatMessage("§a[模拟城市] §f已登记路线点 §e" + nm
                    + " §7(" + px + "," + py + "," + pz + ")");
            SimMod.LOGGER.info("[Sim] 路径箱({},{},{}) 新增路线点 {}", this.x, this.y, this.z, nm);
        } else if (this.action == CLEAR) {
            te.clearPoints();
            player.addChatMessage("§a[模拟城市] §f已清空全部路线点");
        }
        S2COpenPathBoxGui.resend(player, this.x, this.y, this.z);
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.UPDATE_PATH_BOX;
    }
}
