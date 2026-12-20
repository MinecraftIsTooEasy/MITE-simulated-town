package com.trhsy.sim.network.packets;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.registry.SimBlocks;
import com.trhsy.sim.tileentity.TileEntityFarm;
import com.trhsy.sim.tileentity.TileEntityMine;
import com.trhsy.sim.tileentity.TileEntityPath;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.Block;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;
import net.minecraft.ServerPlayer;
import net.minecraft.World;

import java.util.UUID;

/**
 * C2S：玩家在「工作箱」界面手动选择一名市民指派去干活（或解除派遣）。
 *
 * <p><b>设计纠正</b>：工作箱不再自动挑选市民（无论按技能还是就近），而是由<b>玩家在界面里手动点选</b>。
 * 服务端权威校验市民存活、无业、且未被其它工作箱占用后，把该市民派遣到本箱；解除则释放。</p>
 */
public class C2SAssignWorkBox implements Packet {

    private final int x;
    private final int y;
    private final int z;
    private final String npcUuid;   // 空串 = 解除当前派遣
    private final boolean assign;   // true=指派 / false=解除

    public C2SAssignWorkBox(int x, int y, int z, String npcUuid, boolean assign) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.npcUuid = npcUuid;
        this.assign = assign;
    }

    public C2SAssignWorkBox(PacketByteBuf buf) {
        this(buf.readInt(), buf.readInt(), buf.readInt(), buf.readString(), buf.readBoolean());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.x);
        buf.writeInt(this.y);
        buf.writeInt(this.z);
        buf.writeString(this.npcUuid == null ? "" : this.npcUuid);
        buf.writeBoolean(this.assign);
    }

    @Override
    public void apply(EntityPlayer player) {
        if (!player.onServer()) {
            return;
        }
        // 距离校验（8 格内），与其它 C2S 操作包一致，防止远程操作任意坐标的工作箱。
        double dx = player.posX - (this.x + 0.5);
        double dy = player.posY - (this.y + 0.5);
        double dz = player.posZ - (this.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离工作箱太远了。");
            return;
        }
        World world = player.worldObj;
        Block block = world.getBlock(this.x, this.y, this.z);

        // 按方块类型定位对应的 TileEntity 与工作箱类型
        int type;
        if (block == SimBlocks.FARMING_BOX) {
            type = TileEntityFarm.TYPE;
        } else if (block == SimBlocks.MINING_BOX) {
            type = TileEntityMine.TYPE;
        } else if (block == SimBlocks.PATH_BOX) {
            type = TileEntityPath.TYPE;
        } else {
            player.addChatMessage("§c[模拟城市] §f这里不是养殖箱/采矿箱/路径箱。");
            return;
        }
        net.minecraft.TileEntity te = world.getBlockTileEntity(this.x, this.y, this.z);
        if (te == null) {
            player.addChatMessage("§c[模拟城市] §f箱子数据丢失，请重新放置。");
            return;
        }

        // 养殖/采矿箱需先启用，否则拒绝（路径箱无启用开关，直接允许）
        if ((block == SimBlocks.FARMING_BOX && !((TileEntityFarm) te).active)
                || (block == SimBlocks.MINING_BOX && !((TileEntityMine) te).active)) {
            player.addChatMessage("§c[模拟城市] §f请先在界面里「启用」工作箱，再指派市民。");
            return;
        }

        if (!this.assign) {
            // 解除派遣
            if (te instanceof TileEntityFarm f) {
                f.releaseWorker();
            } else if (te instanceof TileEntityMine m) {
                m.releaseWorker();
            } else if (te instanceof TileEntityPath p) {
                p.releaseWorker();
            }
            player.addChatMessage("§a[模拟城市] §f已解除该工作箱的市民派遣。");
            SimMod.LOGGER.info("[Sim] 解除工作箱({},{},{}) 的市民", this.x, this.y, this.z);
            resend(player, block, this.x, this.y, this.z);
            return;
        }

        // 指派
        UUID uid = parseUuid(this.npcUuid);
        NpcData npc = uid == null ? null : SimWorldData.npcs().get(uid);
        if (npc == null) {
            player.addChatMessage("§c[模拟城市] §f该市民不存在或已离线。");
            return;
        }
        if (npc.isDead()) {
            player.addChatMessage("§c[模拟城市] §f该市民已死亡。");
            return;
        }
        if (npc.isEmployed()) {
            player.addChatMessage("§c[模拟城市] §f" + npc.getFullName() + " 已在其它建筑工作。");
            return;
        }
        if (npc.isAssignedToWorkBox()) {
            player.addChatMessage("§c[模拟城市] §f" + npc.getFullName() + " 已在其它工作箱工作。");
            return;
        }
        npc.assignWorkBox(this.x, this.y, this.z, type);
        if (te instanceof TileEntityFarm f) {
            f.setWorker(npc.getId());
        } else if (te instanceof TileEntityMine m) {
            m.setWorker(npc.getId());
        } else if (te instanceof TileEntityPath p) {
            p.setWorker(npc.getId());
        }
        te.onInventoryChanged();
        player.addChatMessage("§a[模拟城市] §f已指派 §e" + npc.getFullName()
                + " §f到工作箱工作（" + npc.getSkillLabel(type) + "熟练度 §e"
                + String.format("%.1f", npc.getSkillForWork(type)) + "§f）");
        SimMod.LOGGER.info("[Sim] 指派 {} 到工作箱({},{},{})", npc.getFullName(), this.x, this.y, this.z);
        resend(player, block, this.x, this.y, this.z);
    }

    private static void resend(EntityPlayer player, Block block, int x, int y, int z) {
        if (player instanceof ServerPlayer sp) {
            if (block == SimBlocks.FARMING_BOX || block == SimBlocks.MINING_BOX) {
                S2COpenWorkBoxGui.resend(sp, x, y, z);
            } else if (block == SimBlocks.PATH_BOX) {
                S2COpenPathBoxGui.resend(sp, x, y, z);
            }
        }
    }

    private static UUID parseUuid(String s) {
        if (s == null || s.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(s);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.ASSIGN_WORK_BOX;
    }
}
