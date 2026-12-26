package com.trhsy.sim.item;

import com.trhsy.sim.creativetab.SimCreativeTabs;
import com.trhsy.sim.registry.SimBlocks;
import java.util.List;
import net.minecraft.Block;
import net.minecraft.EntityPlayer;
import net.minecraft.ItemBucket;
import net.minecraft.ItemStack;
import net.minecraft.ItemVessel;
import net.minecraft.Material;
import net.minecraft.Slot;

/**
 * 牛奶桶，忠实对齐原版 1.12.2 {@code item/ItemBucketMilk.java}：
 * 铁桶装 {@code Material.milk}、右键放置 {@code BlockMilk}、空桶右键牛奶装回本桶，
 * 提示文案 {@code container.sim.item_bucket_milk}（奶酪工厂制作奶酪的原材料）。
 *
 * <p>MITE 的 {@link ItemBucket#getPeer(Material, Material)} 为原版水/熔岩静态查表，
 * 由 {@code mixin/ItemBucketMixin} 在 HEAD 注入 milk 分支，使原版铁空桶也能装回牛奶桶。</p>
 */
public class ItemBucketMilk extends ItemBucket {

    public ItemBucketMilk(int id) {
        super(id, Material.iron, Material.milk);
        this.setUnlocalizedName("bucketMilk");
        this.setCreativeTab(SimCreativeTabs.TAB);
    }

    /** 原版 {@code ItemBucketMilk(BlockLoader.milk)}：右键放置牛奶流体源块。 */
    @Override
    public Block getBlockForContents() {
        return SimBlocks.MILK;
    }

    @Override
    public ItemVessel getPeerForContents(Material contents) {
        if (contents == Material.milk) {
            return this;
        }
        return super.getPeerForContents(contents);
    }

    @Override
    public ItemVessel getPeerForVesselMaterial(Material vessel) {
        if (vessel == Material.iron) {
            return net.minecraft.Item.bucketIronEmpty;
        }
        return super.getPeerForVesselMaterial(vessel);
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced, Slot slot) {
        try {
            list.add(net.minecraft.I18n.getString("container.sim.item_bucket_milk"));
        } catch (Throwable ignored) {
            // 客户端语言未加载时静默跳过
        }
        super.addInformation(stack, player, list, advanced, slot);
    }
}
