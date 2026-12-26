package com.trhsy.sim.item;

import com.trhsy.sim.SimMod;
import com.trhsy.sim.creativetab.SimCreativeTabs;
import com.trhsy.sim.network.SimNetwork;
import com.trhsy.sim.network.packets.C2SPourMilk;
import com.trhsy.sim.registry.SimBlocks;
import java.util.List;
import net.minecraft.Block;
import net.minecraft.EntityPlayer;
import net.minecraft.GuiScreen;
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

    /**
     * 与 MITE 原生奶桶一致：客户端按住 Ctrl + 右键时发 {@link C2SPourMilk} 请求倒出牛奶，
     * 由服务端权威放源块与换空桶；不按 Ctrl 时保持 {@link ItemBucket} 原生行为。
     */
    @Override
    public boolean onItemRightClick(EntityPlayer player, float partialTick, boolean flag) {
        if (player != null && !player.onServer() && GuiScreen.isCtrlKeyDown()) {
            SimMod.LOGGER.info("[Sim][PourMilk] client ctrl+right-click fired (sim:bucket_milk)");
            SimNetwork.sendToServer(new C2SPourMilk());
            return true;
        }
        return super.onItemRightClick(player, partialTick, flag);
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
