package com.trhsy.sim.block;

import net.minecraft.Block;
import net.minecraft.Material;

/**
 * 复合砖（BlockCompositeBrick）：高强度建筑材料，可用镐开采。
 *
 * <p>对应原版 {@code com.trhsy.sim.block.BlockCompositeBrick}：
 * {@code Material.ROCK} / {@code SoundType.STONE} / 硬度 8.0 / 抗性 7.0。
 *
 * <p>数值换算依据（R196 源码实测）：MITE 的 {@code setHardness} 量纲沿用 1.6.4 原版
 * （铁矿 3.0、砖 2.0、圆石 1.5 两者一致），取值上限到 8.0，因此原版硬度**可直接沿用**；
 * 而 {@code setResistance} 在 MITE 中是空实现，抗性 7.0 无处可设。
 */
public class BlockCompositeBrick extends BlockBase {

    public BlockCompositeBrick(int id) {
        super(id, Material.stone, "compositeBrick", "block_composite_brick", 8.0F, com.trhsy.sim.creativetab.SimCreativeTabs.TAB_BLOCK);
        this.setStepSound(Block.soundStoneFootstep);
    }
}
