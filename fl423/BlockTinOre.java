package com.trhsy.sim.block;

import com.trhsy.sim.material.SimMaterials;
import net.minecraft.BlockBreakInfo;
import net.minecraft.BlockOre;
import net.minecraft.Item;
import org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext;

/**
 * FL4.2.3 测试版 jars 专用补丁：
 * MITE BlockOre.dropBlockAsEntityItem(BlockBreakInfo) 对未知矿石直接把
 * id_dropped 设成 this.blockID（方块 ID），而 MITE 的 ItemBlock 物品 ID
 * 由 FishLoader 的 ConstructionContext.itemSlot 单独分配；用方块 ID 构造
 * ItemStack 会得到 getItem()==null，爆炸时经 highway 的
 * ExplosionLootMixin -> LootPacks.nativeBlock -> Block.dropBlockAsEntityItem
 * 触发 ItemStack.isBlock() NPE。
 * 原版 1.12.2 BlockTinOre.getItemDropped 返回 Item.getItemFromBlock(this)，
 * 即掉落自身矿石方块，这里按 ConstructionContext.formId(this) 取真实物品 ID。
 */
public class BlockTinOre extends BlockOre {
    private static final int MIN_HARVEST_LEVEL = 2;

    public BlockTinOre(int id) {
        super(id, SimMaterials.TIN, 2);
        this.setUnlocalizedName("tinOre");
        this.setTextureName("sim:tin_ore");
        this.setHardness(2.5F);
        this.setStepSound(soundStoneFootstep);
    }

    @Override
    public int getMinHarvestLevel(int metadata) {
        return MIN_HARVEST_LEVEL;
    }

    @Override
    public int dropBlockAsEntityItem(BlockBreakInfo info) {
        int itemId = ConstructionContext.formId(this);
        if (itemId <= 0 || Item.getItem(itemId) == null) {
            return 0;
        }
        return super.dropBlockAsEntityItem(info, itemId, this.getItemSubtype(info.getMetadata()), 1, 1.0F);
    }
}
