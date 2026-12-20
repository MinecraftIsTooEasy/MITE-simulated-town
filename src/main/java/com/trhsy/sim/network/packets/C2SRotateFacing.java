package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.FacingUtil;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.Block;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;
import net.minecraft.World;

/**
 * C2S：建筑管理界面的「转动朝向」按钮（对齐原版 {@code PacketrotateStairs} →
 * {@code Building.rotateStairs}）。
 *
 * <p>服务端收到后找到控制箱对应的建筑，遍历其包围盒内所有方块，对朝向型方块
 * （楼梯 / 火把 / 梯子 / 门 / 床 / 栅栏门 / 活塞 / 按钮 / 拉杆 / 活板门 / 告示牌）
 * 的 meta 就地旋转 90°。坐标与建筑归属由服务端权威校验，客户端只发控制箱坐标。</p>
 */
public class C2SRotateFacing implements Packet {

    private final int x;
    private final int y;
    private final int z;

    public C2SRotateFacing(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public C2SRotateFacing(PacketByteBuf buf) {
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
        if (b == null) {
            return;
        }
        // 距离校验（8 格内），防止远距离操作
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离控制箱太远了。");
            return;
        }

        // ⚠ 不能用 b.world()：它取的是 Minecraft.getMinecraft().theWorld（客户端世界），
        // 服务端专用环境会拿到 null。这里必须用玩家所在的世界（服务端权威）。
        World world = player.worldObj;
        if (world == null) {
            return;
        }

        int changed = 0;
        // 遍历建筑包围盒（空气方块 getBlockId=0 会被 Block 查表跳过）。
        // 包围盒可能略大于实际建筑，但只处理朝向型方块，多余空格无影响。
        for (int bx = b.minX; bx <= b.maxX; bx++) {
            for (int by = b.minY; by <= b.maxY; by++) {
                for (int bz = b.minZ; bz <= b.maxZ; bz++) {
                    int id = world.getBlockId(bx, by, bz);
                    if (id == 0) {
                        continue;
                    }
                    Block block = Block.blocksList[id];
                    if (block == null) {
                        continue;
                    }
                    int meta = world.getBlockMetadata(bx, by, bz);
                    int rotated = FacingUtil.rotateMetaInPlace(block, meta);
                    if (rotated != meta) {
                        world.setBlockMetadataWithNotify(bx, by, bz, rotated, 3);
                        changed++;
                    }
                }
            }
        }
        player.addChatMessage(String.format(
                "§a[模拟城市] §f已转动「§e%s§f」内 §e%d§f 个方块的朝向。", b.blueprintName, changed));
        SimMod.LOGGER.info("[Sim] {} 转动了 {} 的 {} 个方块朝向", player.getCommandSenderName(), b.blueprintName, changed);
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.ROTATE_FACING;
    }
}
