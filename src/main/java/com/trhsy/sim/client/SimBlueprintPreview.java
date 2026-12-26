package com.trhsy.sim.client;

import com.trhsy.sim.building.Blueprint;
import com.trhsy.sim.building.BuildingPlacer;

/**
 * 建筑盒蓝图占地 3D 预览状态（客户端，对齐原版 {@code ModSimClientLoader} 的
 * {@code previewConstructor / savedBlueprint / previewPos1 / previewPos2}）。
 *
 * <h3>原版依据</h3>
 * <p>{@code gui/block/GuiBlockConstructorBlock.java:599-603}：在蓝图信息页点「预览」按钮后，
 * 记下建筑盒坐标、当前蓝图、占地两角 {@code getFirstPoint(pos, buildDirection)} /
 * {@code getSecondPoint(pos, buildDirection)}，关掉 GUI；接着
 * {@code loader/EventLoader.java:182-188} 在 {@code RenderWorldLastEvent} 里把两角取 min/max
 * 画红色半透明线框；再次右键同一个建筑盒时
 * （{@code GuiBlockConstructorBlock.java:76-87}）恢复之前选中的蓝图并清掉预览状态；
 * 挖掉建筑盒时（{@code block/BlockConstructorBox.java:96-97}）同样清掉。</p>
 *
 * <p>主树没有 Forge 的 {@code RenderWorldLastEvent}，改由 {@code EntityRendererMixin}
 * 在 {@code renderWorld} RETURN 处绘制；占地两角按主树 {@link BuildingPlacer} 的
 * {@code FORWARD/RIGHT} 换算，与实际落位公式严格同源。</p>
 */
public final class SimBlueprintPreview {

    private SimBlueprintPreview() {
    }

    /** 是否正在显示占地框。 */
    public static boolean active = false;

    /** 预览所属的建筑盒坐标。 */
    public static int boxX, boxY, boxZ;

    /** 占地包围盒两角（世界坐标）。 */
    public static double minX, minY, minZ, maxX, maxY, maxZ;

    /** 预览前选中的蓝图序号（{@link com.trhsy.sim.building.BlueprintRegistry#all()}）。 */
    public static int savedBlueprintIndex = -1;

    /** 预览前选中的建筑师 UUID（空串 = 不指派），恢复时用。 */
    public static String savedBuilderUuid = "";

    /** 预览前的页面（主树用 PAGE_REQUIRE）。 */
    public static int savedPage = -1;

    /** 是否属于给定建筑盒。 */
    public static boolean matches(int x, int y, int z) {
        return active && boxX == x && boxY == y && boxZ == z;
    }

    /**
     * 开始预览：按主树实际落位公式计算建筑占地两角。
     *
     * <p>原版 {@code getFirstPoint} = {@code pos.offset(facing)}；
     * {@code getSecondPoint} = {@code pos.offset(facing, width+1).up(height).offset(facing.rotateY(), length)}。
     * 主树 {@code bp.length} 沿前向 {@code FORWARD[dir]}、{@code bp.width} 沿右向 {@code RIGHT[dir]}
     * （见 {@code BuildingPlacer.build}），故两角为：
     * {@code (box + F, boxY)} 与 {@code (box + (bp.length+1)*F + bp.width*R, boxY + bp.height)}。</p>
     */
    public static void start(int x, int y, int z, int dir, Blueprint bp,
                             int blueprintIndex, String builderUuid, int returnPage) {
        if (bp == null) {
            return;
        }
        int[] f = BuildingPlacer.FORWARD[dir & 3];
        int[] r = BuildingPlacer.RIGHT[dir & 3];
        double p1x = x + f[0];
        double p1y = y;
        double p1z = z + f[1];
        double p2x = x + (bp.length + 1) * f[0] + bp.width * r[0];
        double p2y = y + bp.height;
        double p2z = z + (bp.length + 1) * f[1] + bp.width * r[1];

        boxX = x;
        boxY = y;
        boxZ = z;
        minX = Math.min(p1x, p2x);
        minY = Math.min(p1y, p2y);
        minZ = Math.min(p1z, p2z);
        maxX = Math.max(p1x, p2x);
        maxY = Math.max(p1y, p2y);
        maxZ = Math.max(p1z, p2z);
        savedBlueprintIndex = blueprintIndex;
        savedBuilderUuid = builderUuid == null ? "" : builderUuid;
        savedPage = returnPage;
        active = true;
    }

    /** 清掉预览状态（再次打开 GUI / 挖掉建筑盒 / 切世界时调用）。 */
    public static void clear() {
        active = false;
        savedBlueprintIndex = -1;
        savedBuilderUuid = "";
        savedPage = -1;
    }
}
