package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.building.BuildingManager;
import com.trhsy.sim.building.SimBuilding;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;
import net.minecraft.World;

/**
 * C2S：建筑管理界面的「拆除建筑」按钮（对齐原版 {@code PacketDemolishBuilding} →
 * {@code Building.demolish(world, true)}）。
 *
 * <p>服务端权威校验距离（8 格内）后，按原版顺序执行：
 * ① 清结构方块（{@link SimBuilding#demolishStructure}）；
 * ② 驱逐居民、解雇工人、注销建筑（{@link BuildingManager#removeByControl}）。</p>
 */
public class C2SDemolishBuilding implements Packet {

    private final int x;
    private final int y;
    private final int z;

    public C2SDemolishBuilding(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public C2SDemolishBuilding(PacketByteBuf buf) {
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
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离控制箱太远了。");
            return;
        }
        // ⚠ 必须用 player.worldObj（服务端权威），不能用 SimBuilding.world()（专用服为 null）
        World world = player.worldObj;
        if (world == null) {
            return;
        }
        int cleared = b.demolishStructure(world);
        BuildingManager.removeByControl(this.x, this.y, this.z);
        com.trhsy.sim.data.SimWorldData.markDirty();
        player.addChatMessage(String.format(
                "§a[模拟城市] §f已拆除「§e%s§f」，清除 §e%d§f 个方块。", b.blueprintName, cleared));
        SimMod.LOGGER.info("[Sim] {} 拆除建筑「{}」（{} 方块）",
                player.getCommandSenderName(), b.blueprintName, cleared);
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.DEMOLISH_BUILDING;
    }
}
