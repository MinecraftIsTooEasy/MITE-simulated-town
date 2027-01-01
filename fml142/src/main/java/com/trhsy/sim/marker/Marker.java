package com.trhsy.sim.marker;

/**
 * 玩家在「标记 / 复制建筑」界面登记的一个坐标点（客户端状态）。
 *
 * <p>对应原版 simulated-1.12.2 的 {@code npcCode.block.Marker}（原版用 {@code V3} 存坐标）；
 * 本移植只保留坐标与维度，不保留 placer 引用（标记点仅用于框定复制长方体）。</p>
 */
public final class Marker {

    public final int x;
    public final int y;
    public final int z;
    public final int dimension;

    public Marker(int x, int y, int z, int dimension) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.dimension = dimension;
    }

    @Override
    public String toString() {
        return String.format("(%d, %d, %d)", x, y, z);
    }
}
