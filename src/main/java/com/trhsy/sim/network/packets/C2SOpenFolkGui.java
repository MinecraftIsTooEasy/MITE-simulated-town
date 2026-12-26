package com.trhsy.sim.network.packets;

import com.trhsy.sim.entity.EntityNpc;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.Entity;
import net.minecraft.EntityPlayer;
import net.minecraft.ResourceLocation;
import net.minecraft.ServerPlayer;
import net.minecraft.World;

/**
 * C2S：右键市民请求打开其信息界面（对齐原版 {@code EntityNpc} 右键 →
 * {@code PacketOpenFolkGui} 的触发链）。
 *
 * <p>客户端只发市民实体的 {@code entityId}（MC 实体 id 经生成包在双端一致；
 * 市民 UUID 未走 DataWatcher 同步，客户端拿不到）。服务端用
 * {@link World#getEntityByID(int)} 找回实体，取权威 {@link com.trhsy.sim.npc.NpcData}
 * 组装 {@link S2COpenFolkGui} 推回客户端。坐标与距离由服务端权威校验。</p>
 */
public class C2SOpenFolkGui implements Packet {

    private int entityId;

    public C2SOpenFolkGui(int entityId) {
        this.entityId = entityId;
    }

    public C2SOpenFolkGui(PacketByteBuf buf) {
        this(buf.readInt());
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeInt(this.entityId);
    }

    @Override
    public void apply(EntityPlayer player) {
        if (!player.onServer() || !(player instanceof ServerPlayer sp)) {
            return;
        }
        World world = player.worldObj;
        if (world == null) {
            return;
        }
        Entity e = world.getEntityByID(this.entityId);
        if (!(e instanceof EntityNpc npc)) {
            return;
        }
        com.trhsy.sim.npc.NpcData data = npc.getData();
        if (data == null) {
            return;
        }
        // 8 格距离校验（对齐其它 C2S 包）：防止远距离查看
        double dx = player.posX - npc.posX;
        double dy = player.posY - npc.posY;
        double dz = player.posZ - npc.posZ;
        if (dx * dx + dy * dy + dz * dz > 64.0) {
            player.addChatMessage("§c[模拟城市] §f离市民太远了。");
            return;
        }
        // 原版 EntityNpc:rightClickMouse:311-335：右键问候按未成年/男/女播放三种音效，受 folkTalking 门控
        if (com.trhsy.sim.config.SimConfig.folkTalking()) {
            String greet = data.getAge() < data.getMaturityAge()
                    ? com.trhsy.sim.audio.SimSounds.HELLOC
                    : (data.getGender() == 0 ? com.trhsy.sim.audio.SimSounds.HELLOM
                            : com.trhsy.sim.audio.SimSounds.HELLOF);
            com.trhsy.sim.audio.SimSounds.play(world, player.posX, player.posY, player.posZ, greet, 1.0F, 1.0F);
        }
        // 原版 EntityNpc:rightClickMouse:291-303 分派顺序：
        // Vocation11=建筑商 → GuiMerchant；Vocation31=行长 → 银行 ATM；
        // Vocation9=杂货商 → GuiMerchants；Vocation32=插花师 → GuiFlower；
        // 其余职业/无业 → 市民信息界面。主树职业名由蓝图 JOB= 给出（建筑商.txt 的 JOB=建筑商）。
        com.trhsy.sim.building.SimBuilding work = data.getWorkBuildingId() == null ? null
                : com.trhsy.sim.building.BuildingManager.getById(data.getWorkBuildingId());
        if (work != null && "建筑商".equals(work.workType)) {
            // 原版 isAtLocation(workPlace, 5)：建筑商须在岗位附近才开交易界面
            double bx = work.controlX + 0.5, bz = work.controlZ + 0.5;
            if (Math.abs(npc.posX - bx) < 5.0 && Math.abs(npc.posZ - bz) < 5.0) {
                SimNetwork.sendToClient(sp, new S2COpenMerchantGui(
                        work.controlX, work.controlY, work.controlZ,
                        com.trhsy.sim.npc.SimMerchant.buyPrices(),
                        com.trhsy.sim.npc.SimMerchant.packSizes()));
                return;
            }
        }
        if (work != null && "行长".equals(work.workType)) {
            // 原版 isAtLocation(workPlace, 5)：行长须在岗位附近才能办 ATM 业务
            double bx = work.controlX + 0.5, bz = work.controlZ + 0.5;
            if (Math.abs(npc.posX - bx) < 5.0 && Math.abs(npc.posZ - bz) < 5.0) {
                // 原版 GuiBankATM.initGui 的"抢银行"门控：银行 10 格内须同时有铁块/金块/钻石块，
                // 否则关界面并提示。银行蓝图自带 G=iron_block/M=gold_block/W=diamond_block。
                if (!hasBlockNear(world, work.controlX, work.controlY, work.controlZ,
                        net.minecraft.Block.blockIron)
                        || !hasBlockNear(world, work.controlX, work.controlY, work.controlZ,
                        net.minecraft.Block.blockGold)
                        || !hasBlockNear(world, work.controlX, work.controlY, work.controlZ,
                        net.minecraft.Block.blockDiamond)) {
                    player.addChatMessage("§c看来你抢了银行！放回这些东西，我们放你走，让你用这个自动取款机。 下次我们就不会这么客气了！");
                    return;
                }
                com.trhsy.sim.bank.SimBank.refresh();
                SimNetwork.sendToClient(sp, new S2COpenBankAtmGui(
                        work.controlX, work.controlY, work.controlZ,
                        npc.dimension, com.trhsy.sim.bank.SimBank.current()));
                return;
            }
        }
        // 原版 EntityNpc:rightClickMouse 剩余分派：Vocation9=杂货商 → GuiMerchants；
        // Vocation32=插花师 → GuiFlower。两者同样要求在岗位附近。
        if (work != null && ("插花师".equals(work.workType) || "杂货商".equals(work.workType))) {
            double bx = work.controlX + 0.5, bz = work.controlZ + 0.5;
            if (Math.abs(npc.posX - bx) < 5.0 && Math.abs(npc.posZ - bz) < 5.0) {
                int stall = "插花师".equals(work.workType)
                        ? com.trhsy.sim.npc.SimCommodityStall.FLOWER
                        : com.trhsy.sim.npc.SimCommodityStall.MERCHANT;
                SimNetwork.sendToClient(sp, new S2COpenStallGui(
                        stall, work.controlX, work.controlY, work.controlZ,
                        com.trhsy.sim.npc.SimCommodityStall.current(stall), 0));
                return;
            }
        }
        S2COpenFolkGui p = S2COpenFolkGui.create(data);
        if (p != null) {
            SimNetwork.sendToClient(sp, p);
        }
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.OPEN_FOLK_GUI;
    }

    /** 原版 GuiBankATM.findClosestBlocks 的等价判定：半径 10 内是否存在指定方块。 */
    private static boolean hasBlockNear(World world, int x, int y, int z, net.minecraft.Block block) {
        if (world == null || block == null) {
            return false;
        }
        for (int dx = -10; dx <= 10; dx++) {
            for (int dy = -10; dy <= 10; dy++) {
                for (int dz = -10; dz <= 10; dz++) {
                    if (world.getBlockId(x + dx, y + dy, z + dz) == block.blockID) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
