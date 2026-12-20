package com.trhsy.sim.block;

import com.trhsy.sim.creativetab.SimCreativeTabs;
import net.minecraft.Block;
import net.minecraft.BlockConstants;
import net.minecraft.CreativeTabs;
import net.minecraft.Icon;
import net.minecraft.IconRegister;
import net.minecraft.Material;

/**
 * 模拟城市通用方块基类。
 *
 * <p>1.6.4 的 {@link Block} 只有一个构造器 {@code protected Block(int, Material, BlockConstants)}，
 * 且 {@code setHardness / setStepSound / setResistance / setLightValue / setTextureName}
 * 都是 {@code protected}。在子类构造器里调用是合法的，因此**不需要 accessWidener 开洞**。
 *
 * <p>变体（metadata）通过重写 {@link #getIcon(int, int)} 实现。
 */
public class BlockBase extends Block {

    /** 变体图标表；单图标方块为 null。 */
    protected Icon[] icons;

    /**
     * @param id              方块 id，来自 {@code IdUtil.getNextBlockID()}
     * @param material        材质
     * @param unlocalizedName 本地化名，对应 lang 的 {@code tile.<name>.name}
     * @param textureName     贴图名（含命名空间，如 {@code sim:composite_brick}）
     * @param hardness        硬度
     */
    public BlockBase(int id, Material material, String unlocalizedName, String textureName, float hardness) {
        this(id, material, unlocalizedName, textureName, hardness, SimCreativeTabs.TAB);
    }

    public BlockBase(int id, Material material, String unlocalizedName, String textureName,
                     float hardness, CreativeTabs tab) {
        this(id, material, unlocalizedName, textureName, hardness, tab, new BlockConstants());
    }

    /**
     * 需要自定义 {@link BlockConstants} 的方块走这个构造器。
     *
     * <p>MITE 的 {@code BlockConstants} 决定一组构造期就固化的布尔量，其中
     * {@code neverHidesAdjacentFaces()} 影响相邻面剔除与不透明度判定，
     * {@code isAlwaysLegal()} 影响"是否可以非法放置"。例如标记棒是细柱，
     * 需要 {@code setNeverHidesAdjacentFaces()} 才不会把旁边的方块面剔掉。
     *
     * <p><b>时序铁律</b>：{@code Block} 构造器内部就会调用
     * {@code isStandardFormCube} / {@code isSolid} 等钩子，此时子类字段还没初始化，
     * 因此这些覆写方法里<b>只能读常量</b>，不能读实例字段。</p>
     */
    public BlockBase(int id, Material material, String unlocalizedName, String textureName,
                     float hardness, CreativeTabs tab, BlockConstants constants) {
        super(id, material, constants);
        // 先定名，再定贴图，避免两者相互覆盖
        this.setUnlocalizedName(unlocalizedName);
        this.setTextureName(textureName);
        this.setHardness(hardness);
        // 注意：MITE 的 Block.setResistance(float) 是**空实现**（源码实测，爆炸机制被 MITE 重写），
        // 调用它不会有任何效果，因此这里不设抗性。原版 1.12.2 的抗性数值仅作参考记录。
        if (tab != null) {
            this.setCreativeTab(tab);
        }
    }

    /**
     * 变体方块用：注册一组按 metadata 索引的图标。
     *
     * <p>MITE 的 {@code Block} 提供了便捷重载 {@code registerIcons(IconRegister, String[])}。
     */
    protected void registerVariantIcons(IconRegister register, String[] textureNames) {
        this.icons = this.registerIcons(register, textureNames);
    }

    /**
     * 默认按 metadata 索引取图标；无变体时退回单图标。
     */
    @Override
    public Icon getIcon(int side, int meta) {
        if (this.icons != null && this.icons.length > 0) {
            int index = meta & 15;
            if (index >= this.icons.length) {
                index = 0;
            }
            Icon icon = this.icons[index];
            if (icon != null) {
                return icon;
            }
        }
        return super.getIcon(side, meta);
    }
}
