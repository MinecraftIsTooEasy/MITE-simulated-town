package com.trhsy.sim.item;

import com.trhsy.sim.creativetab.SimCreativeTabs;
import com.trhsy.sim.entity.EntityDinkEmpty;
import java.util.List;
import net.minecraft.EntityPlayer;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Slot;
import net.minecraft.Vec3;
import net.minecraft.World;

/**
 * 空酒瓶，忠实对齐原版 1.12.2 {@code item/ItemDrinkEmpty.java}：
 * 喝完啤酒后返还，右键投掷一个 {@link EntityDinkEmpty}，播 {@code random.bow} 音效，
 * 创造模式不消耗；提示文案 {@code container.sim.item_drink_empty}。
 */
public class ItemDrinkEmpty extends Item {

    public ItemDrinkEmpty(int id) {
        super(id, "drinkBeerEmpty");
        this.setMaxStackSize(64);
        this.setMaterial(net.minecraft.Material.glass);
        this.setCreativeTab(SimCreativeTabs.TAB);
    }

    @Override
    public boolean onItemRightClick(EntityPlayer player, float partialTick, boolean isShift) {
        World world = player.worldObj;
        if (!player.inCreativeMode()) {
            ItemStack held = player.getHeldItemStack();
            if (held != null && held.itemID == this.itemID) {
                held.stackSize--;
                if (held.stackSize <= 0) {
                    player.convertOneOfHeldItem(null);
                }
            }
        }
        world.playSoundAtEntity(player, "random.bow", 0.5F,
                0.4F / (world.rand.nextFloat() * 0.4F + 0.8F));
        if (!world.isRemote) {
            EntityDinkEmpty bottle = new EntityDinkEmpty(world, player);
            Vec3 look = player.getLookVec();
            bottle.setThrowableHeading(look.xCoord, look.yCoord, look.zCoord, 1.5F, 1.0F);
            world.spawnEntityInWorld(bottle);
        }
        return true;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced, Slot slot) {
        try {
            list.add(net.minecraft.I18n.getString("container.sim.item_drink_empty"));
        } catch (Throwable ignored) {
            // 客户端语言未加载时静默跳过
        }
        super.addInformation(stack, player, list, advanced, slot);
    }
}
