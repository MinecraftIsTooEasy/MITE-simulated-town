package com.trhsy.sim.entity;

import com.trhsy.sim.building.BuildJob;
import com.trhsy.sim.building.BuildJobManager;
import net.minecraft.Entity;
import net.minecraft.EnumParticle;
import net.minecraft.NBTTagCompound;
import net.minecraft.World;

/**
 * 悬浮构建箱（忠实移植原版 1.12.2 {@code entity/EntityConBox.java}）。
 *
 * <p>原版在建筑师施工 / 地形改造期间在建筑上方放置一个无碰撞、悬浮旋转的箱体，
 * 每 10 秒校验对应职业任务是否仍在进行；任务结束或建筑师离岗时生成 20 个烟雾粒子并自毁。
 * 主树以 {@link BuildJob} 的锚点为绑定键，标签显示当前蓝图与施工进度。</p>
 *
 * <p>不调用 {@code super.onUpdate()}，因此无重力、无碰撞、无移动，仅自增偏航角。</p>
 */
public class EntityConBox extends Entity {

    /** 需求文字的 DataWatcher 索引（20..30 为市民头顶占用，此处用 19）。 */
    private static final int DW_LABEL = 19;

    /** 旋转角（对应原版 {@code boxYaw}）。 */
    public float boxYaw = 0.0F;
    /** 绑定建筑任务的锚点坐标。 */
    public int anchorX, anchorY, anchorZ;

    public EntityConBox(World world) {
        super(world);
        this.ignoreFrustumCheck = true;
        this.width = 0.0F;
        this.height = 0.0F;
    }

    public EntityConBox(World world, int x, int y, int z, String label) {
        this(world);
        this.anchorX = x;
        this.anchorY = y;
        this.anchorZ = z;
        this.setPosition(x + 0.5D, y + 1.0D, z + 0.5D);
        this.dataWatcher.updateObject(DW_LABEL, label == null ? "" : label);
    }

    @Override
    protected void entityInit() {
        this.dataWatcher.addObject(DW_LABEL, "");
    }

    /** 客户端渲染用标签（DataWatcher 同步）。 */
    public String displayLabel() {
        try {
            String s = this.dataWatcher.getWatchableObjectString(DW_LABEL);
            return s == null ? "" : s;
        } catch (Throwable ignored) {
            return "";
        }
    }

    @Override
    public void onUpdate() {
        if (!this.worldObj.isRemote && this.ticksExisted % 200 == 0) {
            BuildJob job = BuildJobManager.activeJobAt(this.anchorX, this.anchorY, this.anchorZ);
            if (job == null || job.done || job.builder() == null) {
                spawnExplosionParticle();
                this.setDead();
                return;
            }
            com.trhsy.sim.building.Blueprint bp =
                    com.trhsy.sim.building.BlueprintRegistry.byName(job.blueprintName);
            int total = bp == null ? 0 : bp.cells.length;
            this.dataWatcher.updateObject(DW_LABEL, job.blueprintName + " " + job.placed + "/" + total);
        }
        this.boxYaw++;
        // 刻意不调 super.onUpdate()：无重力、无碰撞、不移动
    }

    /** 原版 EntityConBox.spawnExplosionParticle：20 个 SMOKE_NORMAL 粒子。 */
    private void spawnExplosionParticle() {
        try {
            java.util.Random rand = new java.util.Random();
            for (int i = 0; i < 20; i++) {
                double d0 = this.posX + (5.0F + rand.nextFloat() * 6.0F) / 16.0F;
                double d1 = this.posY + 0.8125F;
                double d2 = this.posZ + (5.0F + rand.nextFloat() * 6.0F) / 16.0F;
                this.worldObj.spawnParticle(EnumParticle.smoke, d0, d1, d2, 0.0D, 0.0D, 0.0D);
            }
        } catch (Throwable ignored) {
            // 粒子仅表现，绝不影响服务端逻辑
        }
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isInvisible() {
        return true;
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        this.anchorX = tag.getInteger("anchorX");
        this.anchorY = tag.getInteger("anchorY");
        this.anchorZ = tag.getInteger("anchorZ");
        this.dataWatcher.updateObject(DW_LABEL, tag.getString("label"));
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        tag.setInteger("anchorX", this.anchorX);
        tag.setInteger("anchorY", this.anchorY);
        tag.setInteger("anchorZ", this.anchorZ);
        tag.setString("label", this.displayLabel());
    }
}
