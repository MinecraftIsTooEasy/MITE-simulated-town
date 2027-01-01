package com.trhsy.sim.block;

import net.minecraft.Block;
import net.minecraft.Material;

/**
 * 奶酪块（BlockCheese）：可放置的奶酪，用于制作奶酪汉堡。
 *
 * <p>对应原版 {@code com.trhsy.sim.block.BlockCheese}：
 * {@code Material.C} / {@code SoundType.WOOD} / 硬度 0.1 / 抗性 0.3。
 *
 * <p>注意：MITE 已有 {@code Item.cheese}（食物，{@code Material.cheese}），
 * 但**没有**奶酪方块，所以这个方块需要自建；材质复用 MITE 的 {@code Material.cake}。
 */
public class BlockCheese extends BlockBase {

    public BlockCheese(int id) {
        super(id, Material.cake, "cheeseBlock", "block_cheese", 0.1F, com.trhsy.sim.creativetab.SimCreativeTabs.TAB_FOOD);
        this.setStepSound(Block.soundWoodFootstep);
    }
}
