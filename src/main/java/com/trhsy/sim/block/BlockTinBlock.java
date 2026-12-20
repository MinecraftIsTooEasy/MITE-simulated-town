package com.trhsy.sim.block;

import net.minecraft.Block;
import com.trhsy.sim.material.SimMaterials;
import net.minecraft.BlockOreStorage;

/**
 * 锡块（金属块）。
 *
 * <p>对应原版 {@code com.trhsy.sim.block.BlockTin}。
 *
 * <p>基类用 MITE 的 {@link BlockOreStorage}（与 MITE 自带 {@code blockCopper}/{@code blockIron}
 * <b>完全同一个基类</b>），它已经处理好了金属块的全部共性：
 * <pre>
 *   super(id, material, new BlockConstants())
 *   modifyMinHarvestLevel(1)                        // ⚠ 挖掘等级 = 材质等级 + 1
 *   setCreativeTab(CreativeTabs.tabBlock)
 *   setMaxStackSize(4)                              // 金属块堆叠上限
 *   setHardnessRelativeToWood(BlockHardness.log)    // 硬度 = 原木硬度
 *   getCraftingDifficultyAsComponent() → 锭的难度 × 9
 * </pre>
 *
 * <h3>挖掘等级 = 4（材质 3 + 1，与铁块同档）</h3>
 * 用户定档：<b>锡系列整体定位在"铜银金 ↔ 铁"的过渡地带</b>，因此各属性必须落在
 * 铜银金档与铁档之间，<b>不能两头占</b>。
 *
 * <p>MITE 各金属完整梯度（源码 {@code Material} + 基类实测）：
 * <pre>
 *              材质挖掘等级  枚举durability  护甲   矿石   块    工具伤害
 *   铜              2            4.0        7     2     3      3.0
 *   银              2            4.0        7     2     3      -
 *   金              2            4.0        6     2     3      -
 *   ────────────────────────────────────────────────────────────
 *   锡(本模组)      3            4.5        8     2     4      4.5
 *   ────────────────────────────────────────────────────────────
 *   铁/远古金属     3            4.0        8     2     4      4.0
 *   秘银            4           64.0        9     -     5      5.0
 *   精金            5          256.0       10     -     6      6.0
 * </pre>
 *
 * <p>关键：{@code BlockOreStorage} 构造器<b>无条件</b>执行
 * {@code modifyMinHarvestLevel(1)}，于是锡块<b>天然就是 3+1=4</b>，正好等于铁块 ——
 * <b>不需要覆写</b>。本类保留覆写只是把值显式钉死，防止将来基类规则变化导致被动漂移；
 * 数值取 4 而非 3，因为 3 会让锡块退到铜银金档、与 durability 4.5（工作台比铁强）
 * 自相矛盾。</p>
 *
 * <h3>效果（源码判定链）</h3>
 * {@code EntityPlayer.getCurrentPlayerStrVsBlock} 先算
 * {@code str_vs_block = held_item.getStrVsBlock(block, meta)}，若 {@code < 1.0f} 直接判"挖不动"。
 * 而 {@code ItemTool.getStrVsBlock} 只在 {@code isEffectiveAgainstBlock} 通过时返回效率值，
 * 否则落到 {@code Item} 的 {@code 0.0f}。故：
 * <pre>
 *   铜镐(2) 挖锡块(4) → 2 &gt;= 4 不成立 → 0.0f &lt; 1.0 → 挖不动（也不掉落）
 *   铁镐(3) 挖锡块(4) → 3 &gt;= 4 不成立 → 挖不动
 *   锡镐(3) 挖锡块(4) → 同上            → 挖不动
 *   秘银镐(4) 挖锡块(4) → 成立         → 可采
 * </pre>
 * ⚠ 若实测中"锡镐挖不动自己的锡块"体验不佳，把此常量改回 3 即可
 * （那样锡块等同铜银金块，代价是锡的工作台等级优势与挖掘门槛不再对称）。
 */
public class BlockTinBlock extends BlockOreStorage {

    /**
     * 挖掘等级 4：与 MITE 铁块/远古金属块同档。
     * 天然值即 4（材质 3 + {@code BlockOreStorage} 的 +1），覆写只为显式钉死。
     */
    private static final int MIN_HARVEST_LEVEL = 4;

    public BlockTinBlock(int id) {
        super(id, SimMaterials.TIN);
        this.setUnlocalizedName("tinBlock");
        this.setTextureName("sim:tin_block");
    }

    /**
     * 挖掘等级覆写：把基类无条件 {@code +1} 得到的 4 压回 3。
     *
     * <p>判定式（源码 {@code ItemTool.isEffectiveAgainstBlock}）：
     * {@code 工具的 getMaterialHarvestLevel() >= 方块的 getMinHarvestLevel(metadata)}；
     * 金属材质取 {@code min_harvest_level} 原值（锡 = 3）。</p>
     */
    @Override
    public int getMinHarvestLevel(int metadata) {
        return MIN_HARVEST_LEVEL;
    }
}
