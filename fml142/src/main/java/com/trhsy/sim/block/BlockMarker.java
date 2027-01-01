package com.trhsy.sim.block;

import net.minecraft.Block;
import com.trhsy.sim.client.gui.GuiBlockMarker;
import com.trhsy.sim.creativetab.SimCreativeTabs;
import net.minecraft.BlockConstants;
import net.minecraft.EnumFace;
import net.minecraft.EntityPlayer;
import net.minecraft.IBlockAccess;
import net.minecraft.Material;
import net.minecraft.Minecraft;
import net.minecraft.World;

/**
 * 模拟城市的"标记棒"方块（原版 simulated-1.12.2 的 {@code BlockMarker}）。
 *
 * <p>右键打开<b>标记 / 复制建筑</b>管理 GUI（T8 方块界面批次收尾）：登记 3 个标记点后
 * 把框定的长方体扫描成蓝图文件，供建筑箱蓝图列表读取并建造。
 * 详见 {@link GuiBlockMarker} 与其依赖的 {@code MarkerManager} 注释（关于 MITE 1.6.4
 * 无 {@code onBlockPlacedBy} 故改用 GUI 登记标记点的平台适配说明）。</p>
 *
 * <h3>形状：细柱，不是整方块（2026-10-05 修正）</h3>
 * 原版 1.12.2 的 {@code BlockMarker} 明确写了：
 * <pre>
 *   protected static final AxisAlignedBB MARKER_AABB = new AxisAlignedBB(0.4F, 0.0F, 0.4F, 0.6F, 1.0F, 0.6F);
 *   isOpaqueCube() → false      isFullCube() → false
 * </pre>
 * 即 XZ 0.4~0.6（5/16~10/16，与模型 {@code template_marker.json} 的 from[5,0,5] to[10,16,10]
 * 完全一致）、Y 0~1 的<b>贯穿全高的细方柱</b>，视觉上是一根插在地里的木棒。
 * 本移植早期直接继承 {@link BlockBase}（=整方块），导致放下去是一块 1×1×1 的实心方块，
 * 既不碰撞正确也丑——与原版不符，此处按原版改正。
 *
 * <h3>MITE 1.6.4 侧怎么表达"非整方块"</h3>
 * MITE 没有 1.12.2 的 {@code isOpaqueCube/isFullCube}，它用两个可覆写的钩子在
 * <b>构造期</b>（{@code Block} 构造器遍历 metadata 0~15 时）算出两个布尔量：
 * <ul>
 *   <li>{@link #isStandardFormCube(boolean[], int)} → 决定渲染时走
 *       {@code setRenderBoundsForStandardFormBlock}（整方块 0~1）还是
 *       {@code setRenderBoundsForNonStandardFormBlock}（读本类覆写的边界）。</li>
 *   <li>{@link #isSolid(boolean[], int)} → 决定是否阻挡相邻面剔除、光照与流体。</li>
 * </ul>
 * 原版 {@code isOpaqueCube=false} + {@code isFullCube=false} 在 MITE 里对应
 * <b>两者都返 false</b>。因此本类覆写这两个钩子返 false，并在
 * {@link #setBlockBoundsBasedOnStateAndNeighbors} 里给出原版的细柱边界。
 *
 * <p>注意：这两个钩子在<b>父类构造器里</b>就被调用，此时子类字段还没初始化，
 * 所以只能返回常量 false，不能读实例字段。
 * 同理 {@code setBlockBoundsForCurrentThread} 是 {@code protected final}，只能在
 * 自己的覆写里调用（MITE 没有 Forge 的 {@code setRenderBounds} 公开 setter）。</p>
 */
public class BlockMarker extends BlockBase {

    /** 原版 {@code MARKER_AABB}：XZ 0.4~0.6，Y 0~1（贯穿全高的细柱）。 */
    private static final double MIN = 0.4D;
    private static final double MAX = 0.6D;

    public BlockMarker(int id) {
        // 细柱不隐藏相邻面：否则贴着它的方块会被剔掉面，出现视觉空洞。
        super(id, Material.wood, "markerBar", "block_marker", 2.0F, com.trhsy.sim.creativetab.SimCreativeTabs.TAB_BLOCK,
                new BlockConstants().setNeverHidesAdjacentFaces());
        this.setStepSound(Block.soundWoodFootstep);
    }

    /**
     * 构造期钩子：标记棒不是标准立方体，必须返回 false 才会走
     * {@code setRenderBoundsForNonStandardFormBlock} 去读本类的细柱边界。
     *
     * <p>此处<b>不能</b>读实例字段——父类 {@code Block} 构造器已调用本方法，
     * 子类字段尚未初始化。</p>
     */
    @Override
    public boolean isStandardFormCube(boolean[] is_standard_form_cube, int metadata) {
        return false;
    }

    /**
     * 构造期钩子：标记棒是细柱，不应被当作实心方块参与相邻面剔除 / 光照 / 流体判定
     * （对应原版 {@code isFullCube() → false} 与 {@code isOpaqueCube() → false}）。
     */
    @Override
    public boolean isSolid(boolean[] is_solid, int metadata) {
        return false;
    }

    /**
     * 细柱碰撞/选中/渲染边界：XZ 0.4~0.6、Y 0~1（1.12.2 的 {@code MARKER_AABB}）。
     */
    @Override
    public void setBlockBoundsBasedOnStateAndNeighbors(IBlockAccess access, int x, int y, int z) {
        this.setBlockBoundsForCurrentThread(MIN, 0.0D, MIN, MAX, 1.0D, MAX);
    }

    /** 物品栏 / 掉落物渲染时也用同一细柱边界，避免物品显示成一整块。 */
    @Override
    public void setBlockBoundsForItemRender(int item_damage) {
        this.setBlockBoundsForCurrentThread(MIN, 0.0D, MIN, MAX, 1.0D, MAX);
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z,
                                   EntityPlayer player, EnumFace face,
                                   float offsetX, float offsetY, float offsetZ) {
        // 仅客户端开界面；服务端不需要做任何事（标记点 / 复制都在客户端驱动）
        if (world.isRemote) {
            Minecraft.w().a(new GuiBlockMarker(x, y, z, player));
        }
        return true;
    }
}
