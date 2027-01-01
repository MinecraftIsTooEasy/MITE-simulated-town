package com.trhsy.sim.marker;
import net.minecraft.Block;

/**
 * 客户端单例：保存玩家在「标记 / 复制建筑」界面登记的至多 3 个标记点
 * （原版语义：角 / 长边端点 / 宽边端点）。
 *
 * <p><b>为什么用 GUI 登记而非物理方块追踪</b>：MITE 1.6.4 的 {@code Block.onBlockAdded}
 * 在<b>区块重载时也会触发</b>（不是只在玩家放置时），若用它累加标记点会重复计数；
 * 而 1.8+ 的 {@code onBlockPlacedBy(placer)} 在本版本不存在。故按"平台适配优先"原则，
 * 改为在 GUI 内登记玩家当前坐标，复用本 mod 已验证的「登记当前位置」模式（同 {@code GuiPathBox}），
 * 既避免世界扫描的顺序歧义，也消除回归风险。</p>
 */
public final class MarkerManager {

    public static final int MAX = 3;

    private static final MarkerManager INSTANCE = new MarkerManager();

    private final Marker[] points = new Marker[MAX];

    private MarkerManager() {
    }

    public static MarkerManager get() {
        return INSTANCE;
    }

    /** 设置第 i 个标记点（0..2）为给定坐标。 */
    public void set(int i, int x, int y, int z, int dimension) {
        if (i >= 0 && i < MAX) {
            points[i] = new Marker(x, y, z, dimension);
        }
    }

    /** 取第 i 个标记点（未设置返回 null）。 */
    public Marker get(int i) {
        return (i >= 0 && i < MAX) ? points[i] : null;
    }

    /** 清空全部标记点。 */
    public void clear() {
        for (int i = 0; i < MAX; i++) {
            points[i] = null;
        }
    }

    /** 已设置的标记点数量。 */
    public int size() {
        int c = 0;
        for (Marker m : points) {
            if (m != null) {
                c++;
            }
        }
        return c;
    }

    /** 3 个标记点是否均已设置。 */
    public boolean allSet() {
        for (Marker m : points) {
            if (m == null) {
                return false;
            }
        }
        return true;
    }
}
