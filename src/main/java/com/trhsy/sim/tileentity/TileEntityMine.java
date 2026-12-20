package com.trhsy.sim.tileentity;

import com.trhsy.sim.SimData;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.npc.NpcState;
import net.minecraft.Block;
import net.minecraft.BlockBreakInfo;
import net.minecraft.NBTTagCompound;
import net.minecraft.TileEntity;

import java.util.UUID;

/**
 * 采矿箱（BlockMiningBox）的 TileEntity。
 *
 * <p>配置：{@code active}（是否启用采矿）、{@code radius}（采矿工作半径）。</p>
 *
 * <p>T10 接入市民：由<b>玩家在界面里手动指派</b>一名市民来干活（候选列表按采矿熟练度排序）。
 * 被派遣市民到岗进入 {@link NpcState#WORKING_BOX} 后，
 * 本 TileEntity 周期性扫描半径内的<b>矿石</b>（煤/铁/金/钻石/青金石/绿宝石/红石），用 MITE 标准掉落入口
 * {@link Block#dropBlockAsEntityItem(BlockBreakInfo)} 真实挖取掉落物到世界，并挖空该格。
 * 每周期只挖 1 个，避免一次性掏空山体。</p>
 */
public class TileEntityMine extends TileEntity {

    /** 工作箱类型常量（与 {@code NpcData.workBoxType} 对应）。 */
    public static final int TYPE = 1;
    /** 每多少个 tick 结算一次产出（600 = 30 秒）。 */
    private static final int INTERVAL = 600;
    /** 每次产出发放的工资（金币）。 */
    private static final float WAGE = 6.0F;

    public boolean active = false;
    public int radius = 8;

    /** 当前被派遣的市民 id（null 表示暂无工人；由玩家在界面手动指派）。 */
    private UUID workerId = null;
    /** 产出冷却计数。 */
    private int produceCooldown = 0;

    @Override
    public void updateEntity() {
        if (this.worldObj == null || this.worldObj.isRemote) {
            return;
        }
        if (!SimData.running) {
            return;
        }
        if (!this.active) {
            this.releaseWorker();
            return;
        }
        if (this.workerId == null) {
            return;
        }
        // 校验工人是否仍然有效（死亡/被其它箱占用/坐标不符则释放，等待玩家重新指派）。
        // 不要求实体此刻已加载——重载瞬间实体可能晚于 TileEntity 恢复。
        NpcData npc = SimWorldData.npcs().get(this.workerId);
        if (npc == null || npc.isDead() || !npc.isAssignedToWorkBox()
                || npc.getWorkBoxX() != this.xCoord
                || npc.getWorkBoxY() != this.yCoord || npc.getWorkBoxZ() != this.zCoord) {
            this.workerId = null;
            return;
        }
        if (npc.getState() == NpcState.WORKING_BOX && WorkBoxHelper.isWorkerNear(npc, this.xCoord, this.yCoord, this.zCoord)) {
            this.produceCooldown++;
            if (this.produceCooldown >= INTERVAL) {
                this.produceCooldown = 0;
                this.produce(npc);
            }
        }
    }

    /** 扫描半径内矿石并挖取若干，随后增长熟练度并结算工资。 */
    private void produce(NpcData npc) {
        float skill = npc.getSkillForWork(TYPE);
        // 熟练度越高，单次周期挖矿个数越多（1 → 满熟练 5）
        int digCount = 1 + (int) (skill / 25.0F);
        int dug = 0;
        int r = this.radius;
        outer:
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    int x = this.xCoord + dx;
                    int y = this.yCoord + dy;
                    int z = this.zCoord + dz;
                    Block b = this.worldObj.getBlock(x, y, z);
                    if (isOre(b)) {
                        b.dropBlockAsEntityItem(new BlockBreakInfo(this.worldObj, x, y, z));
                        this.worldObj.setBlockToAir(x, y, z);
                        dug++;
                        if (dug >= digCount) {
                            break outer;
                        }
                    }
                }
            }
        }
        // 采矿增长采矿熟练度；工资随熟练度上浮（即使附近无矿，在岗也发基础工资）
        WorkBoxHelper.growSkill(npc, TYPE, WorkBoxHelper.SKILL_GAIN);
        WorkBoxHelper.payWage(npc, WAGE * WorkBoxHelper.wageMultiplier(skill));
    }

    /** 判断方块是否为可采矿石（煤/铁/金/钻石/青金石/绿宝石/红石）。 */
    private static boolean isOre(Block b) {
        return b == Block.oreCoal || b == Block.oreIron || b == Block.oreGold
                || b == Block.oreDiamond || b == Block.oreLapis || b == Block.oreEmerald
                || b == Block.oreRedstone;
    }

    public void releaseWorker() {
        if (this.workerId != null) {
            NpcData npc = SimWorldData.npcs().get(this.workerId);
            if (npc != null) {
                npc.clearWorkBox();
            }
            this.workerId = null;
            this.markChanged();
        }
    }

    /** 玩家在界面里把某市民指派到本箱时由 {@code C2SAssignWorkBox} 调用。 */
    public void setWorker(UUID id) {
        this.workerId = id;
        this.markChanged();
    }

    /** 当前被派遣市民的 id（供界面读取）。 */
    public UUID getWorkerId() {
        return this.workerId;
    }

    private void markChanged() {
        if (this.worldObj != null) {
            this.onInventoryChanged();
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        this.active = nbt.getBoolean("active");
        this.radius = nbt.getInteger("radius");
        if (this.radius <= 0) {
            this.radius = 8;
        }
        String wid = nbt.getString("workerId");
        if (wid != null && !wid.isEmpty()) {
            try {
                this.workerId = UUID.fromString(wid);
            } catch (Exception ignored) {
                this.workerId = null;
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setBoolean("active", this.active);
        nbt.setInteger("radius", this.radius);
        if (this.workerId != null) {
            nbt.setString("workerId", this.workerId.toString());
        }
    }
}
