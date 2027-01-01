package com.trhsy.sim.block;

import net.minecraft.Block;
import net.minecraft.BlockWorkbench;
import net.minecraft.IIcon;
import net.minecraft.Material;
import net.minecraft.mt;

/**
 * 锡工作台（2026-10-05 新增；2026-10-31 移植到 FML 1.4.2 重写）。
 *
 * <h3>为什么是独立方块而不是给原版 {@code BlockWorkbench} 加档</h3>
 * MITE 的工作台是<b>一个</b>方块靠 metadata 分 15 档（{@code BlockWorkbench}）：
 * <pre>
 *   tool_materials = {燧石, 铜, 银, 金, 铁, 远古金属, 秘银, 精金, 黑曜石}
 *   metadata 0-3   → 燧石 ×4 种原木
 *   metadata 4-10  → 铜/银/金/铁/远古金属/秘银/精金
 *   metadata 11-14 → 黑曜石 ×4 种原木
 * </pre>
 * {@code tool_materials} 是 static final 数组、无法插入新金属，故做<b>独立方块</b>。
 *
 * <h3>FML 1.4.2 平台差异（2026-10-31 javap 实证后重写）</h3>
 * 原主项目继承 RIC 的 {@code WorkbenchBlock}（RIC 已 Mixin 接管 MITE 侧判定）；FML 1.4.2
 * 无 RIC，只能继承原生 {@code BlockWorkbench}，而它的三个关键行为对锡都不适用：
 * <ul>
 *   <li>{@code a(int,int)} 对 metadata 0 走<b>燧石分支</b>（原木/燧石顶纹理）→ 必须完全覆写、
 *       不调 super；</li>
 *   <li>顶面图标字段 {@code a} 是 private → 自己注册 {@code crafting_table_top}；</li>
 *   <li>{@code a(mt)} 按 {@code tool_materials} 拼 15 档路径 → 完全覆写，只注册 tin 的
 *       front/side/top 三个图标。</li>
 * </ul>
 *
 * <h3>⚠ 已知运行时风险（待实机验证）</h3>
 * 原生 {@code onBlockActivated} 打开的合成 GUI，其门槛判定按 metadata →
 * {@code tool_materials[0]}（燧石档）。<b>锡的 4.5 durability 门槛在 FML 1.4.2
 * 暂不生效</b>（等价于"独立外观的燧石档工作台"）。配方侧门槛由
 * {@code SimWorkbenchGate.apply()}（postInit 改写配方门槛为 TIN）承担；
 * GUI 侧判定如需对齐，后续补 {@code awy}/{@code GuiCrafting} Mixin。
 *
 * <h3>贴图</h3>
 * {@code assets/minecraft/textures/blocks/crafting_table/tin/{front,side}.png} +
 * 原版 {@code crafting_table_top}。1.6.4 的 registerIcon 名默认落 minecraft 域，
 * 故贴图放 minecraft 域（与主项目一致）。
 */
public class BlockTinWorkbench extends BlockWorkbench {

    /**
     * 「本方块是锡工作台」的 metadata 哨兵值。
     *
     * <p>由 {@code ContainerWorkbenchMixin.getBlockMetadata} 注入：当工作台容器坐标处是
     * 锡工作台（独立方块 ID，metadata 恒 0）时，{@code getBlockMetadata()} 返回本哨兵；
     * 再由 {@code BlockWorkbenchMixin.getToolMaterial} 把哨兵映射为 {@code SimMaterials.TIN}。
     * 这样 R196 的三处消费点（GuiContainer 门槛预览 / GuiCrafting 标题 / EntityPlayerSP
     * 合成速度）无需各自注入即可正确感知锡档。</p>
     *
     * <p>取 998：远超原版 metadata 0-14，且不与任何真实档位冲突。</p>
     */
    public static final int TIN_METADATA_SENTINEL = 998;

    private IIcon top_icon;
    private IIcon front_icon;
    private IIcon side_icon;

    /**
     * @param id    方块 id
     * @param tin   锡材质（{@code com.trhsy.sim.material.SimMaterials.TIN}，durability 4.5）
     */
    public BlockTinWorkbench(int id, Material tin) {
        super(id);
        this.setUnlocalizedName("tinWorkbench");
        this.setCreativeTab(com.trhsy.sim.creativetab.SimCreativeTabs.TAB_BLOCK);
    }

    /**
     * 完全覆写原版 15 档注册（不调 super——原版档位图标对本方块无意义）。
     */
    @Override
    public void a(mt register) {
        this.top_icon = register.a("crafting_table_top");
        this.front_icon = register.a("crafting_table/tin/front");
        this.side_icon = register.a("crafting_table/tin/side");
    }

    /**
     * 完全覆写原版分档取图（不调 super——metadata 0 会落进原版燧石分支拿原木纹理）。
     *
     * <p>布局与原版金属档一致：底面木板、顶面通用工作台顶、side 2/3 正面、其余侧面。
     */
    @Override
    public IIcon a(int side, int metadata) {
        if (side == 0) {
            // 木板底面（Block.planks = BlockWood 静态实例，m(int) = getBlockTextureFromSide）
            return Block.planks.m(side);
        }
        if (side == 1) {
            return this.top_icon;
        }
        if (side == 2 || side == 3) {
            return this.front_icon;
        }
        return this.side_icon;
    }

    /**
     * 锡工作台是<b>单形态</b>方块：必须覆写多形态枚举逻辑，否则继承 {@link BlockWorkbench}
     * 的 15 档展开——{@code ItemBlock.getSubItems} 按 {@code getNumSubBlocks()} 遍历并对每个
     * metadata 调 {@code isValidMetadata(m)}，原版 15 档全返回 true → 创造栏出现 15 个同名
     * {@code tile.tinWorkbench.name} 条目（实测截图 14+ 个）。只认 metadata 0 这一个形态，
     * 把枚举收敛回单条目。
     */
    @Override
    public boolean isValidMetadata(int metadata) {
        return metadata == 0;
    }

    /** 单形态：任意 metadata 都归一到 0。 */
    @Override
    public int getBlockSubtypeUnchecked(int metadata) {
        return 0;
    }

    // ⚠ 刻意<b>不</b>声明原版档位相关的其它覆写。
    //
    // 2026-10-05 踩坑记录（主项目）：空的 registerIcons 覆写会把基类注册逻辑整个屏蔽，
    // 图标全 null → 工作台被画成木箱样子。覆写即完全替换，父类方法不会自动执行。
}
