package com.trhsy.sim.block;

import moddedmite.rustedironcore.api.block.WorkbenchBlock;
import net.minecraft.Block;
import net.minecraft.Icon;
import net.minecraft.IconRegister;
import net.minecraft.Material;

/**
 * 锡工作台（2026-10-05 新增）。
 *
 * <h3>为什么用 RIC 的 {@link WorkbenchBlock} 而不是自己写</h3>
 * MITE 的工作台是<b>一个</b>方块 {@code Block.workbench} 靠 metadata 分 15 档
 * （源码 {@code BlockWorkbench}）：
 * <pre>
 *   tool_materials = {燧石, 铜, 银, 金, 铁, 远古金属, 秘银, 精金, 黑曜石}
 *   metadata 0-3   → 燧石 ×4 种原木
 *   metadata 4-10  → 铜/银/金/铁/远古金属/秘银/精金
 *   metadata 11-14 → 黑曜石 ×4 种原木
 * </pre>
 * 这些档位里<b>没有插入新金属的位置</b>，而 {@code tool_materials} 是
 * {@code static final} 数组、{@code getToolMaterial} 是 {@code static} 方法——
 * 本模组无法直接改写（要改必须 Mixin 注入，代价大且脆弱）。
 *
 * <p>RIC 提供的 {@code WorkbenchBlock extends BlockWorkbench} 正是为此设计：它是一个
 * <b>独立方块、单档</b>（{@code isValidMetadata} 只接受 0），自带
 * {@code material} / {@code speedModifier} / {@code checkAgainst} 三个字段，
 * 并已接管 MITE 侧的全部判定逻辑（源码实证它被
 * {@code GuiContainer} / {@code GuiCrafting} / {@code SlotCrafting} /
 * {@code ClientPlayer} 混入了读取）。参照实现：FutureMITE 的 {@code FMWorkBenchBlock}。</p>
 *
 * <h3>锡工作台的等级：4.5 耐久，落在铜银金(4.0)之上、铁(8.0)之下</h3>
 * MITE 的工作台等级门槛<b>直接比较材质 durability</b>（源码 {@code GuiContainer} 合成预览）：
 * <pre>
 *   if (材料.durability &gt; 工作台材质.durability) → needsBetterTools，禁止合成
 * </pre>
 * 对照原版枚举 durability（{@code javap -c EnumEquipmentMaterial} 常量池实证）：
 * 锈铁/铜/银/金 = <b>4.0</b>、<b>铁 = 8.0</b>、<b>远古金属 = 16.0</b>、秘银 = 64、精金 = 256
 * —— 铁与铜银金<b>不是同一档</b>（2026-11-07 修正旧注释"全是 4.0"的错记）。
 * 本模组锡 = 4.5 ⇒ 锡工作台<b>能做</b>材质耐久 ≤ 4.5 的配方（铜/银/金/锡装备），
 * <b>不能做</b>铁与远古金属及以上。
 *
 * <h3>贴图</h3>
 * {@code WorkbenchBlock.registerIcons} 自动按 {@code material.name} 拼路径，
 * 锡即 {@code crafting_table/tin/front} 与 {@code crafting_table/tin/side}，
 * 顶面复用 MITE 的 {@code crafting_table_top}。资源见
 * {@code assets/sim/textures/blocks/crafting_table/tin/}。
 */
public class BlockTinWorkbench extends WorkbenchBlock {

    /**
     * @param id    方块 id，来自 {@code IdUtil.getNextBlockID()}
     * @param tin   锡材质（{@code com.trhsy.sim.material.SimMaterials.TIN}，durability 4.5）
     */
    public BlockTinWorkbench(int id, Material tin) {
        // speedModifier：MITE 侧是"合成速度修正"，原版工作台传 0.2F（见 FutureMITE 范例）。
        // checkAgainst：决定"拿这张工作台时判定能否合成某配方"的材质，
        //               传锡 ⇒ 门槛 = 锡的 durability 4.5。
        super(id, tin, 0.2F, tin);
        this.setUnlocalizedName("tinWorkbench");
        this.setCreativeTab(com.trhsy.sim.creativetab.SimCreativeTabs.TAB);
    }

    /**
     * 底面用木板纹理（与 MITE 原版工作台一致）。
     *
     * <p>侧/顶走 RIC 基类：它按 {@code material.name} 注册
     * {@code crafting_table/tin/front}、{@code crafting_table/tin/side}
     * 与 MITE 的 {@code crafting_table_top}。</p>
     */
    @Override
    public Icon getIcon(int side, int metadata) {
        if (side == 0) {
            return Block.planks.getBlockTextureFromSide(side);
        }
        return super.getIcon(side, metadata);
    }

    // ⚠ 刻意<b>不</b>覆写 registerIcons。
    //
    // 2026-10-05 踩坑记录：先前这里写了一个空覆写（注释说"父类已注册，不用再管"），
    // 结果把 RIC 基类的注册逻辑<b>整个屏蔽</b>了 —— Java 覆写即完全替换，
    // 父类方法不会自动执行。于是 my_front_icon / my_side_icon 全为 null，
    // getIcon 回退到默认纹理，锡工作台被画成木箱样子（截图实证）。
    //
    // 正确做法：想让父类照常注册就<b>根本不要声明这个方法</b>。
}
