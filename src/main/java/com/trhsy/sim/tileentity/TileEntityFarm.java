package com.trhsy.sim.tileentity;

import com.trhsy.sim.SimData;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.npc.NpcState;
import net.minecraft.Block;
import net.minecraft.BlockBreakInfo;
import net.minecraft.BlockCrops;
import net.minecraft.NBTTagCompound;
import net.minecraft.TileEntity;

import java.util.UUID;

/**
 * 养殖箱（BlockFarmingBox）的 TileEntity。
 *
 * <p>配置：{@code active}（是否启用务农）、{@code radius}（务农工作半径）。</p>
 *
 * <p>T10 接入市民：由<b>玩家在界面里手动指派</b>一名市民来干活（候选列表按务农熟练度排序）。
 * 被派遣的市民走到箱子旁进入 {@link NpcState#WORKING_BOX} 状态后，本 TileEntity
 * 周期性扫描半径内的<b>成熟作物</b>（{@link BlockCrops}），用 MITE 标准的
 * {@link Block#dropBlockAsEntityItem(BlockBreakInfo)} 真实收获掉落物到世界，随后把作物重置为幼苗。</p>
 */
public class TileEntityFarm extends TileEntity {

    /** 工作箱类型常量（与 {@code NpcData.workBoxType} 对应）。 */
    public static final int TYPE = 0;
    /** 每多少个 tick 结算一次产出（20 tick/秒 → 1200 = 1 分钟）。 */
    private static final int INTERVAL = 1200;
    /** 每次产出最多收割的成熟作物株数（避免一次性清场）。 */
    private static final int MAX_HARVEST = 3;
    /** 每次产出发放的工资（金币）。 */
    private static final float WAGE = 5.0F;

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
        // 停用：释放工人（玩家关闭工作箱即解雇当前派遣）
        if (!this.active) {
            this.releaseWorker();
            return;
        }
        if (this.workerId == null) {
            return;
        }
        // 校验工人是否仍然有效（死亡/被其它箱占用/坐标不符则释放，等待玩家重新指派）。
        // 注意：不要求实体此刻已加载——重载瞬间实体可能晚于 TileEntity 恢复，稍后实体到位即可干活。
        NpcData npc = SimWorldData.npcs().get(this.workerId);
        if (npc == null || npc.isDead() || !npc.isAssignedToWorkBox()
                || npc.getWorkBoxX() != this.xCoord
                || npc.getWorkBoxY() != this.yCoord || npc.getWorkBoxZ() != this.zCoord) {
            this.workerId = null;
            return;
        }
        // 工人到岗且处于工作态：周期产出
        if (npc.getState() == NpcState.WORKING_BOX && WorkBoxHelper.isWorkerNear(npc, this.xCoord, this.yCoord, this.zCoord)) {
            this.produceCooldown++;
            if (this.produceCooldown >= INTERVAL) {
                this.produceCooldown = 0;
                this.produce(npc);
            }
        }
    }

    /** 扫描半径内成熟作物并收获，随后增长熟练度并结算工资。 */
    private void produce(NpcData npc) {
        float skill = npc.getSkillForWork(TYPE);
        // 熟练度越高，单次周期收割上限越高（3 → 满熟练 6）
        int cap = (int) Math.min(MAX_HARVEST * 2,
                Math.round(MAX_HARVEST * WorkBoxHelper.outputMultiplier(skill)));
        int harvested = 0;
        int r = this.radius;
        for (int dy = -1; dy <= 1 && harvested < cap; dy++) {
            for (int dx = -r; dx <= r && harvested < cap; dx++) {
                for (int dz = -r; dz <= r && harvested < cap; dz++) {
                    int x = this.xCoord + dx;
                    int y = this.yCoord + dy;
                    int z = this.zCoord + dz;
                    Block b = this.worldObj.getBlock(x, y, z);
                    if (b instanceof BlockCrops) {
                        BlockCrops bc = (BlockCrops) b;
                        int meta = this.worldObj.getBlockMetadata(x, y, z);
                        if (bc.isMature(meta)) {
                            // 真实收获：掉落作物+种子到世界，随后重置为幼苗
                            bc.dropBlockAsEntityItem(new BlockBreakInfo(this.worldObj, x, y, z));
                            this.worldObj.setBlock(x, y, z, bc.blockID, 0, 3);
                            harvested++;
                        }
                    }
                }
            }
        }
        // 干农活增长务农熟练度；工资随熟练度上浮
        WorkBoxHelper.growSkill(npc, TYPE, WorkBoxHelper.SKILL_GAIN);
        WorkBoxHelper.payWage(npc, WAGE * WorkBoxHelper.wageMultiplier(skill));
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

    /** 触发持久化（MITE 1.6.4 用 onInventoryChanged 标记区块脏）。 */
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
