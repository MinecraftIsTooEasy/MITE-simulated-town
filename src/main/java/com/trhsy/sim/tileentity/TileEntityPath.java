package com.trhsy.sim.tileentity;

import com.trhsy.sim.SimData;
import com.trhsy.sim.data.SimWorldData;
import com.trhsy.sim.npc.NpcData;
import net.minecraft.NBTTagCompound;
import net.minecraft.TileEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 路径箱（BlockPathBox）的 TileEntity：保存一组命名路线点（原版把快递路线点存进
 * {@code CourierPoints/<id>.sk2}，本移植改为随方块 NBT 持久化）。
 *
 * <p>T10 接入市民：由<b>玩家在界面里手动指派</b>一名市民，随后由 {@code NpcData.tickCourier}
 * 驱动完整的"路线点取货 → 运回路径箱 → 放进收件容器"巡逻循环
 * （忠实原版 {@code JobTaskCourier} 机制）。本 TE 负责：路线点存储、工人有效性校验。</p>
 *
 * <p>每条路线点格式 {@code 名称|x|y|z}，坐标为玩家登记时的当前位置。</p>
 */
public class TileEntityPath extends TileEntity {

    /** 工作箱类型常量（与 {@code NpcData.workBoxType} 对应）。 */
    public static final int TYPE = 2;
    /** 路线点上限：防止反复登记导致 NBT 无限膨胀、S2C 包超大。 */
    public static final int MAX_POINTS = 64;

    /** 路线点列表（"名称|x|y|z"）。 */
    private final List<String> points = new ArrayList<>();

    /** 当前被派遣的市民 id（null 表示暂无工人；由玩家在界面手动指派）。 */
    private UUID workerId = null;

    public List<String> getPoints() {
        return this.points;
    }

    /**
     * 在玩家当前位置登记一个命名路线点。
     *
     * @return 是否登记成功（已达 {@link #MAX_POINTS} 上限、或该坐标已登记时返回 false）
     */
    public boolean addPoint(String name, int x, int y, int z) {
        if (this.points.size() >= MAX_POINTS) {
            return false;
        }
        // 原版 GuiPathBox：地址必须唯一（Markers7/Markers8），同一坐标不允许重复登记
        for (String p : this.points) {
            double[] old = WorkBoxHelper.parsePoint(p);
            if (old != null && (int) old[0] == x && (int) old[1] == y && (int) old[2] == z) {
                return false;
            }
        }
        this.points.add(name + "|" + x + "|" + y + "|" + z);
        this.markDirty();
        return true;
    }

    /** 清空全部路线点。 */
    public void clearPoints() {
        this.points.clear();
        this.markDirty();
    }

    @Override
    public void updateEntity() {
        if (this.worldObj == null || this.worldObj.isRemote) {
            return;
        }
        if (!SimData.running) {
            return;
        }
        if (this.workerId == null) {
            return;
        }
        // 校验工人有效性（死亡/被其它箱占用/坐标不符则释放，等待玩家重新指派）。
        // 不要求实体此刻已加载——重载瞬间实体可能晚于 TileEntity 恢复。
        // 取送货驱动与工资/熟练度结算已移至 NpcData.tickCourier（快递员巡逻循环）。
        NpcData npc = SimWorldData.npcs().get(this.workerId);
        if (npc == null || npc.isDead() || !npc.isAssignedToWorkBox()
                || npc.getWorkBoxX() != this.xCoord
                || npc.getWorkBoxY() != this.yCoord || npc.getWorkBoxZ() != this.zCoord) {
            this.workerId = null;
        }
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

    /** 标记数据变更并触发区块写入（持久化）。 */
    private void markDirty() {
        if (this.worldObj != null) {
            this.onInventoryChanged();
        }
    }

    private void markChanged() {
        if (this.worldObj != null) {
            this.onInventoryChanged();
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        this.points.clear();
        // 手改档可能把 pointCount 写成极大值导致循环卡死，按上限截断。
        int n = Math.min(nbt.getInteger("pointCount"), MAX_POINTS);
        for (int i = 0; i < n; i++) {
            String p = nbt.getString("point" + i);
            if (p != null && !p.isEmpty()) {
                this.points.add(p);
            }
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
        nbt.setInteger("pointCount", this.points.size());
        for (int i = 0; i < this.points.size(); i++) {
            nbt.setString("point" + i, this.points.get(i));
        }
        if (this.workerId != null) {
            nbt.setString("workerId", this.workerId.toString());
        }
    }
}
